const { onSchedule } = require("firebase-functions/v2/scheduler");
const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const admin = require("firebase-admin");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");

admin.initializeApp();

// Matches app/src/main/res/values/firebase_applet_config.xml
const DATABASE_ID = "ai-studio-android-barta-6ec07451-c1e2-4079-973a-d15c5b0613d2";
const db = getFirestore(DATABASE_ID);

const AUTO_REPLY_PREFIX = "ar_";
const SCHEDULED_PREFIX = "sch_";
const SECRET_CHAT_PREFIXES = ["secret_", "sc_"];
const STALE_SENDING_MS = 5 * 60 * 1000;

function isSecretChatId(chatId, chatType) {
  const cid = String(chatId || "");
  if (SECRET_CHAT_PREFIXES.some((prefix) => cid.startsWith(prefix))) return true;
  return String(chatType || "").toLowerCase() === "secret";
}

function isAlreadyExistsError(err) {
  if (!err) return false;
  return err.code === 6 || /ALREADY_EXISTS|already exists/i.test(String(err.message || err));
}

function normalizeText(raw) {
  return String(raw || "")
    .replace(/[\u200B\u200C\u200D\uFEFF]/g, "")
    .toLowerCase()
    .replace(/[^\p{L}\p{N}\s]/gu, " ")
    .replace(/\s+/g, " ")
    .trim();
}

const BANGLISH_MAP = {
  hlw: "hi", hlo: "hi", helo: "hi", hello: "hi", hey: "hi", hy: "hi", hi: "hi",
  hii: "hi", "হাই": "hi", "হ্যালো": "hi", "হেলো": "hi",
  kmn: "how are you", kemon: "how are you", kmon: "how are you", "কেমন": "how",
  kothay: "where", kothai: "where", kotha: "where", "কোথায়": "where", "কোথায়": "where",
  aso: "are", acho: "are", achho: "are", "আছো": "are", "আছেন": "are",
  korcho: "doing", korteso: "doing", korso: "doing", korchho: "doing", "করছো": "doing",
  besto: "busy", bizi: "busy", "ব্যস্ত": "busy",
  gn: "good night", goodnight: "good night",
};

function canonicalize(raw) {
  return normalizeText(raw)
    .split(" ")
    .filter(Boolean)
    .map((t) => BANGLISH_MAP[t] || t)
    .join(" ");
}

function containsTriggerPhrase(textNorm, triggerNorm) {
  if (!textNorm || !triggerNorm) return false;
  if (textNorm === triggerNorm) return true;
  // For pure ASCII triggers (e.g. "hi", "gn"), enforce token boundaries so "hi" never matches "this".
  if (/^[a-z0-9\s]+$/.test(triggerNorm)) {
    const paddedText = ` ${textNorm} `;
    return paddedText.includes(` ${triggerNorm} `);
  }
  return textNorm.includes(triggerNorm);
}

function computeNextScheduleMs(currentMs, recurrence, customIntervalHours) {
  const base = Math.max(Number(currentMs || 0), Date.now());
  if (recurrence === "daily") return base + 24 * 60 * 60 * 1000;
  if (recurrence === "weekly") return base + 7 * 24 * 60 * 60 * 1000;
  if (recurrence === "monthly") {
    const d = new Date(base);
    const day = d.getUTCDate();
    d.setUTCDate(1);
    d.setUTCMonth(d.getUTCMonth() + 1);
    const lastDayOfNextMonth = new Date(Date.UTC(d.getUTCFullYear(), d.getUTCMonth() + 1, 0)).getUTCDate();
    d.setUTCDate(Math.min(day, lastDayOfNextMonth));
    return d.getTime();
  }
  if (recurrence === "custom") {
    const hrs = Math.max(1, Math.min(8760, Number(customIntervalHours || 1)));
    return base + hrs * 60 * 60 * 1000;
  }
  return 0;
}

async function recoverStaleSendingSchedules(now) {
  try {
    const staleBefore = now - STALE_SENDING_MS;
    const staleSnap = await db
      .collectionGroup("scheduledMessages")
      .where("status", "==", "sending")
      .where("sendingStartedAtMs", "<=", staleBefore)
      .limit(25)
      .get();

    for (const doc of staleSnap.docs) {
      await db.runTransaction(async (tx) => {
        const fresh = await tx.get(doc.ref);
        if (!fresh.exists) return;
        const data = fresh.data();
        if (data.status !== "sending") return;
        if (Number(data.sendingStartedAtMs || 0) > staleBefore) return;
        tx.update(doc.ref, {
          status: "pending",
          sendingStartedAtMs: 0,
          lastError: "Recovered from interrupted send attempt; retrying.",
          updatedAt: FieldValue.serverTimestamp(),
        });
      });
    }
  } catch (err) {
    console.warn("Stale sending recovery skipped:", err.message || err);
  }
}

/**
 * Server-Side Auto Send Scheduler
 * Runs every minute even when user's phone is completely offline, closed, or powered off.
 * Uses atomic transactions + deterministic create()-only message IDs to guarantee ZERO duplicate sends.
 */
exports.processScheduledMessages = onSchedule(
  {
    schedule: "every 1 minutes",
    timeZone: "UTC",
    retryCount: 1,
    memory: "256MiB",
  },
  async () => {
    const now = Date.now();
    await recoverStaleSendingSchedules(now);

    const dueSnap = await db
      .collectionGroup("scheduledMessages")
      .where("status", "==", "pending")
      .where("scheduledAtMs", "<=", now)
      .limit(50)
      .get();

    if (dueSnap.empty) return;

    for (const doc of dueSnap.docs) {
      const ref = doc.ref;
      let claimed = null;
      try {
        claimed = await db.runTransaction(async (tx) => {
          const fresh = await tx.get(ref);
          if (!fresh.exists) return null;
          const data = fresh.data();
          if (data.status !== "pending" || Number(data.scheduledAtMs || 0) > now) return null;
          tx.update(ref, {
            status: "sending",
            sendingStartedAtMs: now,
            updatedAt: FieldValue.serverTimestamp(),
          });
          return data;
        });
      } catch (err) {
        console.error("Failed to claim scheduled message", ref.path, err);
        continue;
      }
      if (!claimed) continue;

      const ownerId = String(claimed.ownerId || "");
      const ownerCfgSnap = ownerId
        ? await db.doc(`users/${ownerId}/settings/autoReplyConfig`).get()
        : null;
      const ownerCfg = ownerCfgSnap && ownerCfgSnap.exists ? ownerCfgSnap.data() : null;
      if (ownerCfg && ownerCfg.scheduledSendPermissionGranted === false) {
        await ref.update({
          status: "paused",
          sendingStartedAtMs: 0,
          lastError: "Scheduled auto send permission is disabled in settings.",
          updatedAt: FieldValue.serverTimestamp(),
        });
        continue;
      }

      const uniqueMessageId = String(claimed.uniqueMessageId || doc.id).replace(/[^a-zA-Z0-9_-]/g, "");
      const targetChatIds = Array.isArray(claimed.targetChatIds) ? claimed.targetChatIds : [];
      const cycleIndex = Number(claimed.sentCount || 0);
      const senderName = String(claimed.createdByName || "User").slice(0, 60);

      let anySent = false;
      const errors = [];

      for (const chatId of targetChatIds) {
        try {
          if (!chatId || typeof chatId !== "string") continue;
          const chatRef = db.collection("chats").doc(chatId);
          const chatSnap = await chatRef.get();
          if (!chatSnap.exists) {
            errors.push(`Chat missing: ${chatId}`);
            continue;
          }
          const chatData = chatSnap.data();
          if (isSecretChatId(chatId, chatData.chatType) && claimed.secretChatAllowed !== true) {
            errors.push("Skipped Secret Chat (E2E protected)");
            continue;
          }
          const members = Array.isArray(chatData.memberUids) ? chatData.memberUids : [];
          if (!members.includes(ownerId)) {
            errors.push(`Unauthorized chat: ${chatId}`);
            continue;
          }

          // Deterministic ID (matches Android AutomationRepository.kt) guarantees zero duplicates across server & phone
          const msgId = `${SCHEDULED_PREFIX}${uniqueMessageId.slice(0, 32)}_${chatId.slice(0, 48)}_${cycleIndex}`
            .replace(/[^a-zA-Z0-9_-]/g, "_")
            .slice(0, 120);
          const msgRef = chatRef.collection("messages").doc(msgId);
          const msgType = ["text", "image", "video", "file", "document"].includes(claimed.messageType)
            ? claimed.messageType
            : "text";
          const textBody = String(claimed.text || "").trim() ||
            (claimed.fileName ? `📎 ${claimed.fileName}` : "Scheduled message");

          const payload = {
            chatId,
            senderId: ownerId,
            senderName,
            memberUids: members.slice(0, 20),
            text: textBody.slice(0, 2000),
            messageType: msgType,
            starredByUids: [],
            readByUids: [ownerId],
            edited: false,
            deleted: false,
            createdAt: FieldValue.serverTimestamp(),
            updatedAt: FieldValue.serverTimestamp(),
          };
          if (claimed.mediaBase64) payload.mediaBase64 = String(claimed.mediaBase64).slice(0, 650000);
          if (claimed.thumbBase64) payload.thumbBase64 = String(claimed.thumbBase64).slice(0, 140000);
          if (claimed.mediaMimeType) payload.mediaMimeType = String(claimed.mediaMimeType).slice(0, 128);
          if (claimed.fileName) payload.fileName = String(claimed.fileName).slice(0, 240);
          if (Number(claimed.fileSizeBytes || 0) > 0) payload.fileSizeBytes = Number(claimed.fileSizeBytes);

          let createdByServer = false;
          try {
            await msgRef.create(payload);
            createdByServer = true;
          } catch (createErr) {
            if (!isAlreadyExistsError(createErr)) throw createErr;
          }

          if (createdByServer) {
            await chatRef.update({
              lastMessageText: textBody.slice(0, 500),
              lastMessageSenderId: ownerId,
              lastMessageSenderName: senderName,
              lastMessageType: msgType,
              lastMessageAt: FieldValue.serverTimestamp(),
              updatedAt: FieldValue.serverTimestamp(),
            });
          }
          anySent = true;
        } catch (err) {
          errors.push(String(err.message || err).slice(0, 120));
        }
      }

      if (anySent) {
        const nextMs = computeNextScheduleMs(
          claimed.scheduledAtMs,
          claimed.recurrence,
          claimed.customIntervalHours
        );
        const isRecurring = nextMs > 0;
        await ref.update({
          status: isRecurring ? "pending" : "sent",
          sendingStartedAtMs: 0,
          scheduledAtMs: isRecurring ? nextMs : claimed.scheduledAtMs,
          sentCount: cycleIndex + 1,
          lastSentAtMs: now,
          retryCount: 0,
          lastError: errors.join("; ").slice(0, 500),
          updatedAt: FieldValue.serverTimestamp(),
        });
      } else {
        const nextRetry = Number(claimed.retryCount || 0) + 1;
        const maxRetries = Math.max(1, Number(claimed.maxRetries || 3));
        const exhausted = nextRetry >= maxRetries;
        const backoffMs = Math.min(15 * 60 * 1000, Math.pow(3, nextRetry - 1) * 60 * 1000);
        await ref.update({
          status: exhausted ? "failed" : "pending",
          sendingStartedAtMs: 0,
          retryCount: nextRetry,
          scheduledAtMs: exhausted ? claimed.scheduledAtMs : now + backoffMs,
          lastError: (errors.join("; ") || "Delivery failed").slice(0, 500),
          updatedAt: FieldValue.serverTimestamp(),
        });
      }
    }
  }
);

/**
 * Offline Server-Side Smart Auto Reply Trigger
 * Fires immediately when a new message lands in Firestore (even if recipient's phone is off).
 * Loop-safe (ignores own messages & ar_* messages) and atomic duplicate-safe via create().
 * Note: Uses deterministic Exact + Keyword + Banglish canonical matching + Presets + Default reply.
 * Gemini AI semantic matching runs on-device via Firebase AI Logic (AutoReplyMatcher.kt).
 */
exports.processServerAutoReply = onDocumentCreated(
  {
    document: "chats/{chatId}/messages/{messageId}",
    database: DATABASE_ID,
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const { chatId, messageId } = event.params;
    const msg = snap.data();

    // Prevent loops & ignore non-text/system/call/deleted messages
    if (!msg || msg.deleted || msg.messageType !== "text") return;
    if (String(messageId).startsWith(AUTO_REPLY_PREFIX)) return;

    const incomingSenderId = String(msg.senderId || "");
    const incomingText = String(msg.text || "").trim();
    if (!incomingSenderId || !incomingText) return;

    const members = Array.isArray(msg.memberUids) ? msg.memberUids : [];
    const recipients = members.filter((uid) => uid && uid !== incomingSenderId);
    if (recipients.length === 0) return;

    const now = Date.now();
    const normIncoming = normalizeText(incomingText);
    const canonIncoming = canonicalize(incomingText);

    for (const recipientUid of recipients) {
      try {
        const cfgSnap = await db.doc(`users/${recipientUid}/settings/autoReplyConfig`).get();
        if (!cfgSnap.exists) continue;
        const cfg = cfgSnap.data();
        if (!cfg.enabled || cfg.autoReplyPermissionGranted === false) continue;
        if (Number(cfg.activeUntilMs || 0) > 0 && now > Number(cfg.activeUntilMs)) continue;
        if (isSecretChatId(chatId, "") && cfg.allowInSecretChats !== true) continue;

        // Scope check
        if (cfg.scope === "contacts_only") {
          const contactSnap = await db.doc(`users/${recipientUid}/contacts/${incomingSenderId}`).get();
          if (!contactSnap.exists) continue;
        } else if (cfg.scope === "selected_chats") {
          const allowed = Array.isArray(cfg.allowedContactUids) ? cfg.allowedContactUids : [];
          if (!allowed.includes(incomingSenderId) && !allowed.includes(chatId)) continue;
        }

        const rulesSnap = await db
          .collection(`users/${recipientUid}/autoReplyRules`)
          .where("enabled", "==", true)
          .get();

        const rules = rulesSnap.docs
          .map((d) => ({ id: d.id, ...d.data() }))
          .sort((a, b) => Number(b.priority || 0) - Number(a.priority || 0));

        let matchedRule = null;
        let matchMethod = "";
        let replyText = "";

        for (const rule of rules) {
          const ruleTargets = Array.isArray(rule.targetChatIds) ? rule.targetChatIds : [];
          if (ruleTargets.length > 0 && !ruleTargets.includes(chatId) && !ruleTargets.includes(incomingSenderId)) {
            continue;
          }
          const triggers = Array.isArray(rule.triggers) ? rule.triggers : [];
          for (const rawTrigger of triggers) {
            const normT = normalizeText(rawTrigger);
            const canonT = canonicalize(rawTrigger);
            if (!normT) continue;
            if (normIncoming === normT || (canonT && canonIncoming === canonT)) {
              matchedRule = rule;
              matchMethod = normIncoming === normT ? "exact" : "fuzzy_banglish";
              replyText = rule.replyText;
              break;
            }
            if (
              rule.matchMode !== "exact" &&
              (containsTriggerPhrase(normIncoming, normT) || containsTriggerPhrase(canonIncoming, canonT))
            ) {
              matchedRule = rule;
              matchMethod = "keyword";
              replyText = rule.replyText;
              break;
            }
          }
          if (matchedRule) break;
        }

        if (!matchedRule) {
          if (cfg.presetMode === "busy" && cfg.busyReplyText) {
            replyText = cfg.busyReplyText;
            matchMethod = "preset_busy";
          } else if (cfg.presetMode === "sleeping" && cfg.sleepingReplyText) {
            replyText = cfg.sleepingReplyText;
            matchMethod = "preset_sleeping";
          } else if (cfg.presetMode === "meeting" && cfg.meetingReplyText) {
            replyText = cfg.meetingReplyText;
            matchMethod = "preset_meeting";
          } else if (cfg.defaultReplyEnabled && cfg.defaultReplyText) {
            replyText = cfg.defaultReplyText;
            matchMethod = "default";
          }
        }

        if (!replyText) continue;

        // Global + rule cooldown check (prevents spam loops)
        const globalCooldownMs = Math.max(0, Number(cfg.globalCooldownSeconds || 0)) * 1000;
        const ruleCooldownMs = Math.max(0, Number(matchedRule ? matchedRule.cooldownSeconds || 0 : 0)) * 1000;
        const requiredCooldownMs = Math.max(globalCooldownMs, ruleCooldownMs);
        if (requiredCooldownMs > 0) {
          const histSnap = await db
            .collection(`users/${recipientUid}/autoReplyHistory`)
            .where("chatId", "==", chatId)
            .orderBy("createdAt", "desc")
            .limit(1)
            .get();
          if (!histSnap.empty) {
            const last = histSnap.docs[0].data();
            const lastTs = last.createdAt && last.createdAt.toMillis ? last.createdAt.toMillis() : 0;
            if (lastTs > 0 && now - lastTs < requiredCooldownMs) {
              continue;
            }
          }
        }

        // Atomic create() with deterministic ID (matches Android AutomationRepository.kt)
        // guarantees true exactly-once delivery, history logging, and hit counting.
        const replyMsgId = `${AUTO_REPLY_PREFIX}${messageId.slice(0, 48)}_${recipientUid.slice(0, 24)}`
          .replace(/[^a-zA-Z0-9_-]/g, "_")
          .slice(0, 120);
        const replyRef = db.collection(`chats/${chatId}/messages`).doc(replyMsgId);

        const profileSnap = await db.doc(`users/${recipientUid}`).get();
        const senderName = (profileSnap.exists && profileSnap.data().displayName) || "Auto Reply";

        try {
          await replyRef.create({
            chatId,
            senderId: recipientUid,
            senderName: String(senderName).slice(0, 60),
            memberUids: members.slice(0, 20),
            text: String(replyText).slice(0, 2000),
            messageType: "text",
            starredByUids: [],
            readByUids: [recipientUid],
            edited: false,
            deleted: false,
            createdAt: FieldValue.serverTimestamp(),
            updatedAt: FieldValue.serverTimestamp(),
          });
        } catch (createErr) {
          if (isAlreadyExistsError(createErr)) continue;
          throw createErr;
        }

        await db.doc(`chats/${chatId}`).update({
          lastMessageText: String(replyText).slice(0, 500),
          lastMessageSenderId: recipientUid,
          lastMessageSenderName: String(senderName).slice(0, 60),
          lastMessageType: "text",
          lastMessageAt: FieldValue.serverTimestamp(),
          updatedAt: FieldValue.serverTimestamp(),
        });

        await db.collection(`users/${recipientUid}/autoReplyHistory`).add({
          ownerId: recipientUid,
          chatId,
          chatTitle: "",
          senderId: incomingSenderId,
          senderName: String(msg.senderName || "User").slice(0, 60),
          incomingText: incomingText.slice(0, 2000),
          incomingMessageId: messageId,
          matchedRuleId: matchedRule ? matchedRule.id : "",
          matchedRuleTitle: matchedRule ? matchedRule.title : matchMethod,
          matchMethod,
          sentReplyText: String(replyText).slice(0, 1500),
          status: "sent",
          createdAt: FieldValue.serverTimestamp(),
        });

        if (matchedRule) {
          await db.doc(`users/${recipientUid}/autoReplyRules/${matchedRule.id}`).update({
            hitCount: FieldValue.increment(1),
            lastTriggeredAtMs: now,
            updatedAt: FieldValue.serverTimestamp(),
          });
        }
      } catch (err) {
        console.error("Server auto-reply error for", recipientUid, chatId, err);
      }
    }
  }
);
