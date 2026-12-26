import {
  buildPipChatMessagePayload,
  firestoreCreateIfMissing,
  firestoreGetDoc,
  firestorePatchFields,
  getGoogleAccessToken,
  sendFcmNotification,
} from "./firebase.js";
import {
  HttpError,
  isSecretChatId,
  isValidId,
  logError,
  safeJsonParse,
  setWorkerState,
} from "./security.js";
import {
  computeNextOccurrenceMs,
  DEFAULT_TIMEZONE,
  formatInTimeZone,
  safeTimeZone,
} from "./timezone.js";

const SCHEDULED_PREFIX = "sch_";
const STALE_SENDING_MS = 5 * 60 * 1000;

function mapRowToApi(row) {
  const targetChatIds = safeJsonParse(row.target_chat_ids_json, []);
  const targetChatTitles = safeJsonParse(row.target_chat_titles_json, []);
  return {
    id: row.id,
    ownerUid: row.owner_uid,
    idempotencyKey: row.idempotency_key,
    targetChatIds,
    targetChatTitles,
    text: row.text,
    messageType: row.message_type,
    fileName: row.file_name,
    fileSizeBytes: Number(row.file_size_bytes || 0),
    mediaMimeType: row.media_mime_type,
    hasMedia: Boolean(row.media_base64),
    scheduledAtMs: Number(row.scheduled_at_ms),
    scheduledAtFormatted: formatInTimeZone(Number(row.scheduled_at_ms), row.timezone_id),
    timeZoneId: row.timezone_id,
    recurrence: row.recurrence,
    customIntervalHours: Number(row.custom_interval_hours || 24),
    status: row.status,
    retryCount: Number(row.retry_count || 0),
    maxRetries: Number(row.max_retries || 3),
    sentCount: Number(row.sent_count || 0),
    lastSentAtMs: Number(row.last_sent_at_ms || 0),
    lastError: row.last_error || "",
    senderName: row.sender_name || "User",
    isSecretChat: Boolean(row.is_secret_chat),
    createdAtMs: Number(row.created_at_ms),
    updatedAtMs: Number(row.updated_at_ms),
  };
}

async function verifyChatsMembership(env, ownerUid, chatIds, options = {}) {
  const accessToken = options.accessToken || (await getGoogleAccessToken(env, options.fetchImpl || fetch));
  const verified = [];
  for (const chatId of chatIds) {
    if (!isValidId(chatId)) throw new HttpError(400, `Invalid chat ID: ${chatId}`);
    if (isSecretChatId(chatId)) {
      throw new HttpError(
        403,
        "Secret Chats are End-to-End Encrypted. Plaintext scheduling on the server is blocked to protect your encryption keys."
      );
    }
    const chatDoc = await firestoreGetDoc(env, `chats/${chatId}`, {
      accessToken,
      fetchImpl: options.fetchImpl,
    });
    if (!chatDoc) {
      throw new HttpError(404, `Chat not found: ${chatId}`);
    }
    if (isSecretChatId(chatId, chatDoc.data?.chatType)) {
      throw new HttpError(
        403,
        "Secret Chats are End-to-End Encrypted. Plaintext scheduling on the server is blocked."
      );
    }
    const members = Array.isArray(chatDoc.data?.memberUids) ? chatDoc.data.memberUids : [];
    if (!members.includes(ownerUid)) {
      throw new HttpError(403, `You are not a member of chat: ${chatId}`);
    }
    verified.push({ id: chatId, title: String(chatDoc.data?.title || "Chat"), memberUids: members });
  }
  return verified;
}

export async function listScheduledMessages(db, ownerUid, statusFilter = "") {
  const allowedStatuses = ["pending", "sending", "sent", "failed", "paused", "cancelled"];
  if (statusFilter && allowedStatuses.includes(statusFilter)) {
    const res = await db
      .prepare(
        "SELECT * FROM scheduled_messages WHERE owner_uid = ? AND status = ? ORDER BY scheduled_at_ms ASC LIMIT 200"
      )
      .bind(ownerUid, statusFilter)
      .all();
    return (res.results || []).map(mapRowToApi);
  }
  const res = await db
    .prepare("SELECT * FROM scheduled_messages WHERE owner_uid = ? ORDER BY scheduled_at_ms ASC LIMIT 200")
    .bind(ownerUid)
    .all();
  return (res.results || []).map(mapRowToApi);
}

export async function getScheduledMessageById(db, ownerUid, id) {
  const row = await db
    .prepare("SELECT * FROM scheduled_messages WHERE id = ? AND owner_uid = ?")
    .bind(id, ownerUid)
    .first();
  if (!row) throw new HttpError(404, "Scheduled message not found.");
  return mapRowToApi(row);
}

export async function createScheduledMessage(env, user, body, idempotencyHeader = "", options = {}) {
  const db = env.DB;
  const now = Date.now();
  const idempotencyKey = String(
    idempotencyHeader || body.idempotencyKey || body.uniqueMessageId || crypto.randomUUID()
  )
    .replace(/[^a-zA-Z0-9_-]/g, "")
    .slice(0, 80);
  if (idempotencyKey.length < 4) {
    throw new HttpError(400, "Idempotency key must be at least 4 characters.");
  }

  // Return existing row immediately if client retries same Idempotency-Key
  const existing = await db
    .prepare("SELECT * FROM scheduled_messages WHERE owner_uid = ? AND idempotency_key = ?")
    .bind(user.uid, idempotencyKey)
    .first();
  if (existing) {
    return { item: mapRowToApi(existing), deduplicated: true };
  }

  const rawChatIds = Array.isArray(body.targetChatIds)
    ? body.targetChatIds
    : body.chatId
      ? [body.chatId]
      : [];
  const chatIds = [...new Set(rawChatIds.map((c) => String(c || "").trim()).filter(Boolean))].slice(0, 20);
  if (chatIds.length === 0) {
    throw new HttpError(400, "Select at least one recipient chat or group.");
  }

  const text = String(body.text || "").trim().slice(0, 2000);
  const messageType = ["text", "image", "video", "file", "document"].includes(body.messageType)
    ? body.messageType
    : "text";
  const mediaBase64 = String(body.mediaBase64 || "").slice(0, 650_000);
  const thumbBase64 = String(body.thumbBase64 || "").slice(0, 140_000);
  const mediaMimeType = String(body.mediaMimeType || "").slice(0, 128);
  const fileName = String(body.fileName || "").slice(0, 240);
  const fileSizeBytes = Math.max(0, Math.min(104_857_600, Number(body.fileSizeBytes || 0)));

  if (!text && !mediaBase64 && !fileName) {
    throw new HttpError(400, "Message text or attachment is required.");
  }

  const scheduledAtMs = Number(body.scheduledAtMs || 0);
  if (!Number.isFinite(scheduledAtMs) || scheduledAtMs <= 0) {
    throw new HttpError(400, "Valid scheduledAtMs timestamp is required.");
  }

  const timeZoneId = safeTimeZone(body.timeZoneId || env.DEFAULT_TIMEZONE || DEFAULT_TIMEZONE);
  const recurrence = ["once", "daily", "weekly", "monthly", "custom"].includes(body.recurrence)
    ? body.recurrence
    : "once";
  const customIntervalHours = Math.max(1, Math.min(8760, Number(body.customIntervalHours || 24)));
  const maxRetries = Math.max(1, Math.min(10, Number(body.maxRetries || 3)));
  const senderName = String(body.senderName || user.name || "User").trim().slice(0, 60);

  // Enforce Secret Chat E2E protection + verify Firestore chat membership
  if (body.isSecretChat === true || chatIds.some((cid) => isSecretChatId(cid))) {
    throw new HttpError(
      403,
      "Secret Chats use End-to-End Encryption. Server-side plaintext scheduling is disabled for Secret Chats."
    );
  }
  const verifiedChats = await verifyChatsMembership(env, user.uid, chatIds, options);
  const targetTitles = Array.isArray(body.targetChatTitles) && body.targetChatTitles.length === chatIds.length
    ? body.targetChatTitles.map((t) => String(t || "Chat").slice(0, 80))
    : verifiedChats.map((c) => c.title);

  const id = String(body.id || "").trim() && isValidId(String(body.id).trim(), 64)
    ? String(body.id).trim()
    : `sm_${Date.now()}_${crypto.randomUUID().replace(/-/g, "").slice(0, 12)}`;

  await db
    .prepare(
      `INSERT INTO scheduled_messages (
        id, owner_uid, idempotency_key, target_chat_ids_json, target_chat_titles_json,
        text, message_type, media_base64, thumb_base64, media_mime_type, file_name, file_size_bytes,
        scheduled_at_ms, timezone_id, recurrence, custom_interval_hours, status,
        retry_count, max_retries, sent_count, last_sent_at_ms, sending_started_at_ms,
        last_error, sender_name, is_secret_chat, encrypted_envelope_json, created_at_ms, updated_at_ms
      ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'pending', 0, ?, 0, 0, 0, '', ?, 0, '', ?, ?)`
    )
    .bind(
      id,
      user.uid,
      idempotencyKey,
      JSON.stringify(chatIds),
      JSON.stringify(targetTitles),
      text,
      messageType,
      mediaBase64,
      thumbBase64,
      mediaMimeType,
      fileName,
      fileSizeBytes,
      Math.floor(scheduledAtMs),
      timeZoneId,
      recurrence,
      customIntervalHours,
      maxRetries,
      senderName,
      now,
      now
    )
    .run();

  const created = await db.prepare("SELECT * FROM scheduled_messages WHERE id = ?").bind(id).first();
  return { item: mapRowToApi(created), deduplicated: false };
}

export async function updateScheduledMessage(env, user, id, body, options = {}) {
  const db = env.DB;
  const existing = await db
    .prepare("SELECT * FROM scheduled_messages WHERE id = ? AND owner_uid = ?")
    .bind(id, user.uid)
    .first();
  if (!existing) throw new HttpError(404, "Scheduled message not found.");

  const nextText = body.text !== undefined ? String(body.text).trim().slice(0, 2000) : existing.text;
  const nextScheduledAtMs = body.scheduledAtMs !== undefined
    ? Math.floor(Number(body.scheduledAtMs))
    : Number(existing.scheduled_at_ms);
  const nextTz = body.timeZoneId !== undefined
    ? safeTimeZone(body.timeZoneId)
    : existing.timezone_id;
  const nextRecurrence = body.recurrence !== undefined &&
    ["once", "daily", "weekly", "monthly", "custom"].includes(body.recurrence)
    ? body.recurrence
    : existing.recurrence;
  const nextCustomHours = body.customIntervalHours !== undefined
    ? Math.max(1, Math.min(8760, Number(body.customIntervalHours)))
    : Number(existing.custom_interval_hours || 24);
  const allowedNextStatuses = ["pending", "paused", "cancelled"];
  const nextStatus = body.status !== undefined && allowedNextStatuses.includes(body.status)
    ? body.status
    : existing.status;

  let nextChatIdsJson = existing.target_chat_ids_json;
  let nextChatTitlesJson = existing.target_chat_titles_json;
  if (Array.isArray(body.targetChatIds) && body.targetChatIds.length > 0) {
    const ids = [...new Set(body.targetChatIds.map((c) => String(c || "").trim()).filter(Boolean))].slice(0, 20);
    const verified = await verifyChatsMembership(env, user.uid, ids, options);
    nextChatIdsJson = JSON.stringify(ids);
    nextChatTitlesJson = JSON.stringify(
      Array.isArray(body.targetChatTitles) && body.targetChatTitles.length === ids.length
        ? body.targetChatTitles.map((t) => String(t || "Chat").slice(0, 80))
        : verified.map((c) => c.title)
    );
  }

  if (!Number.isFinite(nextScheduledAtMs) || nextScheduledAtMs <= 0) {
    throw new HttpError(400, "Invalid scheduledAtMs timestamp.");
  }

  const now = Date.now();
  await db
    .prepare(
      `UPDATE scheduled_messages SET
        target_chat_ids_json = ?, target_chat_titles_json = ?, text = ?,
        scheduled_at_ms = ?, timezone_id = ?, recurrence = ?, custom_interval_hours = ?,
        status = ?, retry_count = CASE WHEN ? = 'pending' THEN 0 ELSE retry_count END,
        last_error = CASE WHEN ? = 'pending' THEN '' ELSE last_error END,
        updated_at_ms = ?
      WHERE id = ? AND owner_uid = ?`
    )
    .bind(
      nextChatIdsJson,
      nextChatTitlesJson,
      nextText,
      nextScheduledAtMs,
      nextTz,
      nextRecurrence,
      nextCustomHours,
      nextStatus,
      nextStatus,
      nextStatus,
      now,
      id,
      user.uid
    )
    .run();

  const updated = await db.prepare("SELECT * FROM scheduled_messages WHERE id = ?").bind(id).first();
  return mapRowToApi(updated);
}

export async function cancelScheduledMessage(db, ownerUid, id) {
  const existing = await db
    .prepare("SELECT id FROM scheduled_messages WHERE id = ? AND owner_uid = ?")
    .bind(id, ownerUid)
    .first();
  if (!existing) throw new HttpError(404, "Scheduled message not found.");
  await db
    .prepare("UPDATE scheduled_messages SET status = 'cancelled', updated_at_ms = ? WHERE id = ? AND owner_uid = ?")
    .bind(Date.now(), id, ownerUid)
    .run();
  const updated = await db.prepare("SELECT * FROM scheduled_messages WHERE id = ?").bind(id).first();
  return mapRowToApi(updated);
}

export async function deleteScheduledMessage(db, ownerUid, id) {
  const res = await db
    .prepare("DELETE FROM scheduled_messages WHERE id = ? AND owner_uid = ?")
    .bind(id, ownerUid)
    .run();
  if ((res.meta?.changes || 0) === 0) throw new HttpError(404, "Scheduled message not found.");
  return { deleted: true, id };
}

/**
 * Atomically executes a single scheduled message row, writing to Firestore with exact PipVoice schema
 * and `currentDocument.exists=false` so concurrent retries or server restarts can NEVER duplicate messages.
 */
export async function executeScheduledRow(env, row, options = {}) {
  const db = env.DB;
  const now = options.nowMs ?? Date.now();
  const fetchImpl = options.fetchImpl || fetch;

  // Atomic claim in D1: only transitions pending -> sending once.
  const claimRes = await db
    .prepare(
      "UPDATE scheduled_messages SET status = 'sending', sending_started_at_ms = ?, updated_at_ms = ? " +
        "WHERE id = ? AND status = 'pending'"
    )
    .bind(now, now, row.id)
    .run();
  if ((claimRes.meta?.changes || 0) === 0) {
    return { delivered: 0, skipped: true };
  }

  // Never send Secret Chat plaintext from server.
  if (Number(row.is_secret_chat) === 1) {
    await db
      .prepare(
        "UPDATE scheduled_messages SET status = 'failed', sending_started_at_ms = 0, " +
          "last_error = 'Blocked: Secret Chat requires device-side E2E encryption.', updated_at_ms = ? WHERE id = ?"
      )
      .bind(now, row.id)
      .run();
    return { delivered: 0, skipped: true };
  }

  const chatIds = safeJsonParse(row.target_chat_ids_json, []);
  const cycle = Number(row.sent_count || 0);
  const errors = [];
  let deliveredCount = 0;

  let accessToken;
  try {
    accessToken = options.accessToken || (await getGoogleAccessToken(env, fetchImpl));
  } catch (err) {
    errors.push(err.message || "Auth failed");
    await logError(db, {
      scope: "scheduled_auth",
      ownerUid: row.owner_uid,
      refId: row.id,
      message: "Failed to acquire Firebase access token",
      details: err.message || String(err),
    });
  }

  if (accessToken) {
    for (const chatId of chatIds) {
      try {
        if (!isValidId(chatId) || isSecretChatId(chatId)) {
          errors.push(`Blocked/invalid chat: ${chatId}`);
          continue;
        }
        const chatDoc = await firestoreGetDoc(env, `chats/${chatId}`, { accessToken, fetchImpl });
        if (!chatDoc) {
          errors.push(`Chat not found: ${chatId}`);
          continue;
        }
        if (isSecretChatId(chatId, chatDoc.data?.chatType)) {
          errors.push("Skipped Secret Chat (E2E protected)");
          continue;
        }
        const members = Array.isArray(chatDoc.data?.memberUids) ? chatDoc.data.memberUids : [];
        if (!members.includes(row.owner_uid)) {
          errors.push(`Unauthorized chat: ${chatId}`);
          continue;
        }

        const msgId = `${SCHEDULED_PREFIX}${String(row.idempotency_key).slice(0, 32)}_${chatId.slice(0, 48)}_${cycle}`
          .replace(/[^a-zA-Z0-9_-]/g, "_")
          .slice(0, 120);

        const payload = buildPipChatMessagePayload({
          chatId,
          senderId: row.owner_uid,
          senderName: row.sender_name || "User",
          memberUids: members,
          text: row.text,
          messageType: row.message_type,
          mediaBase64: row.media_base64,
          thumbBase64: row.thumb_base64,
          mediaMimeType: row.media_mime_type,
          fileName: row.file_name,
          fileSizeBytes: row.file_size_bytes,
          nowDate: new Date(now),
        });

        const createRes = await firestoreCreateIfMissing(
          env,
          `chats/${chatId}/messages/${msgId}`,
          payload,
          { accessToken, fetchImpl }
        );

        if (createRes.created) {
          await firestorePatchFields(
            env,
            `chats/${chatId}`,
            {
              lastMessageText: payload.text.slice(0, 500),
              lastMessageSenderId: row.owner_uid,
              lastMessageSenderName: payload.senderName,
              lastMessageType: payload.messageType,
              lastMessageAt: new Date(now),
              updatedAt: new Date(now),
            },
            { accessToken, fetchImpl }
          );

          // Optional FCM HTTP v1 push notifications to offline recipients
          const recipientUids = members.filter((u) => u && u !== row.owner_uid);
          for (const recipientUid of recipientUids) {
            const tokensRes = await db
              .prepare("SELECT token FROM user_fcm_tokens WHERE owner_uid = ? LIMIT 5")
              .bind(recipientUid)
              .all();
            for (const tk of tokensRes.results || []) {
              await sendFcmNotification(
                env,
                {
                  token: tk.token,
                  title: payload.senderName,
                  body: payload.text,
                  data: { chatId, messageId: msgId, type: "scheduled_message" },
                },
                { accessToken, fetchImpl }
              );
            }
          }
        }
        deliveredCount++;
      } catch (err) {
        const msg = err.message || String(err);
        errors.push(msg.slice(0, 120));
        await logError(db, {
          scope: "scheduled_send",
          ownerUid: row.owner_uid,
          refId: row.id,
          message: `Failed sending to chat ${chatId}`,
          details: msg,
        });
      }
    }
  }

  if (deliveredCount > 0) {
    const nextMs = computeNextOccurrenceMs(
      Number(row.scheduled_at_ms),
      row.recurrence,
      Number(row.custom_interval_hours || 24),
      row.timezone_id
    );
    const isRecurring = nextMs > 0;
    await db
      .prepare(
        `UPDATE scheduled_messages SET
          status = ?, scheduled_at_ms = ?, sent_count = ?, last_sent_at_ms = ?,
          sending_started_at_ms = 0, retry_count = 0, last_error = ?, updated_at_ms = ?
        WHERE id = ?`
      )
      .bind(
        isRecurring ? "pending" : "sent",
        isRecurring ? nextMs : Number(row.scheduled_at_ms),
        cycle + 1,
        now,
        errors.join("; ").slice(0, 500),
        now,
        row.id
      )
      .run();
    return { delivered: deliveredCount, status: isRecurring ? "pending" : "sent", errors };
  }

  const nextRetry = Number(row.retry_count || 0) + 1;
  const maxRetries = Math.max(1, Number(row.max_retries || 3));
  const exhausted = nextRetry >= maxRetries;
  const backoffMs = Math.min(15 * 60_000, Math.pow(3, nextRetry - 1) * 60_000);
  await db
    .prepare(
      `UPDATE scheduled_messages SET
        status = ?, retry_count = ?, scheduled_at_ms = ?, sending_started_at_ms = 0,
        last_error = ?, updated_at_ms = ?
      WHERE id = ?`
    )
    .bind(
      exhausted ? "failed" : "pending",
      nextRetry,
      exhausted ? Number(row.scheduled_at_ms) : now + backoffMs,
      (errors.join("; ") || "Delivery failed").slice(0, 500),
      now,
      row.id
    )
    .run();
  return { delivered: 0, status: exhausted ? "failed" : "pending", errors };
}

/**
 * Cron processor called every 1 minute by Cloudflare Workers Triggers.
 */
export async function processDueScheduledMessages(env, options = {}) {
  const db = env.DB;
  const now = options.nowMs ?? Date.now();
  const limit = Math.max(1, Math.min(50, Number(env.MAX_DUE_PER_CRON || 20)));

  // Recover jobs stuck in 'sending' after a crash/restart
  const staleBefore = now - STALE_SENDING_MS;
  await db
    .prepare(
      "UPDATE scheduled_messages SET status = 'pending', sending_started_at_ms = 0, " +
        "last_error = 'Recovered after interrupted execution', updated_at_ms = ? " +
        "WHERE status = 'sending' AND sending_started_at_ms > 0 AND sending_started_at_ms <= ?"
    )
    .bind(now, staleBefore)
    .run();

  const dueRes = await db
    .prepare(
      "SELECT * FROM scheduled_messages WHERE status = 'pending' AND scheduled_at_ms <= ? " +
        "ORDER BY scheduled_at_ms ASC LIMIT ?"
    )
    .bind(now, limit)
    .all();

  const rows = dueRes.results || [];
  let totalDelivered = 0;
  let totalFailed = 0;

  for (const row of rows) {
    const out = await executeScheduledRow(env, row, { ...options, nowMs: now });
    totalDelivered += out.delivered || 0;
    if (out.status === "failed") totalFailed++;
  }

  if (totalDelivered > 0) {
    const prev = await db
      .prepare("SELECT state_value FROM worker_state WHERE state_key = 'total_scheduled_sent'")
      .first();
    const total = Number(prev?.state_value || 0) + totalDelivered;
    await setWorkerState(db, "total_scheduled_sent", String(total));
  }

  return { scanned: rows.length, delivered: totalDelivered, failed: totalFailed };
}
