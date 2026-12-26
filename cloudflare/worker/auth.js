import { HttpError } from "./security.js";

const FIREBASE_JWKS_URL =
  "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";

let cachedJwks = null;
let cachedJwksExpiresAtMs = 0;

function base64UrlToUint8Array(input) {
  const padLen = (4 - (input.length % 4)) % 4;
  const base64 = (input + "=".repeat(padLen)).replace(/-/g, "+").replace(/_/g, "/");
  const bin = atob(base64);
  const bytes = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
  return bytes;
}

function decodeJwtPart(part) {
  const bytes = base64UrlToUint8Array(part);
  return JSON.parse(new TextDecoder().decode(bytes));
}

async function fetchGoogleJwks(fetchImpl = fetch) {
  const now = Date.now();
  if (cachedJwks && now < cachedJwksExpiresAtMs) return cachedJwks;

  const res = await fetchImpl(FIREBASE_JWKS_URL, { method: "GET" });
  if (!res.ok) {
    throw new HttpError(503, "Unable to fetch Firebase token verification keys.");
  }
  const cacheControl = res.headers.get("Cache-Control") || "";
  const maxAgeMatch = /max-age=(\d+)/i.exec(cacheControl);
  const ttlSec = maxAgeMatch ? Math.min(21600, Math.max(300, Number(maxAgeMatch[1]))) : 3600;
  const data = await res.json();
  if (!data || !Array.isArray(data.keys)) {
    throw new HttpError(503, "Invalid Firebase JWKS response.");
  }
  cachedJwks = data.keys;
  cachedJwksExpiresAtMs = now + ttlSec * 1000;
  return cachedJwks;
}

/**
 * Verifies a Firebase Authentication ID Token (RS256 JWT) strictly per Firebase Auth specs.
 * Rejects missing, expired, wrong-project, wrong-issuer, or tampered tokens.
 */
export async function verifyFirebaseIdToken(request, env, options = {}) {
  const authHeader = request.headers.get("Authorization") || "";
  if (!authHeader.startsWith("Bearer ")) {
    throw new HttpError(401, "Missing Bearer Firebase ID token.");
  }
  const token = authHeader.slice(7).trim();
  if (!token) throw new HttpError(401, "Empty Firebase ID token.");

  const projectId = String(env.FIREBASE_PROJECT_ID || "").trim();
  if (!projectId) throw new HttpError(500, "Server missing FIREBASE_PROJECT_ID.");

  const segments = token.split(".");
  if (segments.length !== 3) {
    throw new HttpError(401, "Malformed Firebase ID token.");
  }
  let header;
  let payload;
  try {
    header = decodeJwtPart(segments[0]);
    payload = decodeJwtPart(segments[1]);
  } catch {
    throw new HttpError(401, "Unable to decode Firebase ID token.");
  }

  if (header.alg !== "RS256" || !header.kid) {
    throw new HttpError(401, "Unsupported JWT algorithm or missing key id.");
  }

  const nowSec = Math.floor((options.nowMs ?? Date.now()) / 1000);
  const expectedIssuer = `https://securetoken.google.com/${projectId}`;

  if (payload.iss !== expectedIssuer) {
    throw new HttpError(401, "Token issuer mismatch.");
  }
  if (payload.aud !== projectId) {
    throw new HttpError(401, "Token audience mismatch.");
  }
  if (typeof payload.sub !== "string" || payload.sub.length < 1 || payload.sub.length > 128) {
    throw new HttpError(401, "Invalid token subject (uid).");
  }
  if (typeof payload.exp !== "number" || payload.exp <= nowSec - 30) {
    throw new HttpError(401, "Firebase ID token has expired.");
  }
  if (typeof payload.iat !== "number" || payload.iat > nowSec + 300) {
    throw new HttpError(401, "Firebase ID token issued in the future.");
  }

  const jwks = options.jwks || (await fetchGoogleJwks(options.fetchImpl || fetch));
  const jwk = jwks.find((k) => k.kid === header.kid);
  if (!jwk) {
    throw new HttpError(401, "Unknown Firebase token signing key.");
  }

  let cryptoKey;
  try {
    cryptoKey = await crypto.subtle.importKey(
      "jwk",
      jwk,
      { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
      false,
      ["verify"]
    );
  } catch {
    throw new HttpError(401, "Failed to import verification key.");
  }

  const signedBytes = new TextEncoder().encode(`${segments[0]}.${segments[1]}`);
  const sigBytes = base64UrlToUint8Array(segments[2]);
  const valid = await crypto.subtle.verify("RSASSA-PKCS1-v1_5", cryptoKey, sigBytes, signedBytes);
  if (!valid) {
    throw new HttpError(401, "Invalid Firebase ID token signature.");
  }

  return {
    uid: payload.sub,
    email: typeof payload.email === "string" ? payload.email : "",
    name: typeof payload.name === "string" ? payload.name : "",
  };
}

export function clearJwksCacheForTests() {
  cachedJwks = null;
  cachedJwksExpiresAtMs = 0;
}
