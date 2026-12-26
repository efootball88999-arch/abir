import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import { DatabaseSync } from "node:sqlite";
import { describe, it, beforeEach } from "node:test";
import { handleRequest, handleScheduled } from "../worker/index.js";
import { toFirestoreValue } from "../worker/firebase.js";
import {
  computeNextOccurrenceMs,
  isWithinDailySchedule,
  zonedDateTimeToUtcMs,
} from "../worker/timezone.js";
import { clearJwksCacheForTests } from "../worker/auth.js";

const PROJECT_ID = "gen-lang-client-0972558167";
const DB_ID = "ai-studio-android-barta-6ec07451-c1e2-4079-973a-d15c5b0613d2";

// Minimal Cloudflare D1 adapter backed by REAL SQLite executing 0001_init.sql
function createRealD1() {
  const sqlite = new DatabaseSync(":memory:");
  const migrationSql = fs.readFileSync(
    new URL("../migrations/0001_init.sql", import.meta.url),
    "utf8"
  );
  sqlite.exec(migrationSql);

  return {
    sqlite,
    prepare(sql) {
      let bound = [];
      const stmt = {
        bind(...args) {
          bound = args;
          return stmt;
        },
        async first() {
          const ps = sqlite.prepare(sql);
          return ps.get(...bound) ?? null;
        },
        async all() {
          const ps = sqlite.prepare(sql);
          return { results: ps.all(...bound) };
        },
        async run() {
          const ps = sqlite.prepare(sql);
          const info = ps.run(...bound);
          return { meta: { changes: Number(info.changes || 0) } };
        },
      };
      return stmt;
    },
  };
}

// Generate real RS256 keypair once for genuine Firebase ID Token JWT signature verification tests
const keyPairPromise = crypto.subtle.generateKey(
  {
    name: "RSASSA-PKCS1-v1_5",
    modulusLength: 2048,
    publicExponent: new Uint8Array([1, 0, 1]),
    hash: "SHA-256",
  },
  true,
  ["sign", "verify"]
);

function b64UrlEncodeBytes(bytes) {
  return Buffer.from(bytes).toString("base64url");
}

function b64UrlEncodeJson(obj) {
  return Buffer.from(JSON.stringify(obj), "utf8").toString("base64url");
}

async function mintTestFirebaseJwt({ uid, name = "Alice", expired = false, aud = PROJECT_ID }) {
  const kp = await keyPairPromise;
  const nowSec = Math.floor(Date.now() / 1000);
  const header = b64UrlEncodeJson({ alg: "RS256", typ: "JWT", kid: "test-kid-1" });
  const payload = b64UrlEncodeJson({
    iss: `https://securetoken.google.com/${PROJECT_ID}`,
    aud,
    sub: uid,
    email: `${uid}@example.com`,
    name,
    iat: nowSec - 10,
    exp: expired ? nowSec - 120 : nowSec + 3600,
  });
  const unsigned = `${header}.${payload}`;
  const sig = await crypto.subtle.sign(
    "RSASSA-PKCS1-v1_5",
    kp.privateKey,
    new TextEncoder().encode(unsigned)
  );
  return `${unsigned}.${b64UrlEncodeBytes(new Uint8Array(sig))}`;
}

async function getTestJwks() {
  const kp = await keyPairPromise;
  const pubJwk = await crypto.subtle.exportKey("jwk", kp.publicKey);
  return [{ ...pubJwk, kid: "test-kid-1", alg: "RS256", use: "sig" }];
}

// In-memory Firestore REST + FCM HTTP v1 fake server verifying real request shapes
function createMockFirebaseFetch({ failNextMessageWrite = false } = {}) {
  const store = new Map();
  const fcmSent = [];
  let shouldFailWrite = failNextMessageWrite;

  const setDoc = (docPath, dataObj) => {
    const fields = {};
    for (const [k, v] of Object.entries(dataObj)) {
      fields[k] = toFirestoreValue(v);
    }
    store.set(docPath, {
      name: `projects/${PROJECT_ID}/databases/${DB_ID}/documents/${docPath}`,
      fields,
    });
  };

  const fetchImpl = async (url, init = {}) => {
    const u = new URL(url);
    const method = (init.method || "GET").toUpperCase();

    if (u.hostname === "fcm.googleapis.com") {
      const body = JSON.parse(init.body || "{}");
      fcmSent.push(body.message);
      return new Response(JSON.stringify({ name: "projects/test/messages/1" }), { status: 200 });
    }

    const prefix = `/v1/projects/${PROJECT_ID}/databases/${DB_ID}/documents`;
    assert.ok(u.pathname.startsWith(prefix), `Unexpected Firestore path: ${u.pathname}`);
    let rest = u.pathname.slice(prefix.length);

    if (rest.endsWith(":runQuery") && method === "POST") {
      const parent = rest.slice(1, -":runQuery".length);
      const q = JSON.parse(init.body || "{}").structuredQuery || {};
      const colId = q.from?.[0]?.collectionId;
      const matches = [];
      for (const [p, doc] of store.entries()) {
        if (parent) {
          if (!p.startsWith(`${parent}/${colId}/`)) continue;
        } else {
          if (!p.startsWith(`${colId}/`) || p.split("/").length !== 2) continue;
        }
        const filter = q.where?.fieldFilter;
        if (filter && filter.op === "ARRAY_CONTAINS") {
          const arr = doc.fields?.[filter.field.fieldPath]?.arrayValue?.values || [];
          if (!arr.some((v) => v.stringValue === filter.value.stringValue)) continue;
        }
        matches.push(doc);
      }
      if (q.orderBy?.[0]) {
        const fp = q.orderBy[0].field.fieldPath;
        const dir = q.orderBy[0].direction === "DESCENDING" ? -1 : 1;
        matches.sort((a, b) => {
          const va = a.fields?.[fp]?.timestampValue || "";
          const vb = b.fields?.[fp]?.timestampValue || "";
          return va < vb ? -dir : va > vb ? dir : 0;
        });
      }
      return new Response(JSON.stringify(matches.map((document) => ({ document }))), { status: 200 });
    }

    const docPath = rest.replace(/^\/+/, "");
    if (method === "GET") {
      const doc = store.get(docPath);
      if (!doc) return new Response(JSON.stringify({ error: "NOT_FOUND" }), { status: 404 });
      return new Response(JSON.stringify(doc), { status: 200 });
    }

    if (method === "PATCH") {
      if (shouldFailWrite && docPath.includes("/messages/")) {
        shouldFailWrite = false;
        return new Response(JSON.stringify({ error: "UNAVAILABLE" }), { status: 503 });
      }
      const body = JSON.parse(init.body || "{}");
      const existsFalse = u.searchParams.get("currentDocument.exists") === "false";
      if (existsFalse && store.has(docPath)) {
        return new Response(JSON.stringify({ error: { status: "ALREADY_EXISTS" } }), { status: 409 });
      }
      const prev = store.get(docPath)?.fields || {};
      const nextDoc = {
        name: `projects/${PROJECT_ID}/databases/${DB_ID}/documents/${docPath}`,
        fields: { ...prev, ...(body.fields || {}) },
      };
      store.set(docPath, nextDoc);
      return new Response(JSON.stringify(nextDoc), { status: 200 });
    }

    return new Response("Unsupported mock call", { status: 500 });
  };

  return {
    store,
    fcmSent,
    setDoc,
    fetchImpl,
    setFailNextWrite(flag) {
      shouldFailWrite = flag;
    },
  };
}

describe("PipChat Cloudflare Workers Backend (D1 + Auth + Firestore REST + FCM v1)", () => {
  let db;
  let env;
  let jwks;
  let mockFb;

  beforeEach(async () => {
    clearJwksCacheForTests();
    db = createRealD1();
    jwks = await getTestJwks();
    mockFb = createMockFirebaseFetch();
    env = {
      DB: db,
      FIREBASE_PROJECT_ID: PROJECT_ID,
      FIRESTORE_DATABASE_ID: DB_ID,
      DEFAULT_TIMEZONE: "Asia/Dhaka",
      RATE_LIMIT_PER_MINUTE: "60",
      ALLOWED_ORIGINS: "https://app.example.com",
    };

    mockFb.setDoc("chats/chat_alice_bob", {
      chatType: "direct",
      title: "Bob",
      memberUids: ["alice", "bob"],
      lastMessageText: "old",
      lastMessageSenderId: "alice",
      lastMessageType: "text",
      lastMessageAt: new Date("2026-12-26T00:00:00.000Z"),
    });
    mockFb.setDoc("chats/secret_alice_bob", {
      chatType: "direct",
      title: "Secret Bob",
      memberUids: ["alice", "bob"],
      lastMessageType: "text",
    });
  });

  const opts = () => ({
    jwks,
    fetchImpl: mockFb.fetchImpl,
    accessToken: "mock-sa-access-token",
  });

  it("blocks unauthorized, expired, and wrong-project requests (401)", async () => {
    const noAuth = await handleRequest(new Request("https://w.test/api/scheduled"), env, opts());
    assert.equal(noAuth.status, 401);

    const expiredTok = await mintTestFirebaseJwt({ uid: "alice", expired: true });
    const expiredRes = await handleRequest(
      new Request("https://w.test/api/scheduled", {
        headers: { Authorization: `Bearer ${expiredTok}` },
      }),
      env,
      opts()
    );
    assert.equal(expiredRes.status, 401);

    const wrongAudTok = await mintTestFirebaseJwt({ uid: "alice", aud: "other-project" });
    const wrongAudRes = await handleRequest(
      new Request("https://w.test/api/scheduled", {
        headers: { Authorization: `Bearer ${wrongAudTok}` },
      }),
      env,
      opts()
    );
    assert.equal(wrongAudRes.status, 401);
  });

  it("enforces chat membership and blocks Secret Chat plaintext scheduling (403)", async () => {
    const malloryTok = await mintTestFirebaseJwt({ uid: "mallory" });
    const notMemberRes = await handleRequest(
      new Request("https://w.test/api/scheduled", {
        method: "POST",
        headers: { Authorization: `Bearer ${malloryTok}`, "Content-Type": "application/json" },
        body: JSON.stringify({
          targetChatIds: ["chat_alice_bob"],
          text: "Intruder!",
          scheduledAtMs: Date.now() + 60_000,
        }),
      }),
      env,
      opts()
    );
    assert.equal(notMemberRes.status, 403);

    const aliceTok = await mintTestFirebaseJwt({ uid: "alice" });
    const secretRes = await handleRequest(
      new Request("https://w.test/api/scheduled", {
        method: "POST",
        headers: { Authorization: `Bearer ${aliceTok}`, "Content-Type": "application/json" },
        body: JSON.stringify({
          targetChatIds: ["secret_alice_bob"],
          text: "Plaintext secret!",
          scheduledAtMs: Date.now() + 60_000,
        }),
      }),
      env,
      opts()
    );
    assert.equal(secretRes.status, 403);
  });

  it("prevents duplicate schedules (Idempotency-Key), delivers offline messages with exact PipVoice schema, and sends FCM v1 push", async () => {
    const aliceTok = await mintTestFirebaseJwt({ uid: "alice", name: "Alice" });
    const dueMs = Date.now() - 5_000;

    // Register Bob's FCM token so offline push fires
    const bobTok = await mintTestFirebaseJwt({ uid: "bob", name: "Bob" });
    const fcmRes = await handleRequest(
      new Request("https://w.test/api/fcm/register", {
        method: "POST",
        headers: { Authorization: `Bearer ${bobTok}`, "Content-Type": "application/json" },
        body: JSON.stringify({ token: "fcm_token_for_bob_device_1234567890" }),
      }),
      env,
      opts()
    );
    assert.equal(fcmRes.status, 200);

    const body = JSON.stringify({
      targetChatIds: ["chat_alice_bob"],
      text: "শুভ সকাল বব!",
      scheduledAtMs: dueMs,
      timeZoneId: "Asia/Dhaka",
    });

    const first = await handleRequest(
      new Request("https://w.test/api/scheduled", {
        method: "POST",
        headers: {
          Authorization: `Bearer ${aliceTok}`,
          "Content-Type": "application/json",
          "Idempotency-Key": "idem_morning_001",
        },
        body,
      }),
      env,
      opts()
    );
    assert.equal(first.status, 201);

    // Retry same Idempotency-Key -> deduplicated!
    const dup = await handleRequest(
      new Request("https://w.test/api/scheduled", {
        method: "POST",
        headers: {
          Authorization: `Bearer ${aliceTok}`,
          "Content-Type": "application/json",
          "Idempotency-Key": "idem_morning_001",
        },
        body,
      }),
      env,
      opts()
    );
    assert.equal(dup.status, 200);
    const dupJson = await dup.json();
    assert.equal(dupJson.deduplicated, true);

    // Execute cron (Bob is completely offline — Worker writes directly to Firestore!)
    const cronRes = await handleScheduled(env, opts());
    assert.equal(cronRes.ok, true);
    assert.equal(cronRes.scheduled.delivered, 1);

    const msgKey = "chats/chat_alice_bob/messages/sch_idem_morning_001_chat_alice_bob_0";
    const written = mockFb.store.get(msgKey);
    assert.ok(written, "Scheduled message must exist in Firestore messages collection");
    assert.equal(written.fields.senderId.stringValue, "alice");
    assert.equal(written.fields.text.stringValue, "শুভ সকাল বব!");
    assert.equal(written.fields.messageType.stringValue, "text");
    assert.equal(written.fields.edited.booleanValue, false);
    assert.equal(written.fields.deleted.booleanValue, false);
    assert.equal(mockFb.fcmSent.length, 1, "FCM HTTP v1 push must be sent to offline recipient");

    // Re-running cron must NEVER send a duplicate
    const cronAgain = await handleScheduled(env, opts());
    assert.equal(cronAgain.scheduled.delivered, 0);
  });

  it("handles transient failure retry backoff AND stale 'sending' crash recovery", async () => {
    const aliceTok = await mintTestFirebaseJwt({ uid: "alice" });
    const dueMs = Date.now() - 10_000;

    const createRes = await handleRequest(
      new Request("https://w.test/api/scheduled", {
        method: "POST",
        headers: {
          Authorization: `Bearer ${aliceTok}`,
          "Content-Type": "application/json",
          "Idempotency-Key": "idem_retry_001",
        },
        body: JSON.stringify({
          targetChatIds: ["chat_alice_bob"],
          text: "Retry test",
          scheduledAtMs: dueMs,
          maxRetries: 3,
        }),
      }),
      env,
      opts()
    );
    const { item } = await createRes.json();

    // Fail first write -> status stays 'pending' with retryCount=1 and logged error
    mockFb.setFailNextWrite(true);
    await handleScheduled(env, opts());
    const afterFail = db.sqlite
      .prepare("SELECT status, retry_count, last_error FROM scheduled_messages WHERE id = ?")
      .get(item.id);
    assert.equal(afterFail.status, "pending");
    assert.equal(afterFail.retry_count, 1);
    assert.ok(afterFail.last_error.includes("503"));

    // Simulate server crash leaving status='sending' for 10 minutes
    const tenMinAgo = Date.now() - 10 * 60_000;
    db.sqlite
      .prepare("UPDATE scheduled_messages SET status = 'sending', sending_started_at_ms = ?, scheduled_at_ms = ? WHERE id = ?")
      .run(tenMinAgo, dueMs, item.id);

    // Next cron recovers and delivers cleanly without duplicate!
    const recovered = await handleScheduled(env, opts());
    assert.equal(recovered.scheduled.delivered, 1);
    const afterRecover = db.sqlite
      .prepare("SELECT status, sent_count FROM scheduled_messages WHERE id = ?")
      .get(item.id);
    assert.equal(afterRecover.status, "sent");
    assert.equal(afterRecover.sent_count, 1);
  });

  it("handles Auto Reply polling, Banglish matching, loop prevention, and UNIQUE duplicate lock", async () => {
    const aliceTok = await mintTestFirebaseJwt({ uid: "alice", name: "Alice" });

    // Enable Alice's Auto Reply & add a Banglish/Bengali rule
    await handleRequest(
      new Request("https://w.test/api/auto-reply/settings", {
        method: "PUT",
        headers: { Authorization: `Bearer ${aliceTok}`, "Content-Type": "application/json" },
        body: JSON.stringify({
          enabled: true,
          timeZoneId: "Asia/Dhaka",
          globalCooldownSeconds: 0,
        }),
      }),
      env,
      opts()
    );
    await handleRequest(
      new Request("https://w.test/api/auto-reply/rules", {
        method: "POST",
        headers: { Authorization: `Bearer ${aliceTok}`, "Content-Type": "application/json" },
        body: JSON.stringify({
          title: "Greeting",
          triggers: ["hi", "hlw", "হাই"],
          replyText: "হ্যালো! কেমন আছো?",
          matchMode: "keyword",
          priority: 90,
        }),
      }),
      env,
      opts()
    );

    // Incoming message from Bob with "this" should NOT falsely match "hi"!
    mockFb.setDoc("chats/chat_alice_bob", {
      chatType: "direct",
      title: "Bob",
      memberUids: ["alice", "bob"],
      lastMessageText: "this is cool",
      lastMessageSenderId: "bob",
      lastMessageType: "text",
      lastMessageAt: new Date("2026-12-26T05:00:00.000Z"),
    });
    mockFb.setDoc("chats/chat_alice_bob/messages/msg_false_1", {
      chatId: "chat_alice_bob",
      senderId: "bob",
      senderName: "Bob",
      memberUids: ["alice", "bob"],
      text: "this is cool",
      messageType: "text",
      deleted: false,
      createdAt: new Date("2026-12-26T05:00:00.000Z"),
    });

    const cronFalse = await handleScheduled(env, opts());
    assert.equal(cronFalse.autoReply.repliesSent, 0);

    // Real Banglish greeting "hlw bro" -> sends exactly 1 reply!
    mockFb.setDoc("chats/chat_alice_bob", {
      chatType: "direct",
      title: "Bob",
      memberUids: ["alice", "bob"],
      lastMessageText: "hlw bro",
      lastMessageSenderId: "bob",
      lastMessageType: "text",
      lastMessageAt: new Date("2026-12-26T05:01:00.000Z"),
    });
    mockFb.setDoc("chats/chat_alice_bob/messages/msg_hi_2", {
      chatId: "chat_alice_bob",
      senderId: "bob",
      senderName: "Bob",
      memberUids: ["alice", "bob"],
      text: "hlw bro",
      messageType: "text",
      deleted: false,
      createdAt: new Date("2026-12-26T05:01:00.000Z"),
    });

    const cronReply = await handleScheduled(env, opts());
    assert.equal(cronReply.autoReply.repliesSent, 1);
    const replyDoc = mockFb.store.get("chats/chat_alice_bob/messages/ar_msg_hi_2_alice");
    assert.ok(replyDoc);
    assert.equal(replyDoc.fields.text.stringValue, "হ্যালো! কেমন আছো?");

    // Running cron again NEVER duplicates the reply
    const cronRepeat = await handleScheduled(env, opts());
    assert.equal(cronRepeat.autoReply.repliesSent, 0);

    // Dashboard reflects live D1 counts + server status + last execution
    const dashRes = await handleRequest(
      new Request("https://w.test/api/dashboard", {
        headers: { Authorization: `Bearer ${aliceTok}` },
      }),
      env,
      opts()
    );
    const dash = await dashRes.json();
    assert.equal(dash.autoRepliesSent, 1);
    assert.equal(dash.serverStatus, "online");
    assert.ok(dash.lastSuccessfulExecutionMs > 0);
  });

  it("handles Bangladesh Time (Asia/Dhaka UTC+6), monthly clamping, and overnight Auto Reply windows", () => {
    // 2027-01-31 09:00 Asia/Dhaka == 2027-01-31 03:00 UTC
    const dhakaUtcMs = zonedDateTimeToUtcMs(
      { year: 2027, month: 1, day: 31, hour: 9, minute: 0, second: 0 },
      "Asia/Dhaka"
    );
    assert.equal(new Date(dhakaUtcMs).toISOString(), "2027-01-31T03:00:00.000Z");

    // Monthly recurrence from Jan 31 in Dhaka clamps cleanly to Feb 28 09:00 Dhaka (03:00 UTC)
    const nextMonthlyMs = computeNextOccurrenceMs(dhakaUtcMs, "monthly", 24, "Asia/Dhaka");
    assert.equal(new Date(nextMonthlyMs).toISOString(), "2027-02-28T03:00:00.000Z");

    // Overnight window 22:00 -> 07:00 Asia/Dhaka
    const dhakaMidnightMs = Date.UTC(2026, 11, 26, 17, 30, 0); // 23:30 Dhaka
    const dhakaNoonMs = Date.UTC(2026, 11, 26, 6, 0, 0); // 12:00 Dhaka
    assert.equal(isWithinDailySchedule(dhakaMidnightMs, "22:00", "07:00", "Asia/Dhaka"), true);
    assert.equal(isWithinDailySchedule(dhakaNoonMs, "22:00", "07:00", "Asia/Dhaka"), false);
  });

  it("enforces per-user rate limiting (429)", async () => {
    env.RATE_LIMIT_PER_MINUTE = "10";
    const aliceTok = await mintTestFirebaseJwt({ uid: "alice" });
    let lastStatus = 200;
    for (let i = 0; i < 12; i++) {
      const r = await handleRequest(
        new Request("https://w.test/api/scheduled", {
          headers: { Authorization: `Bearer ${aliceTok}` },
        }),
        env,
        opts()
      );
      lastStatus = r.status;
    }
    assert.equal(lastStatus, 429);
  });
});
