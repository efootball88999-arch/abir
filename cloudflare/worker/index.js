import { verifyFirebaseIdToken } from "./auth.js";
import {
  clearAutoReplyHistory,
  deleteAutoReplyRule,
  getAutoReplySettings,
  listAutoReplyHistory,
  listAutoReplyRules,
  matchAutoReply,
  processAutoReplies,
  saveAutoReplySettings,
  upsertAutoReplyRule,
} from "./autoReply.js";
import {
  cancelScheduledMessage,
  createScheduledMessage,
  deleteScheduledMessage,
  executeScheduledRow,
  getScheduledMessageById,
  listScheduledMessages,
  processDueScheduledMessages,
  updateScheduledMessage,
} from "./scheduled.js";
import {
  buildCorsHeaders,
  checkRateLimit,
  getWorkerStateMap,
  HttpError,
  isValidId,
  jsonResponse,
  logError,
  readJsonBody,
  setWorkerState,
} from "./security.js";
import { formatInTimeZone } from "./timezone.js";

async function buildDashboard(db, ownerUid) {
  const counts = await db
    .prepare(
      `SELECT
        COUNT(*) AS total_scheduled,
        SUM(CASE WHEN status = 'pending' THEN 1 ELSE 0 END) AS pending_count,
        SUM(CASE WHEN status = 'sent' THEN 1 ELSE 0 END) AS sent_count,
        SUM(CASE WHEN status = 'failed' THEN 1 ELSE 0 END) AS failed_count,
        SUM(CASE WHEN status = 'paused' THEN 1 ELSE 0 END) AS paused_count,
        SUM(sent_count) AS total_cycles_sent
      FROM scheduled_messages WHERE owner_uid = ?`
    )
    .bind(ownerUid)
    .first();

  const nextRow = await db
    .prepare(
      "SELECT id, text, file_name, target_chat_titles_json, scheduled_at_ms, timezone_id, recurrence " +
        "FROM scheduled_messages WHERE owner_uid = ? AND status = 'pending' " +
        "ORDER BY scheduled_at_ms ASC LIMIT 1"
    )
    .bind(ownerUid)
    .first();

  const rulesRow = await db
    .prepare("SELECT COUNT(*) AS total, SUM(CASE WHEN enabled = 1 THEN 1 ELSE 0 END) AS active FROM auto_reply_rules WHERE owner_uid = ?")
    .bind(ownerUid)
    .first();

  const historyRow = await db
    .prepare("SELECT COUNT(*) AS total, SUM(CASE WHEN status = 'sent' THEN 1 ELSE 0 END) AS sent FROM auto_reply_history WHERE owner_uid = ?")
    .bind(ownerUid)
    .first();

  const settings = await getAutoReplySettings(db, ownerUid);
  const state = await getWorkerStateMap(db, [
    "last_cron_at_ms",
    "last_successful_execution_ms",
    "last_cron_error",
  ]);

  const lastOkMs = Number(state.last_successful_execution_ms || 0);
  const serverStatus = state.last_cron_error
    ? "degraded"
    : lastOkMs > 0
      ? "online"
      : "idle";

  return {
    scheduledMessages: Number(counts?.total_scheduled || 0),
    pendingMessages: Number(counts?.pending_count || 0),
    sentMessages: Number(counts?.sent_count || 0),
    totalSentCycles: Number(counts?.total_cycles_sent || 0),
    failedMessages: Number(counts?.failed_count || 0),
    pausedMessages: Number(counts?.paused_count || 0),
    activeAutoReplyRules: Number(rulesRow?.active || 0),
    totalAutoReplyRules: Number(rulesRow?.total || 0),
    autoReplyHistoryCount: Number(historyRow?.total || 0),
    autoRepliesSent: Number(historyRow?.sent || 0),
    nextScheduledMessage: nextRow
      ? {
          id: nextRow.id,
          preview: nextRow.text || (nextRow.file_name ? `📎 ${nextRow.file_name}` : ""),
          scheduledAtMs: Number(nextRow.scheduled_at_ms),
          scheduledAtFormatted: formatInTimeZone(Number(nextRow.scheduled_at_ms), nextRow.timezone_id),
          timeZoneId: nextRow.timezone_id,
          recurrence: nextRow.recurrence,
        }
      : null,
    autoReplySettings: settings,
    serverStatus,
    lastCronAtMs: Number(state.last_cron_at_ms || 0),
    lastSuccessfulExecutionMs: lastOkMs,
    lastCronError: state.last_cron_error || "",
  };
}

export async function handleRequest(request, env, options = {}) {
  const url = new URL(request.url);
  const path = url.pathname.replace(/\/+$/, "") || "/";
  const method = request.method.toUpperCase();

  if (method === "OPTIONS") {
    return new Response(null, { status: 204, headers: buildCorsHeaders(request, env) });
  }

  try {
    // Public lightweight health check (no sensitive data exposed)
    if (path === "/api/health" && method === "GET") {
      const state = await getWorkerStateMap(env.DB, [
        "last_successful_execution_ms",
        "last_cron_at_ms",
      ]);
      return jsonResponse(
        {
          ok: true,
          service: "pipchat-automation-worker",
          projectId: env.FIREBASE_PROJECT_ID,
          defaultTimeZone: env.DEFAULT_TIMEZONE || "Asia/Dhaka",
          lastCronAtMs: Number(state.last_cron_at_ms || 0),
          lastSuccessfulExecutionMs: Number(state.last_successful_execution_ms || 0),
        },
        200,
        request,
        env
      );
    }

    // All /api/* routes below REQUIRE a verified Firebase Authentication ID Token
    if (!path.startsWith("/api/")) {
      throw new HttpError(404, "Endpoint not found.");
    }

    const user = await verifyFirebaseIdToken(request, env, {
      jwks: options.jwks,
      fetchImpl: options.fetchImpl,
      nowMs: options.nowMs,
    });

    // D1-backed per-user rate limit
    const limit = Math.max(10, Math.min(300, Number(env.RATE_LIMIT_PER_MINUTE || 60)));
    const rl = await checkRateLimit(env.DB, `uid:${user.uid}`, limit, options.nowMs ?? Date.now());
    if (!rl.allowed) {
      throw new HttpError(429, "Rate limit exceeded. Please wait a minute and try again.");
    }

    // Dashboard summary
    if (path === "/api/dashboard" && method === "GET") {
      const dashboard = await buildDashboard(env.DB, user.uid);
      return jsonResponse(dashboard, 200, request, env);
    }

    // Error logs (scoped strictly to the signed-in user)
    if (path === "/api/logs" && method === "GET") {
      const res = await env.DB
        .prepare("SELECT id, level, scope, ref_id, message, details, created_at_ms FROM error_logs WHERE owner_uid = ? ORDER BY created_at_ms DESC LIMIT 50")
        .bind(user.uid)
        .all();
      return jsonResponse({ logs: res.results || [] }, 200, request, env);
    }

    // Optional FCM token registration for push notifications
    if (path === "/api/fcm/register" && method === "POST") {
      const body = await readJsonBody(request, 16_000);
      const token = String(body.token || "").trim();
      if (token.length < 20 || token.length > 4096) {
        throw new HttpError(400, "Invalid FCM registration token.");
      }
      await env.DB
        .prepare(
          "INSERT INTO user_fcm_tokens (owner_uid, token, platform, updated_at_ms) VALUES (?, ?, ?, ?) " +
            "ON CONFLICT(owner_uid, token) DO UPDATE SET updated_at_ms = excluded.updated_at_ms"
        )
        .bind(user.uid, token, "android", Date.now())
        .run();
      return jsonResponse({ registered: true }, 200, request, env);
    }

    // --- Scheduled Messages CRUD ---
    if (path === "/api/scheduled" && method === "GET") {
      const status = url.searchParams.get("status") || "";
      const items = await listScheduledMessages(env.DB, user.uid, status);
      return jsonResponse({ items }, 200, request, env);
    }

    if (path === "/api/scheduled" && method === "POST") {
      const body = await readJsonBody(request);
      const idemKey = request.headers.get("Idempotency-Key") || "";
      const created = await createScheduledMessage(env, user, body, idemKey, options);
      return jsonResponse(created, created.deduplicated ? 200 : 201, request, env);
    }

    const schMatch = /^\/api\/scheduled\/([^/]+)(\/(cancel|reschedule|send-now))?$/.exec(path);
    if (schMatch) {
      const id = schMatch[1];
      const action = schMatch[3] || "";
      if (!isValidId(id, 80)) throw new HttpError(400, "Invalid schedule ID.");

      if (!action && method === "GET") {
        return jsonResponse(await getScheduledMessageById(env.DB, user.uid, id), 200, request, env);
      }
      if (!action && (method === "PATCH" || method === "PUT")) {
        const body = await readJsonBody(request);
        return jsonResponse(await updateScheduledMessage(env, user, id, body, options), 200, request, env);
      }
      if (!action && method === "DELETE") {
        return jsonResponse(await deleteScheduledMessage(env.DB, user.uid, id), 200, request, env);
      }
      if (action === "cancel" && method === "POST") {
        return jsonResponse(await cancelScheduledMessage(env.DB, user.uid, id), 200, request, env);
      }
      if (action === "reschedule" && method === "POST") {
        const body = await readJsonBody(request);
        return jsonResponse(
          await updateScheduledMessage(
            env,
            user,
            id,
            {
              scheduledAtMs: body.scheduledAtMs,
              timeZoneId: body.timeZoneId,
              recurrence: body.recurrence,
              status: "pending",
            },
            options
          ),
          200,
          request,
          env
        );
      }
      if (action === "send-now" && method === "POST") {
        const row = await env.DB
          .prepare("SELECT * FROM scheduled_messages WHERE id = ? AND owner_uid = ?")
          .bind(id, user.uid)
          .first();
        if (!row) throw new HttpError(404, "Scheduled message not found.");
        if (row.status === "paused" || row.status === "cancelled") {
          await env.DB
            .prepare("UPDATE scheduled_messages SET status = 'pending', updated_at_ms = ? WHERE id = ?")
            .bind(Date.now(), id)
            .run();
        }
        const out = await executeScheduledRow(env, row, options);
        return jsonResponse(out, 200, request, env);
      }
    }

    // --- Auto Reply Settings / Rules / History / Preview ---
    if (path === "/api/auto-reply/settings" && method === "GET") {
      return jsonResponse(await getAutoReplySettings(env.DB, user.uid), 200, request, env);
    }
    if (path === "/api/auto-reply/settings" && (method === "PUT" || method === "PATCH" || method === "POST")) {
      const body = await readJsonBody(request, 64_000);
      return jsonResponse(await saveAutoReplySettings(env.DB, user, body), 200, request, env);
    }
    if (path === "/api/auto-reply/rules" && method === "GET") {
      return jsonResponse({ rules: await listAutoReplyRules(env.DB, user.uid) }, 200, request, env);
    }
    if (path === "/api/auto-reply/rules" && method === "POST") {
      const body = await readJsonBody(request, 64_000);
      return jsonResponse(await upsertAutoReplyRule(env.DB, user.uid, body), 201, request, env);
    }
    const ruleMatch = /^\/api\/auto-reply\/rules\/([^/]+)$/.exec(path);
    if (ruleMatch) {
      const ruleId = ruleMatch[1];
      if (!isValidId(ruleId, 80)) throw new HttpError(400, "Invalid rule ID.");
      if (method === "PATCH" || method === "PUT") {
        const body = await readJsonBody(request, 64_000);
        return jsonResponse(await upsertAutoReplyRule(env.DB, user.uid, body, ruleId), 200, request, env);
      }
      if (method === "DELETE") {
        return jsonResponse(await deleteAutoReplyRule(env.DB, user.uid, ruleId), 200, request, env);
      }
    }
    if (path === "/api/auto-reply/history" && method === "GET") {
      return jsonResponse({ history: await listAutoReplyHistory(env.DB, user.uid) }, 200, request, env);
    }
    if (path === "/api/auto-reply/history" && method === "DELETE") {
      return jsonResponse(await clearAutoReplyHistory(env.DB, user.uid), 200, request, env);
    }
    if (path === "/api/auto-reply/test" && method === "POST") {
      const body = await readJsonBody(request, 16_000);
      const settingsRow = await env.DB
        .prepare("SELECT * FROM auto_reply_settings WHERE owner_uid = ?")
        .bind(user.uid)
        .first();
      const rulesRes = await env.DB
        .prepare("SELECT * FROM auto_reply_rules WHERE owner_uid = ? AND enabled = 1 ORDER BY priority DESC")
        .bind(user.uid)
        .all();
      const matched = matchAutoReply(
        String(body.text || ""),
        rulesRes.results || [],
        settingsRow || { preset_mode: "normal", default_reply_enabled: 0 },
        String(body.chatId || ""),
        String(body.senderId || "")
      );
      return jsonResponse({ match: matched }, 200, request, env);
    }

    throw new HttpError(404, "Endpoint not found.");
  } catch (err) {
    const status = err instanceof HttpError ? err.status : 500;
    const message = err instanceof HttpError ? err.message : "Internal server error.";
    if (status >= 500) {
      await logError(env.DB, {
        scope: "http_handler",
        refId: `${method} ${path}`,
        message: err.message || String(err),
        details: err.stack || "",
      });
    }
    return jsonResponse({ error: message }, status, request, env);
  }
}

export async function handleScheduled(env, options = {}) {
  const now = options.nowMs ?? Date.now();
  await setWorkerState(env.DB, "last_cron_at_ms", String(now));
  try {
    const scheduledStats = await processDueScheduledMessages(env, { ...options, nowMs: now });
    const autoReplyStats = await processAutoReplies(env, { ...options, nowMs: now });
    await setWorkerState(env.DB, "last_successful_execution_ms", String(Date.now()));
    await setWorkerState(env.DB, "last_cron_error", "");
    return { ok: true, scheduled: scheduledStats, autoReply: autoReplyStats };
  } catch (err) {
    const msg = err.message || String(err);
    await setWorkerState(env.DB, "last_cron_error", msg.slice(0, 300));
    await logError(env.DB, {
      scope: "cron_trigger",
      message: "Cron execution failed",
      details: msg,
    });
    return { ok: false, error: msg };
  }
}

export default {
  async fetch(request, env, ctx) {
    return handleRequest(request, env);
  },
  async scheduled(event, env, ctx) {
    ctx.waitUntil(handleScheduled(env, { nowMs: event.scheduledTime || Date.now() }));
  },
};
