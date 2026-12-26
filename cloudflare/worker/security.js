const SECRET_CHAT_PREFIXES = ["secret_", "sc_"];

export function isSecretChatId(chatId, chatType = "") {
  const cid = String(chatId || "").trim();
  if (SECRET_CHAT_PREFIXES.some((p) => cid.startsWith(p))) return true;
  return String(chatType || "").toLowerCase() === "secret";
}

export function isValidId(id, maxLen = 128) {
  if (typeof id !== "string") return false;
  return id.length >= 1 && id.length <= maxLen && /^[a-zA-Z0-9_-]+$/.test(id);
}

export function safeJsonParse(raw, fallback) {
  try {
    return raw ? JSON.parse(raw) : fallback;
  } catch {
    return fallback;
  }
}

export function buildCorsHeaders(request, env) {
  const origin = request.headers.get("Origin");
  if (!origin) return {};
  const allowedList = String(env.ALLOWED_ORIGINS || "")
    .split(",")
    .map((s) => s.trim())
    .filter(Boolean);
  if (allowedList.length === 0 || !allowedList.includes(origin)) {
    return {};
  }
  return {
    "Access-Control-Allow-Origin": origin,
    "Access-Control-Allow-Methods": "GET,POST,PUT,PATCH,DELETE,OPTIONS",
    "Access-Control-Allow-Headers": "Authorization,Content-Type,Idempotency-Key",
    "Access-Control-Max-Age": "600",
    "Vary": "Origin",
  };
}

export function jsonResponse(data, status = 200, request = null, env = {}) {
  const cors = request ? buildCorsHeaders(request, env) : {};
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      "X-Content-Type-Options": "nosniff",
      ...cors,
    },
  });
}

export async function readJsonBody(request, maxBytes = 900_000) {
  const lenHeader = Number(request.headers.get("Content-Length") || 0);
  if (lenHeader > maxBytes) {
    throw new HttpError(413, "Request payload is too large.");
  }
  const text = await request.text();
  if (text.length > maxBytes) {
    throw new HttpError(413, "Request payload is too large.");
  }
  if (!text.trim()) return {};
  try {
    const parsed = JSON.parse(text);
    if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) {
      throw new HttpError(400, "JSON body must be an object.");
    }
    return parsed;
  } catch (err) {
    if (err instanceof HttpError) throw err;
    throw new HttpError(400, "Invalid JSON body.");
  }
}

export class HttpError extends Error {
  constructor(status, message) {
    super(message);
    this.status = status;
  }
}

/**
 * Fixed-window D1-backed rate limiter (Cloudflare Free Plan friendly, zero extra services).
 */
export async function checkRateLimit(db, rateKey, limitPerMinute = 60, nowMs = Date.now()) {
  const windowMs = 60_000;
  const row = await db
    .prepare("SELECT window_start_ms, count FROM rate_limits WHERE rate_key = ?")
    .bind(rateKey)
    .first();

  if (!row || nowMs - Number(row.window_start_ms) >= windowMs) {
    await db
      .prepare(
        "INSERT INTO rate_limits (rate_key, window_start_ms, count) VALUES (?, ?, 1) " +
          "ON CONFLICT(rate_key) DO UPDATE SET window_start_ms = excluded.window_start_ms, count = 1"
      )
      .bind(rateKey, nowMs)
      .run();
    return { allowed: true, remaining: Math.max(0, limitPerMinute - 1) };
  }

  const nextCount = Number(row.count) + 1;
  if (nextCount > limitPerMinute) {
    return { allowed: false, remaining: 0 };
  }

  await db
    .prepare("UPDATE rate_limits SET count = ? WHERE rate_key = ?")
    .bind(nextCount, rateKey)
    .run();
  return { allowed: true, remaining: Math.max(0, limitPerMinute - nextCount) };
}

export async function logError(db, { level = "error", scope, ownerUid = "", refId = "", message, details = "" }) {
  try {
    const id = `log_${Date.now()}_${crypto.randomUUID().slice(0, 8)}`;
    await db
      .prepare(
        "INSERT INTO error_logs (id, level, scope, owner_uid, ref_id, message, details, created_at_ms) " +
          "VALUES (?, ?, ?, ?, ?, ?, ?, ?)"
      )
      .bind(
        id,
        ["info", "warn", "error"].includes(level) ? level : "error",
        String(scope || "worker").slice(0, 60),
        String(ownerUid || "").slice(0, 128),
        String(refId || "").slice(0, 128),
        String(message || "Unknown error").slice(0, 400),
        String(details || "").slice(0, 1500),
        Date.now()
      )
      .run();
  } catch (err) {
    console.error("Failed to persist error log:", err);
  }
}

export async function setWorkerState(db, key, value) {
  await db
    .prepare(
      "INSERT INTO worker_state (state_key, state_value, updated_at_ms) VALUES (?, ?, ?) " +
        "ON CONFLICT(state_key) DO UPDATE SET state_value = excluded.state_value, updated_at_ms = excluded.updated_at_ms"
    )
    .bind(String(key).slice(0, 64), String(value ?? "").slice(0, 500), Date.now())
    .run();
}

export async function getWorkerStateMap(db, keys) {
  const result = {};
  for (const k of keys) {
    const row = await db
      .prepare("SELECT state_value, updated_at_ms FROM worker_state WHERE state_key = ?")
      .bind(k)
      .first();
    result[k] = row ? row.state_value : "";
  }
  return result;
}
