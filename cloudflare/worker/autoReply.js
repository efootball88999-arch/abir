import {
  buildPipChatMessagePayload,
  firestoreCreateIfMissing,
  firestoreGetDoc,
  firestorePatchFields,
  firestoreRunQuery,
  getGoogleAccessToken,
} from "./firebase.js";
import {
  HttpError,
  isSecretChatId,
  isValidId,
  logError,
  safeJsonParse,
  setWorkerState,
} from "./security.js";
import { DEFAULT_TIMEZONE, isWithinDailySchedule, safeTimeZone } from "./timezone.js";

const AUTO_REPLY_PREFIX = "ar_";

const BANGLISH_MAP = {
  hlw: "hi", hlo: "hi", helo: "hi", hello: "hi", hey: "hi", hy: "hi", hi: "hi", hii: "hi",
  "হাই": "hi", "হ্যালো": "hi", "হেলো": "hi",
  kmn: "how are you", kemon: "how are you", kmon: "how are you", "কেমন": "how",
  kothay: "where", kothai: "where", kotha: "where", "কোথায়": "where", "কোথায়": "where",
  aso: "are", acho: "are", achho: "are", "আছো": "are", "আছেন": "are",
  korcho: "doing", korteso: "doing", korso: "doing", korchho: "doing", "করছো": "doing",
  besto: "busy", bizi: "busy", "ব্যস্ত": "busy",
  gn: "good night", goodnight: "good night",
};

export function normalizeText(raw) {
  return String(raw || "")
    .replace(/[\u200B\u200C\u200D\uFEFF]/g, "")
    .toLowerCase()
    .replace(/[^\p{L}\p{N}\s]/gu, " ")
    .replace(/\s+/g, " ")
    .trim();
}

export function canonicalize(raw) {
  return normalizeText(raw)
    .split(" ")
    .filter(Boolean)
    .map((t) => BANGLISH_MAP[t] || t)
    .join(" ");
}

function containsTrigger(textNorm, triggerNorm) {
  if (!textNorm || !triggerNorm) return false;
  if (textNorm === triggerNorm) return true;
  if (/^[a-z0-9\s]+$/.test(triggerNorm)) {
    return ` ${textNorm} `.includes(` ${triggerNorm} `);
  }
  return textNorm.includes(triggerNorm);
}

export function matchAutoReply(incomingText, rules, settings, chatId = "", senderId = "") {
  const normIn = normalizeText(incomingText);
  const canonIn = canonicalize(incomingText);
  if (!normIn) return null;

  const sortedRules = [...rules]
    .filter((r) => Number(r.enabled) === 1 && String(r.reply_text || "").trim())
    .sort((a, b) => Number(b.priority || 0) - Number(a.priority || 0));

  for (const rule of sortedRules) {
    const targets = safeJsonParse(rule.target_chat_ids_json, []);
    if (targets.length > 0 && !targets.includes(chatId) && !targets.includes(senderId)) {
      continue;
    }
    const triggers = safeJsonParse(rule.triggers_json, []);
    for (const rawT of triggers) {
      const normT = normalizeText(rawT);
      const canonT = canonicalize(rawT);
      if (!normT) continue;
      if (normIn === normT || (canonT && canonIn === canonT)) {
        return {
          rule,
          replyText: rule.reply_text,
          method: normIn === normT ? "exact" : "fuzzy_banglish",
          label: rule.title,
        };
      }
      if (
        rule.match_mode !== "exact" &&
        (containsTrigger(normIn, normT) || containsTrigger(canonIn, canonT))
      ) {
        return {
          rule,
          replyText: rule.reply_text,
          method: "keyword",
          label: rule.title,
        };
      }
    }
  }

  if (settings.preset_mode === "busy" && settings.busy_reply_text) {
    return { rule: null, replyText: settings.busy_reply_text, method: "preset_busy", label: "Busy Mode" };
  }
  if (settings.preset_mode === "sleeping" && settings.sleeping_reply_text) {
    return { rule: null, replyText: settings.sleeping_reply_text, method: "preset_sleeping", label: "Sleeping Mode" };
  }
  if (settings.preset_mode === "meeting" && settings.meeting_reply_text) {
    return { rule: null, replyText: settings.meeting_reply_text, method: "preset_meeting", label: "Meeting Mode" };
  }
  if (Number(settings.default_reply_enabled) === 1 && settings.default_reply_text) {
    return { rule: null, replyText: settings.default_reply_text, method: "default", label: "Default Reply" };
  }
  return null;
}

// --- Settings / Rules / History REST API Helpers ---

export async function getAutoReplySettings(db, ownerUid) {
  const row = await db
    .prepare("SELECT * FROM auto_reply_settings WHERE owner_uid = ?")
    .bind(ownerUid)
    .first();
  if (!row) {
    return {
      ownerUid,
      enabled: false,
      activeFromMs: 0,
      activeUntilMs: 0,
      scheduleStartHhMm: "",
      scheduleEndHhMm: "",
      timeZoneId: DEFAULT_TIMEZONE,
      presetMode: "normal",
      busyReplyText: "আমি এখন একটু ব্যস্ত আছি, পরে কথা বলবো।",
      sleepingReplyText: "আমি এখন ঘুমাচ্ছি। সকালে রিপ্লাই দেবো! 😴",
      meetingReplyText: "আমি এখন একটি মিটিংয়ে আছি, শেষ হলে যোগাযোগ করবো।",
      defaultReplyEnabled: false,
      defaultReplyText: "আপনার মেসেজটি পেয়েছি, একটু পর উত্তর দিচ্ছি।",
      scope: "everyone",
      allowedChatIds: [],
      globalCooldownSeconds: 45,
      allowInSecretChats: false,
      senderName: "Auto Reply",
      updatedAtMs: 0,
    };
  }
  return {
    ownerUid: row.owner_uid,
    enabled: Boolean(row.enabled),
    activeFromMs: Number(row.active_from_ms || 0),
    activeUntilMs: Number(row.active_until_ms || 0),
    scheduleStartHhMm: row.schedule_start_hhmm || "",
    scheduleEndHhMm: row.schedule_end_hhmm || "",
    timeZoneId: row.timezone_id || DEFAULT_TIMEZONE,
    presetMode: row.preset_mode || "normal",
    busyReplyText: row.busy_reply_text || "",
    sleepingReplyText: row.sleeping_reply_text || "",
    meetingReplyText: row.meeting_reply_text || "",
    defaultReplyEnabled: Boolean(row.default_reply_enabled),
    defaultReplyText: row.default_reply_text || "",
    scope: row.scope || "everyone",
    allowedChatIds: safeJsonParse(row.allowed_chat_ids_json, []),
    globalCooldownSeconds: Number(row.global_cooldown_seconds || 45),
    allowInSecretChats: Boolean(row.allow_in_secret_chats),
    senderName: row.sender_name || "Auto Reply",
    updatedAtMs: Number(row.updated_at_ms || 0),
  };
}

export async function saveAutoReplySettings(db, user, body) {
  const now = Date.now();
  const prev = await getAutoReplySettings(db, user.uid);
  const presetMode = ["normal", "busy", "sleeping", "meeting"].includes(body.presetMode)
    ? body.presetMode
    : prev.presetMode;
  const scope = ["everyone", "contacts_only", "selected_chats"].includes(body.scope)
    ? body.scope
    : prev.scope;
  const allowed = Array.isArray(body.allowedChatIds)
    ? body.allowedChatIds.map((c) => String(c || "").trim()).filter(Boolean).slice(0, 50)
    : prev.allowedChatIds;
  // Security: Secret Chats cannot receive plaintext server auto-replies.
  const allowInSecret = false;

  await db
    .prepare(
      `INSERT INTO auto_reply_settings (
        owner_uid, enabled, active_from_ms, active_until_ms,
        schedule_start_hhmm, schedule_end_hhmm, timezone_id,
        preset_mode, busy_reply_text, sleeping_reply_text, meeting_reply_text,
        default_reply_enabled, default_reply_text, scope, allowed_chat_ids_json,
        global_cooldown_seconds, allow_in_secret_chats, sender_name, updated_at_ms
      ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
      ON CONFLICT(owner_uid) DO UPDATE SET
        enabled = excluded.enabled,
        active_from_ms = excluded.active_from_ms,
        active_until_ms = excluded.active_until_ms,
        schedule_start_hhmm = excluded.schedule_start_hhmm,
        schedule_end_hhmm = excluded.schedule_end_hhmm,
        timezone_id = excluded.timezone_id,
        preset_mode = excluded.preset_mode,
        busy_reply_text = excluded.busy_reply_text,
        sleeping_reply_text = excluded.sleeping_reply_text,
        meeting_reply_text = excluded.meeting_reply_text,
        default_reply_enabled = excluded.default_reply_enabled,
        default_reply_text = excluded.default_reply_text,
        scope = excluded.scope,
        allowed_chat_ids_json = excluded.allowed_chat_ids_json,
        global_cooldown_seconds = excluded.global_cooldown_seconds,
        allow_in_secret_chats = excluded.allow_in_secret_chats,
        sender_name = excluded.sender_name,
        updated_at_ms = excluded.updated_at_ms`
    )
    .bind(
      user.uid,
      body.enabled !== undefined ? (body.enabled ? 1 : 0) : (prev.enabled ? 1 : 0),
      body.activeFromMs !== undefined ? Math.max(0, Number(body.activeFromMs)) : prev.activeFromMs,
      body.activeUntilMs !== undefined ? Math.max(0, Number(body.activeUntilMs)) : prev.activeUntilMs,
      String(body.scheduleStartHhMm ?? prev.scheduleStartHhMm).slice(0, 5),
      String(body.scheduleEndHhMm ?? prev.scheduleEndHhMm).slice(0, 5),
      safeTimeZone(body.timeZoneId || prev.timeZoneId),
      presetMode,
      String(body.busyReplyText ?? prev.busyReplyText).slice(0, 1500),
      String(body.sleepingReplyText ?? prev.sleepingReplyText).slice(0, 1500),
      String(body.meetingReplyText ?? prev.meetingReplyText).slice(0, 1500),
      body.defaultReplyEnabled !== undefined
        ? (body.defaultReplyEnabled ? 1 : 0)
        : (prev.defaultReplyEnabled ? 1 : 0),
      String(body.defaultReplyText ?? prev.defaultReplyText).slice(0, 1500),
      scope,
      JSON.stringify(allowed),
      Math.max(0, Math.min(86400, Number(body.globalCooldownSeconds ?? prev.globalCooldownSeconds))),
      allowInSecret ? 1 : 0,
      String(body.senderName || user.name || prev.senderName || "Auto Reply").slice(0, 60),
      now
    )
    .run();

  return getAutoReplySettings(db, user.uid);
}

export async function listAutoReplyRules(db, ownerUid) {
  const res = await db
    .prepare("SELECT * FROM auto_reply_rules WHERE owner_uid = ? ORDER BY priority DESC, created_at_ms DESC")
    .bind(ownerUid)
    .all();
  return (res.results || []).map((r) => ({
    id: r.id,
    ownerUid: r.owner_uid,
    title: r.title,
    triggers: safeJsonParse(r.triggers_json, []),
    replyText: r.reply_text,
    matchMode: r.match_mode,
    priority: Number(r.priority || 50),
    enabled: Boolean(r.enabled),
    cooldownSeconds: Number(r.cooldown_seconds || 60),
    targetChatIds: safeJsonParse(r.target_chat_ids_json, []),
    hitCount: Number(r.hit_count || 0),
    lastTriggeredAtMs: Number(r.last_triggered_at_ms || 0),
    createdAtMs: Number(r.created_at_ms || 0),
    updatedAtMs: Number(r.updated_at_ms || 0),
  }));
}

export async function upsertAutoReplyRule(db, ownerUid, body, existingId = "") {
  const title = String(body.title || "").trim().slice(0, 80);
  const triggers = (Array.isArray(body.triggers) ? body.triggers : [])
    .map((t) => String(t || "").trim())
    .filter(Boolean)
    .slice(0, 40);
  const replyText = String(body.replyText || "").trim().slice(0, 1500);
  if (!title) throw new HttpError(400, "Rule title is required.");
  if (triggers.length === 0) throw new HttpError(400, "Add at least one trigger phrase.");
  if (!replyText) throw new HttpError(400, "Reply text is required.");

  const matchMode = ["exact", "keyword", "smart_ai"].includes(body.matchMode) ? body.matchMode : "keyword";
  const priority = Math.max(1, Math.min(100, Number(body.priority || 50)));
  const enabled = body.enabled !== undefined ? (body.enabled ? 1 : 0) : 1;
  const cooldownSeconds = Math.max(0, Math.min(86400, Number(body.cooldownSeconds ?? 60)));
  const targetChatIds = (Array.isArray(body.targetChatIds) ? body.targetChatIds : [])
    .map((c) => String(c || "").trim())
    .filter((c) => c && !isSecretChatId(c))
    .slice(0, 40);
  const now = Date.now();
  const requestedId = String(body.id || "").trim();
  const id = existingId && isValidId(existingId)
    ? existingId
    : requestedId && isValidId(requestedId, 64)
      ? requestedId
      : `ar_rule_${Date.now()}_${crypto.randomUUID().replace(/-/g, "").slice(0, 10)}`;

  if (existingId) {
    const owned = await db
      .prepare("SELECT id FROM auto_reply_rules WHERE id = ? AND owner_uid = ?")
      .bind(existingId, ownerUid)
      .first();
    if (!owned) throw new HttpError(404, "Auto reply rule not found.");
    await db
      .prepare(
        `UPDATE auto_reply_rules SET
          title = ?, triggers_json = ?, reply_text = ?, match_mode = ?,
          priority = ?, enabled = ?, cooldown_seconds = ?, target_chat_ids_json = ?, updated_at_ms = ?
        WHERE id = ? AND owner_uid = ?`
      )
      .bind(title, JSON.stringify(triggers), replyText, matchMode, priority, enabled, cooldownSeconds, JSON.stringify(targetChatIds), now, existingId, ownerUid)
      .run();
  } else {
    const conflict = await db
      .prepare("SELECT owner_uid FROM auto_reply_rules WHERE id = ?")
      .bind(id)
      .first();
    if (conflict) {
      if (conflict.owner_uid !== ownerUid) {
        throw new HttpError(409, "Rule ID already exists.");
      }
      await db
        .prepare(
          `UPDATE auto_reply_rules SET
            title = ?, triggers_json = ?, reply_text = ?, match_mode = ?,
            priority = ?, enabled = ?, cooldown_seconds = ?, target_chat_ids_json = ?, updated_at_ms = ?
          WHERE id = ? AND owner_uid = ?`
        )
        .bind(title, JSON.stringify(triggers), replyText, matchMode, priority, enabled, cooldownSeconds, JSON.stringify(targetChatIds), now, id, ownerUid)
        .run();
    } else {
      await db
        .prepare(
          `INSERT INTO auto_reply_rules (
            id, owner_uid, title, triggers_json, reply_text, match_mode, priority, enabled,
            cooldown_seconds, target_chat_ids_json, hit_count, last_triggered_at_ms, created_at_ms, updated_at_ms
          ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 0, ?, ?)`
        )
        .bind(id, ownerUid, title, JSON.stringify(triggers), replyText, matchMode, priority, enabled, cooldownSeconds, JSON.stringify(targetChatIds), now, now)
        .run();
    }
  }
  const rules = await listAutoReplyRules(db, ownerUid);
  return rules.find((r) => r.id === (existingId || id));
}

export async function deleteAutoReplyRule(db, ownerUid, id) {
  const res = await db
    .prepare("DELETE FROM auto_reply_rules WHERE id = ? AND owner_uid = ?")
    .bind(id, ownerUid)
    .run();
  if ((res.meta?.changes || 0) === 0) throw new HttpError(404, "Auto reply rule not found.");
  return { deleted: true, id };
}

export async function listAutoReplyHistory(db, ownerUid) {
  const res = await db
    .prepare("SELECT * FROM auto_reply_history WHERE owner_uid = ? ORDER BY created_at_ms DESC LIMIT 100")
    .bind(ownerUid)
    .all();
  return (res.results || []).map((h) => ({
    id: h.id,
    chatId: h.chat_id,
    chatTitle: h.chat_title,
    senderId: h.sender_id,
    senderName: h.sender_name,
    incomingText: h.incoming_text,
    incomingMessageId: h.incoming_message_id,
    matchedRuleId: h.matched_rule_id,
    matchedRuleTitle: h.matched_rule_title,
    matchMethod: h.match_method,
    sentReplyText: h.sent_reply_text,
    status: h.status,
    createdAtMs: Number(h.created_at_ms || 0),
  }));
}

export async function clearAutoReplyHistory(db, ownerUid) {
  await db.prepare("DELETE FROM auto_reply_history WHERE owner_uid = ?").bind(ownerUid).run();
  return { cleared: true };
}

/**
 * Cron processor: polls Firestore for new incoming messages for users who enabled Auto Reply.
 * Optimized for Cloudflare Free Plan CPU/request quotas and guaranteed loop-safe & duplicate-safe.
 */
export async function processAutoReplies(env, options = {}) {
  const db = env.DB;
  const now = options.nowMs ?? Date.now();
  const fetchImpl = options.fetchImpl || fetch;
  const maxUsers = Math.max(1, Math.min(30, Number(env.MAX_AUTO_REPLY_USERS_PER_CRON || 15)));

  const settingsRes = await db
    .prepare("SELECT * FROM auto_reply_settings WHERE enabled = 1 LIMIT ?")
    .bind(maxUsers)
    .all();
  const activeSettings = settingsRes.results || [];
  if (activeSettings.length === 0) return { usersChecked: 0, repliesSent: 0 };

  let accessToken;
  try {
    accessToken = options.accessToken || (await getGoogleAccessToken(env, fetchImpl));
  } catch (err) {
    await logError(db, {
      scope: "auto_reply_auth",
      message: "Failed to acquire Firebase access token",
      details: err.message || String(err),
    });
    return { usersChecked: 0, repliesSent: 0, error: err.message };
  }

  let repliesSent = 0;

  for (const setting of activeSettings) {
    const uid = setting.owner_uid;
    try {
      // Check timed window and daily HH:MM schedule in user's timezone (e.g. Asia/Dhaka)
      if (Number(setting.active_from_ms || 0) > 0 && now < Number(setting.active_from_ms)) continue;
      if (Number(setting.active_until_ms || 0) > 0 && now > Number(setting.active_until_ms)) continue;
      if (
        !isWithinDailySchedule(
          now,
          setting.schedule_start_hhmm,
          setting.schedule_end_hhmm,
          setting.timezone_id
        )
      ) {
        continue;
      }

      const rulesRes = await db
        .prepare("SELECT * FROM auto_reply_rules WHERE owner_uid = ? AND enabled = 1 ORDER BY priority DESC")
        .bind(uid)
        .all();
      const rules = rulesRes.results || [];

      // Query only chats belonging to this user ordered by latest message timestamp
      const chats = await firestoreRunQuery(
        env,
        "",
        {
          from: [{ collectionId: "chats" }],
          where: {
            fieldFilter: {
              field: { fieldPath: "memberUids" },
              op: "ARRAY_CONTAINS",
              value: { stringValue: uid },
            },
          },
          orderBy: [{ field: { fieldPath: "lastMessageAt" }, direction: "DESCENDING" }],
          limit: 10,
        },
        { accessToken, fetchImpl }
      );

      for (const chat of chats) {
        const chatId = chat.id;
        const chatData = chat.data || {};
        if (isSecretChatId(chatId, chatData.chatType)) continue;
        if (chatData.lastMessageType !== "text") continue;
        if (!chatData.lastMessageSenderId || chatData.lastMessageSenderId === uid) continue;

        const lastAtMs = chatData.lastMessageAt ? Date.parse(chatData.lastMessageAt) : 0;
        const cursor = await db
          .prepare("SELECT last_message_at_ms, last_message_id FROM auto_reply_cursor WHERE chat_id = ?")
          .bind(chatId)
          .first();

        if (cursor && lastAtMs > 0 && lastAtMs <= Number(cursor.last_message_at_ms)) {
          continue;
        }

        // Fetch the actual latest message doc so we have the exact incomingMessageId
        const latestMsgs = await firestoreRunQuery(
          env,
          `chats/${chatId}`,
          {
            from: [{ collectionId: "messages" }],
            orderBy: [{ field: { fieldPath: "createdAt" }, direction: "DESCENDING" }],
            limit: 1,
          },
          { accessToken, fetchImpl }
        );
        const latestMsg = latestMsgs[0];
        if (!latestMsg) continue;

        const msgId = latestMsg.id;
        const msgData = latestMsg.data || {};
        const incomingSenderId = String(msgData.senderId || "");
        const incomingText = String(msgData.text || "").trim();

        // Advance cursor first so non-matching messages aren't re-evaluated next minute
        await db
          .prepare(
            "INSERT INTO auto_reply_cursor (chat_id, last_message_at_ms, last_message_id, updated_at_ms) " +
              "VALUES (?, ?, ?, ?) ON CONFLICT(chat_id) DO UPDATE SET " +
              "last_message_at_ms = excluded.last_message_at_ms, last_message_id = excluded.last_message_id, updated_at_ms = excluded.updated_at_ms"
          )
          .bind(chatId, lastAtMs || now, msgId, now)
          .run();

        // Loop prevention
        if (!incomingSenderId || incomingSenderId === uid) continue;
        if (msgId.startsWith(AUTO_REPLY_PREFIX)) continue;
        if (msgData.deleted || msgData.messageType !== "text" || !incomingText) continue;

        // Scope verification
        if (setting.scope === "contacts_only") {
          const contactDoc = await firestoreGetDoc(env, `users/${uid}/contacts/${incomingSenderId}`, {
            accessToken,
            fetchImpl,
          });
          if (!contactDoc) continue;
        } else if (setting.scope === "selected_chats") {
          const allowed = safeJsonParse(setting.allowed_chat_ids_json, []);
          if (!allowed.includes(chatId) && !allowed.includes(incomingSenderId)) continue;
        }

        // Duplicate reply lock via D1 UNIQUE(owner_uid, incoming_message_id)
        const alreadyHandled = await db
          .prepare("SELECT id FROM auto_reply_history WHERE owner_uid = ? AND incoming_message_id = ?")
          .bind(uid, msgId)
          .first();
        if (alreadyHandled) continue;

        const matched = matchAutoReply(incomingText, rules, setting, chatId, incomingSenderId);
        if (!matched) continue;

        // Cooldown enforcement (max of global and rule cooldown)
        const globalCdMs = Math.max(0, Number(setting.global_cooldown_seconds || 0)) * 1000;
        const ruleCdMs = Math.max(0, Number(matched.rule?.cooldown_seconds || 0)) * 1000;
        const requiredCdMs = Math.max(globalCdMs, ruleCdMs);
        if (requiredCdMs > 0) {
          const lastReply = await db
            .prepare(
              "SELECT created_at_ms FROM auto_reply_history WHERE owner_uid = ? AND chat_id = ? AND status = 'sent' " +
                "ORDER BY created_at_ms DESC LIMIT 1"
            )
            .bind(uid, chatId)
            .first();
          if (lastReply && now - Number(lastReply.created_at_ms) < requiredCdMs) {
            await db
              .prepare(
                `INSERT OR IGNORE INTO auto_reply_history (
                  id, owner_uid, chat_id, chat_title, sender_id, sender_name,
                  incoming_text, incoming_message_id, matched_rule_id, matched_rule_title,
                  match_method, sent_reply_text, status, created_at_ms
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'skipped_cooldown', ?)`
              )
              .bind(
                `hist_${now}_${crypto.randomUUID().slice(0, 8)}`,
                uid,
                chatId,
                String(chatData.title || ""),
                incomingSenderId,
                String(msgData.senderName || ""),
                incomingText.slice(0, 2000),
                msgId,
                matched.rule?.id || "",
                matched.label,
                matched.method,
                matched.replyText,
                now
              )
              .run();
            continue;
          }
        }

        const members = Array.isArray(chatData.memberUids) ? chatData.memberUids : [];
        const replyMsgId = `${AUTO_REPLY_PREFIX}${msgId.slice(0, 48)}_${uid.slice(0, 24)}`
          .replace(/[^a-zA-Z0-9_-]/g, "_")
          .slice(0, 120);

        const payload = buildPipChatMessagePayload({
          chatId,
          senderId: uid,
          senderName: setting.sender_name || "Auto Reply",
          memberUids: members,
          text: matched.replyText,
          messageType: "text",
          nowDate: new Date(now),
        });

        const created = await firestoreCreateIfMissing(
          env,
          `chats/${chatId}/messages/${replyMsgId}`,
          payload,
          { accessToken, fetchImpl }
        );

        if (created.created) {
          await firestorePatchFields(
            env,
            `chats/${chatId}`,
            {
              lastMessageText: payload.text.slice(0, 500),
              lastMessageSenderId: uid,
              lastMessageSenderName: payload.senderName,
              lastMessageType: "text",
              lastMessageAt: new Date(now),
              updatedAt: new Date(now),
            },
            { accessToken, fetchImpl }
          );

          await db
            .prepare(
              `INSERT OR IGNORE INTO auto_reply_history (
                id, owner_uid, chat_id, chat_title, sender_id, sender_name,
                incoming_text, incoming_message_id, matched_rule_id, matched_rule_title,
                match_method, sent_reply_text, status, created_at_ms
              ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'sent', ?)`
            )
            .bind(
              `hist_${now}_${crypto.randomUUID().slice(0, 8)}`,
              uid,
              chatId,
              String(chatData.title || ""),
              incomingSenderId,
              String(msgData.senderName || ""),
              incomingText.slice(0, 2000),
              msgId,
              matched.rule?.id || "",
              matched.label,
              matched.method,
              matched.replyText,
              now
            )
            .run();

          if (matched.rule?.id) {
            await db
              .prepare(
                "UPDATE auto_reply_rules SET hit_count = hit_count + 1, last_triggered_at_ms = ?, updated_at_ms = ? WHERE id = ?"
              )
              .bind(now, now, matched.rule.id)
              .run();
          }
          repliesSent++;
        }
      }
    } catch (err) {
      await logError(db, {
        scope: "auto_reply_processor",
        ownerUid: uid,
        message: "Error processing auto replies",
        details: err.message || String(err),
      });
    }
  }

  if (repliesSent > 0) {
    const prev = await db
      .prepare("SELECT state_value FROM worker_state WHERE state_key = 'total_auto_replies_sent'")
      .first();
    await setWorkerState(db, "total_auto_replies_sent", String(Number(prev?.state_value || 0) + repliesSent));
  }

  return { usersChecked: activeSettings.length, repliesSent };
}
