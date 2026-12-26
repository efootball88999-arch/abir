const OAUTH_TOKEN_URL = "https://oauth2.googleapis.com/token";
const FIREBASE_SCOPES = [
  "https://www.googleapis.com/auth/datastore",
  "https://www.googleapis.com/auth/firebase.messaging",
].join(" ");

let cachedAccessToken = "";
let cachedAccessTokenExpiresAtMs = 0;

function uint8ToBase64Url(bytes) {
  let bin = "";
  for (let i = 0; i < bytes.length; i++) bin += String.fromCharCode(bytes[i]);
  return btoa(bin).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

function jsonToBase64Url(obj) {
  return uint8ToBase64Url(new TextEncoder().encode(JSON.stringify(obj)));
}

function pemToArrayBuffer(pemRaw) {
  const normalized = String(pemRaw || "").replace(/\\n/g, "\n");
  const stripped = normalized
    .replace(/-----BEGIN [A-Z ]+-----/g, "")
    .replace(/-----END [A-Z ]+-----/g, "")
    .replace(/\s+/g, "");
  if (!stripped) throw new Error("FIREBASE_PRIVATE_KEY is empty or malformed.");
  const bin = atob(stripped);
  const bytes = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
  return bytes.buffer;
}

/**
 * Mints and caches a Google OAuth2 access token from Cloudflare Secret Service Account credentials.
 * Never exposes private keys or credentials to the client app.
 */
export async function getGoogleAccessToken(env, fetchImpl = fetch, options = {}) {
  const now = Date.now();
  if (cachedAccessToken && now < cachedAccessTokenExpiresAtMs - 60_000) {
    return cachedAccessToken;
  }

  const clientEmail = String(env.FIREBASE_SERVICE_ACCOUNT_EMAIL || "").trim();
  const privateKeyPem = String(env.FIREBASE_PRIVATE_KEY || "").trim();
  if (!clientEmail || !privateKeyPem) {
    throw new Error(
      "Missing Cloudflare secrets: FIREBASE_SERVICE_ACCOUNT_EMAIL and FIREBASE_PRIVATE_KEY."
    );
  }

  const key = await crypto.subtle.importKey(
    "pkcs8",
    pemToArrayBuffer(privateKeyPem),
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"]
  );

  const nowSec = Math.floor(now / 1000);
  const headerB64 = jsonToBase64Url({ alg: "RS256", typ: "JWT" });
  const claimB64 = jsonToBase64Url({
    iss: clientEmail,
    scope: FIREBASE_SCOPES,
    aud: OAUTH_TOKEN_URL,
    iat: nowSec,
    exp: nowSec + 3600,
  });
  const unsigned = `${headerB64}.${claimB64}`;
  const signature = await crypto.subtle.sign(
    "RSASSA-PKCS1-v1_5",
    key,
    new TextEncoder().encode(unsigned)
  );
  const assertion = `${unsigned}.${uint8ToBase64Url(new Uint8Array(signature))}`;

  const tokenRes = await fetchImpl(options.oauthTokenUrl || OAUTH_TOKEN_URL, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion,
    }),
  });
  if (!tokenRes.ok) {
    const errText = await tokenRes.text().catch(() => "");
    throw new Error(`OAuth2 token exchange failed (${tokenRes.status}): ${errText.slice(0, 200)}`);
  }
  const tokenJson = await tokenRes.json();
  cachedAccessToken = tokenJson.access_token;
  cachedAccessTokenExpiresAtMs = now + Number(tokenJson.expires_in || 3600) * 1000;
  return cachedAccessToken;
}

export function clearAccessTokenCacheForTests() {
  cachedAccessToken = "";
  cachedAccessTokenExpiresAtMs = 0;
}

// --- Firestore REST API Value Codec ---

export function toFirestoreValue(val) {
  if (val === null || val === undefined) return { nullValue: null };
  if (typeof val === "boolean") return { booleanValue: val };
  if (typeof val === "number") {
    return Number.isInteger(val) ? { integerValue: String(val) } : { doubleValue: val };
  }
  if (typeof val === "string") return { stringValue: val };
  if (val instanceof Date) return { timestampValue: val.toISOString() };
  if (Array.isArray(val)) {
    return { arrayValue: { values: val.map((item) => toFirestoreValue(item)) } };
  }
  if (typeof val === "object") {
    const fields = {};
    for (const [k, v] of Object.entries(val)) {
      if (v !== undefined) fields[k] = toFirestoreValue(v);
    }
    return { mapValue: { fields } };
  }
  return { stringValue: String(val) };
}

export function fromFirestoreValue(fv) {
  if (!fv || typeof fv !== "object") return undefined;
  if ("nullValue" in fv) return null;
  if ("booleanValue" in fv) return Boolean(fv.booleanValue);
  if ("integerValue" in fv) return Number(fv.integerValue);
  if ("doubleValue" in fv) return Number(fv.doubleValue);
  if ("stringValue" in fv) return fv.stringValue;
  if ("timestampValue" in fv) return fv.timestampValue;
  if ("arrayValue" in fv) {
    return Array.isArray(fv.arrayValue?.values)
      ? fv.arrayValue.values.map(fromFirestoreValue)
      : [];
  }
  if ("mapValue" in fv) {
    const out = {};
    for (const [k, v] of Object.entries(fv.mapValue?.fields || {})) {
      out[k] = fromFirestoreValue(v);
    }
    return out;
  }
  return undefined;
}

export function fromFirestoreDocument(doc) {
  if (!doc || !doc.name) return null;
  const id = doc.name.split("/").pop();
  const data = {};
  for (const [k, v] of Object.entries(doc.fields || {})) {
    data[k] = fromFirestoreValue(v);
  }
  return { id, path: doc.name, data };
}

export function firestoreBaseUrl(env, options = {}) {
  const projectId = env.FIREBASE_PROJECT_ID;
  const databaseId = env.FIRESTORE_DATABASE_ID || "(default)";
  const apiRoot = options.firestoreApiBase || "https://firestore.googleapis.com";
  return `${apiRoot}/v1/projects/${projectId}/databases/${databaseId}/documents`;
}

export async function firestoreGetDoc(env, docPath, options = {}) {
  const fetchImpl = options.fetchImpl || fetch;
  const token = options.accessToken || (await getGoogleAccessToken(env, fetchImpl, options));
  const res = await fetchImpl(`${firestoreBaseUrl(env, options)}/${docPath}`, {
    method: "GET",
    headers: { Authorization: `Bearer ${token}` },
  });
  if (res.status === 404) return null;
  if (!res.ok) {
    const errText = await res.text().catch(() => "");
    throw new Error(`Firestore GET ${docPath} failed (${res.status}): ${errText.slice(0, 200)}`);
  }
  return fromFirestoreDocument(await res.json());
}

/**
 * Creates a document ONLY if it does not already exist (currentDocument.exists=false).
 * Returns { created: true } or { created: false, alreadyExists: true }.
 * This matches Firestore Admin SDK create() semantics for guaranteed zero duplicates.
 */
export async function firestoreCreateIfMissing(env, docPath, dataObj, options = {}) {
  const fetchImpl = options.fetchImpl || fetch;
  const token = options.accessToken || (await getGoogleAccessToken(env, fetchImpl, options));
  const fields = {};
  for (const [k, v] of Object.entries(dataObj)) {
    if (v !== undefined) fields[k] = toFirestoreValue(v);
  }
  const url = `${firestoreBaseUrl(env, options)}/${docPath}?currentDocument.exists=false`;
  const res = await fetchImpl(url, {
    method: "PATCH",
    headers: {
      Authorization: `Bearer ${token}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({ fields }),
  });
  if (res.status === 409 || res.status === 412) {
    return { created: false, alreadyExists: true };
  }
  if (!res.ok) {
    const errText = await res.text().catch(() => "");
    if (/ALREADY_EXISTS|already exists|FAILED_PRECONDITION/i.test(errText)) {
      return { created: false, alreadyExists: true };
    }
    throw new Error(`Firestore CREATE ${docPath} failed (${res.status}): ${errText.slice(0, 240)}`);
  }
  return { created: true, alreadyExists: false, doc: fromFirestoreDocument(await res.json()) };
}

export async function firestorePatchFields(env, docPath, dataObj, options = {}) {
  const fetchImpl = options.fetchImpl || fetch;
  const token = options.accessToken || (await getGoogleAccessToken(env, fetchImpl, options));
  const fields = {};
  const maskParams = [];
  for (const [k, v] of Object.entries(dataObj)) {
    if (v !== undefined) {
      fields[k] = toFirestoreValue(v);
      maskParams.push(`updateMask.fieldPaths=${encodeURIComponent(k)}`);
    }
  }
  const url = `${firestoreBaseUrl(env, options)}/${docPath}?${maskParams.join("&")}`;
  const res = await fetchImpl(url, {
    method: "PATCH",
    headers: {
      Authorization: `Bearer ${token}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({ fields }),
  });
  if (!res.ok) {
    const errText = await res.text().catch(() => "");
    throw new Error(`Firestore PATCH ${docPath} failed (${res.status}): ${errText.slice(0, 240)}`);
  }
  return fromFirestoreDocument(await res.json());
}

export async function firestoreRunQuery(env, parentSubPath, structuredQuery, options = {}) {
  const fetchImpl = options.fetchImpl || fetch;
  const token = options.accessToken || (await getGoogleAccessToken(env, fetchImpl, options));
  const base = firestoreBaseUrl(env, options);
  const url = parentSubPath ? `${base}/${parentSubPath}:runQuery` : `${base}:runQuery`;
  const res = await fetchImpl(url, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${token}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({ structuredQuery }),
  });
  if (!res.ok) {
    const errText = await res.text().catch(() => "");
    throw new Error(`Firestore runQuery failed (${res.status}): ${errText.slice(0, 240)}`);
  }
  const rows = await res.json();
  if (!Array.isArray(rows)) return [];
  return rows.map((r) => (r.document ? fromFirestoreDocument(r.document) : null)).filter(Boolean);
}

/**
 * Exact PipVoice / PipChat `ChatMessage` schema writer.
 * Matches app/src/main/java/com/example/model/BartaModels.kt and firestore.rules 100%.
 */
export function buildPipChatMessagePayload({
  chatId,
  senderId,
  senderName,
  memberUids,
  text,
  messageType = "text",
  mediaBase64 = "",
  thumbBase64 = "",
  mediaMimeType = "",
  fileName = "",
  fileSizeBytes = 0,
  nowDate = new Date(),
}) {
  const safeType = ["text", "image", "video", "file", "document"].includes(messageType)
    ? messageType
    : "text";
  const safeText = (String(text || "").trim() || (fileName ? `📎 ${fileName}` : "Scheduled message")).slice(0, 2000);
  const payload = {
    chatId: String(chatId),
    senderId: String(senderId),
    senderName: String(senderName || "User").slice(0, 60),
    memberUids: memberUids.slice(0, 20),
    text: safeText,
    messageType: safeType,
    starredByUids: [],
    readByUids: [String(senderId)],
    edited: false,
    deleted: false,
    createdAt: nowDate,
    updatedAt: nowDate,
  };
  if (mediaBase64) payload.mediaBase64 = String(mediaBase64).slice(0, 650_000);
  if (thumbBase64) payload.thumbBase64 = String(thumbBase64).slice(0, 140_000);
  if (mediaMimeType) payload.mediaMimeType = String(mediaMimeType).slice(0, 128);
  if (fileName) payload.fileName = String(fileName).slice(0, 240);
  if (Number(fileSizeBytes || 0) > 0) payload.fileSizeBytes = Math.min(104_857_600, Number(fileSizeBytes));
  return payload;
}

/**
 * Sends push notification via FCM HTTP v1 API using the same Service Account OAuth token.
 */
export async function sendFcmNotification(env, { token, title, body, data = {} }, options = {}) {
  if (!token) return { sent: false, reason: "no_token" };
  const fetchImpl = options.fetchImpl || fetch;
  const accessToken = options.accessToken || (await getGoogleAccessToken(env, fetchImpl));
  const fcmBase = options.fcmApiBase || "https://fcm.googleapis.com";
  const url = `${fcmBase}/v1/projects/${env.FIREBASE_PROJECT_ID}/messages:send`;
  const res = await fetchImpl(url, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${accessToken}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({
      message: {
        token,
        notification: {
          title: String(title || "PipVoice").slice(0, 80),
          body: String(body || "New message").slice(0, 180),
        },
        data: Object.fromEntries(
          Object.entries(data).map(([k, v]) => [String(k), String(v ?? "")])
        ),
        android: {
          priority: "HIGH",
        },
      },
    }),
  });
  if (!res.ok) {
    const errText = await res.text().catch(() => "");
    return { sent: false, status: res.status, error: errText.slice(0, 200) };
  }
  return { sent: true };
}
