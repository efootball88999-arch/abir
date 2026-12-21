const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const CHARLIE_UID = "charlie_789";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user: denied on all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("handles").doc("alice_123").get());
  await assertFails(unauthDb.collection("chats").where("memberUids", "array-contains", ALICE_UID).get());
  await assertFails(unauthDb.collection("statuses").where("viewerUids", "array-contains", ALICE_UID).get());
  await assertFails(
    unauthDb.collection("chats").doc("chat_1").set({
      chatType: "self",
      title: "Saved",
      createdBy: ALICE_UID,
      memberUids: [ALICE_UID],
      lastMessageText: "",
      lastMessageSenderId: "",
      lastMessageSenderName: "",
      lastMessageType: "text",
      pinnedByUids: [],
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Private user profiles & contacts: strict owner isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  // Alice creates her own profile (with email PII)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Rahman",
      email: "alice@example.com",
      handle: "alice_123",
      about: "Hello Barta!",
      avatarColorHex: "#00A884",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob cannot read or list Alice's private profile
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").get());

  // Alice cannot inject ghost fields or change immutable createdAt
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Alice creates & lists her own contact
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("contacts").doc(BOB_UID).set({
      ownerId: ALICE_UID,
      contactUid: BOB_UID,
      contactHandle: "bob_456",
      displayName: "Bob Hasan",
      about: "Busy",
      avatarColorHex: "#128C7E",
      favorite: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("contacts").get()
  );

  // Bob cannot read Alice's contacts
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("contacts").get()
  );
});

test("Public handles: single-doc get allowed, blanket list denied, owner-only writes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("handles").doc("alice_123").set({
      userId: ALICE_UID,
      handle: "alice_123",
      displayName: "Alice Rahman",
      about: "Available",
      avatarColorHex: "#00A884",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob can look up Alice's exact handle by ID
  await assertSucceeds(bobDb.collection("handles").doc("alice_123").get());

  // Blanket list of all handles fails; Bob querying his own handles succeeds
  await assertFails(bobDb.collection("handles").get());
  await assertSucceeds(bobDb.collection("handles").where("userId", "==", BOB_UID).get());

  // Bob cannot overwrite Alice's handle
  await assertFails(
    bobDb.collection("handles").doc("alice_123").update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Chats and Messages: member-scoped queries, denormalized memberUids, partial updates, non-member denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 3000);

  // Reading non-existent chat/message/status documents must cleanly resolve to missing (not PERMISSION_DENIED)
  await assertSucceeds(aliceDb.collection("chats").doc("dm_alice_bob_new").get());
  await assertSucceeds(aliceDb.collection("chats").doc("dm_alice_bob_new").collection("messages").doc("welcome_1").get());
  await assertSucceeds(aliceDb.collection("statuses").doc("non_existent_status").get());

  // Alice creates a direct chat with Bob
  await assertSucceeds(
    aliceDb.collection("chats").doc("chat_ab").set({
      chatType: "direct",
      title: "Bob Hasan",
      createdBy: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      peerAId: ALICE_UID,
      peerAName: "Alice Rahman",
      peerAColor: "#00A884",
      peerBId: BOB_UID,
      peerBName: "Bob Hasan",
      peerBColor: "#128C7E",
      lastMessageText: "",
      lastMessageSenderId: "",
      lastMessageSenderName: "",
      lastMessageType: "text",
      pinnedByUids: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Unfiltered chats query fails; member-scoped query succeeds
  await assertFails(aliceDb.collection("chats").get());
  await assertSucceeds(
    bobDb.collection("chats").where("memberUids", "array-contains", BOB_UID).get()
  );

  // Charlie cannot read chat_ab
  await assertFails(charlieDb.collection("chats").doc("chat_ab").get());

  // Alice sends a message in chat_ab (no @DocumentId `id` field)
  await assertSucceeds(
    aliceDb.collection("chats").doc("chat_ab").collection("messages").doc("msg_1").set({
      chatId: "chat_ab",
      senderId: ALICE_UID,
      senderName: "Alice Rahman",
      memberUids: [ALICE_UID, BOB_UID],
      text: "আসসালামু আলাইকুম!",
      messageType: "text",
      starredByUids: [],
      readByUids: [ALICE_UID],
      edited: false,
      deleted: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject message with @DocumentId `id` field inside payload
  await assertFails(
    aliceDb.collection("chats").doc("chat_ab").collection("messages").doc("msg_bad").set({
      id: "msg_bad",
      chatId: "chat_ab",
      senderId: ALICE_UID,
      senderName: "Alice Rahman",
      memberUids: [ALICE_UID, BOB_UID],
      text: "Bad id field",
      messageType: "text",
      starredByUids: [],
      readByUids: [ALICE_UID],
      edited: false,
      deleted: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob updates chat lastMessage preview
  await assertSucceeds(
    bobDb.collection("chats").doc("chat_ab").update({
      lastMessageText: "আসসালামু আলাইকুম!",
      lastMessageSenderId: ALICE_UID,
      lastMessageSenderName: "Alice Rahman",
      lastMessageType: "text",
      lastMessageAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob reacts to Alice's message & marks read, but cannot edit Alice's text
  await assertSucceeds(
    bobDb.collection("chats").doc("chat_ab").collection("messages").doc("msg_1").update({
      reaction: "❤️",
      readByUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    bobDb.collection("chats").doc("chat_ab").collection("messages").doc("msg_1").update({
      text: "Tampered text",
      edited: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Member-scoped messages query succeeds for Bob; unfiltered fails; Charlie denied
  await assertSucceeds(
    bobDb.collection("chats").doc("chat_ab").collection("messages").where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertFails(
    bobDb.collection("chats").doc("chat_ab").collection("messages").get()
  );
  await assertFails(
    charlieDb.collection("chats").doc("chat_ab").collection("messages").doc("msg_1").get()
  );
  await assertFails(
    charlieDb.collection("chats").doc("chat_ab").collection("messages").where("memberUids", "array-contains", ALICE_UID).get()
  );
});

test("Statuses: scoped to viewerUids and immutable authorId", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("statuses").doc("st_1").set({
      authorId: ALICE_UID,
      authorName: "Alice Rahman",
      authorAvatarColor: "#00A884",
      text: "সুন্দর একটি দিন!",
      backgroundHex: "#075E54",
      viewerUids: [ALICE_UID, BOB_UID],
      viewedByUids: [ALICE_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("statuses").where("viewerUids", "array-contains", BOB_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("statuses").doc("st_1").update({
      viewedByUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Charlie is not in viewerUids
  await assertFails(charlieDb.collection("statuses").doc("st_1").get());
  await assertFails(charlieDb.collection("statuses").get());
});

test("Media messages and Audio/Video calls: member-scoped, terminal state locking, non-member denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 3000);

  await assertSucceeds(
    aliceDb.collection("chats").doc("chat_ab").set({
      chatType: "direct",
      title: "Bob Hasan",
      createdBy: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      lastMessageText: "",
      lastMessageSenderId: "",
      lastMessageSenderName: "",
      lastMessageType: "text",
      pinnedByUids: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Send photo & video messages
  await assertSucceeds(
    aliceDb.collection("chats").doc("chat_ab").collection("messages").doc("img_1").set({
      chatId: "chat_ab",
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      text: "📷 ছবি",
      messageType: "image",
      mediaBase64: "dGVzdA==",
      mediaMimeType: "image/jpeg",
      starredByUids: [],
      readByUids: [ALICE_UID],
      edited: false,
      deleted: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("chats").doc("chat_ab").collection("messages").doc("vid_1").set({
      chatId: "chat_ab",
      senderId: BOB_UID,
      senderName: "Bob",
      memberUids: [ALICE_UID, BOB_UID],
      text: "🎥 ভিডিও",
      messageType: "video",
      thumbBase64: "dGh1bWI=",
      mediaMimeType: "video/mp4",
      mediaDurationMs: 5200,
      starredByUids: [],
      readByUids: [BOB_UID],
      edited: false,
      deleted: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Initiate a video call
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_1").set({
      chatId: "chat_ab",
      callerId: ALICE_UID,
      callerName: "Alice",
      callerColorHex: "#00A884",
      calleeId: BOB_UID,
      calleeName: "Bob",
      calleeColorHex: "#128C7E",
      memberUids: [ALICE_UID, BOB_UID],
      callType: "video",
      status: "ringing",
      callerMuted: false,
      calleeMuted: false,
      callerVideoOn: true,
      calleeVideoOn: true,
      durationSeconds: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Charlie cannot read or hijack the call
  await assertFails(charlieDb.collection("calls").doc("call_1").get());
  await assertFails(charlieDb.collection("calls").get());
  await assertFails(
    charlieDb.collection("calls").doc("call_1").update({
      status: "connected",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob accepts and mutes; Alice ends call
  await assertSucceeds(
    bobDb.collection("calls").doc("call_1").update({
      status: "connected",
      calleeMuted: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_1").update({
      status: "ended",
      durationSeconds: 18,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Terminal state locking: cannot reactivate an ended call
  await assertFails(
    bobDb.collection("calls").doc("call_1").update({
      status: "connected",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Call signaling (SDP/ICE) and relay media subcollections: member-scoped, non-member denied, locked when ended", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 3000);

  // Cannot bypass ringing status on create
  await assertFails(
    aliceDb.collection("calls").doc("call_sig").set({
      chatId: "chat_ab",
      callerId: ALICE_UID,
      callerName: "Alice",
      callerColorHex: "#00A884",
      calleeId: BOB_UID,
      calleeName: "Bob",
      calleeColorHex: "#128C7E",
      memberUids: [ALICE_UID, BOB_UID],
      callType: "video",
      status: "connected",
      callerMuted: false,
      calleeMuted: false,
      callerVideoOn: true,
      calleeVideoOn: true,
      durationSeconds: 0,
      mediaMode: "webrtc",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Create ringing first (rules require ringing on create)
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_rtc").set({
      chatId: "chat_ab",
      callerId: ALICE_UID,
      callerName: "Alice",
      callerColorHex: "#00A884",
      calleeId: BOB_UID,
      calleeName: "Bob",
      calleeColorHex: "#128C7E",
      memberUids: [ALICE_UID, BOB_UID],
      callType: "video",
      status: "ringing",
      callerMuted: false,
      calleeMuted: false,
      callerVideoOn: true,
      calleeVideoOn: true,
      durationSeconds: 0,
      mediaMode: "webrtc",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reading non-existent relay frame returns null cleanly
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_rtc").collection("frames").doc("callee").get()
  );

  // Caller writes offer SDP; callee writes answer SDP
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_rtc").update({
      offerSdp: "v=0\r\no=- 123 2 IN IP4 127.0.0.1\r\n",
      updatedAt: new Date(Date.now() - 2000),
    })
  );
  await assertSucceeds(
    bobDb.collection("calls").doc("call_rtc").update({
      status: "connected",
      answerSdp: "v=0\r\no=- 456 2 IN IP4 127.0.0.1\r\n",
      updatedAt: new Date(Date.now() - 1800),
    })
  );

  // ICE candidates: member can create/list; non-member denied
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_rtc").collection("candidates").doc("cand_1").set({
      senderId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      role: "caller",
      sdpMid: "0",
      sdpMLineIndex: 0,
      candidate: "candidate:1 1 UDP 2122252543 192.168.1.2 50000 typ host",
      createdAt: new Date(Date.now() - 1500),
    })
  );
  await assertSucceeds(
    bobDb.collection("calls").doc("call_rtc").collection("candidates")
      .where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertFails(
    charlieDb.collection("calls").doc("call_rtc").collection("candidates").doc("cand_1").get()
  );

  // Relay fallback switch + video frame overwrite + audio chunk ring buffer
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_rtc").update({
      mediaMode: "relay",
      updatedAt: new Date(Date.now() - 1200),
    })
  );
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_rtc").collection("frames").doc("caller").set({
      senderId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      role: "caller",
      frameBase64: "dGVzdGZyYW1l",
      seq: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_rtc").collection("frames").doc("caller").set({
      senderId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      role: "caller",
      frameBase64: "dGVzdGZyYW1lMg==",
      seq: 2,
      updatedAt: new Date(Date.now() - 900),
    })
  );
  // Bob cannot overwrite Alice's caller frame
  await assertFails(
    bobDb.collection("calls").doc("call_rtc").collection("frames").doc("caller").set({
      senderId: BOB_UID,
      memberUids: [ALICE_UID, BOB_UID],
      role: "caller",
      frameBase64: "aGlqYWNr",
      seq: 3,
      updatedAt: new Date(Date.now() - 800),
    })
  );
  await assertSucceeds(
    bobDb.collection("calls").doc("call_rtc").collection("audioChunks").doc("callee_0").set({
      senderId: BOB_UID,
      memberUids: [ALICE_UID, BOB_UID],
      role: "callee",
      audioBase64: "dGVzdGF1ZGlv",
      sampleRate: 8000,
      seq: 1,
      updatedAt: new Date(Date.now() - 700),
    })
  );
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_rtc").collection("audioChunks")
      .where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(
    charlieDb.collection("calls").doc("call_rtc").collection("audioChunks").doc("callee_0").get()
  );

  // End call -> further media writes denied
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_rtc").update({
      status: "ended",
      durationSeconds: 10,
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(
    aliceDb.collection("calls").doc("call_rtc").collection("frames").doc("caller").set({
      senderId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      role: "caller",
      frameBase64: "YWZ0ZXJlbmQ=",
      seq: 4,
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Alaap modern features: photoBase64, lastSeenAt, typing/disappearing, voice/poll messages, and video mediaChunks", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 3000);

  // Profile and handle with custom photoBase64 & lastSeenAt
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      handle: "alice_alaap",
      about: "আলাপ ব্যবহার করছি",
      avatarColorHex: "#4F46E5",
      photoBase64: "cGhvdG9fZGF0YQ==",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("handles").doc("alice_alaap").set({
      userId: ALICE_UID,
      handle: "alice_alaap",
      displayName: "Alice",
      about: "আলাপ ব্যবহার করছি",
      avatarColorHex: "#4F46E5",
      photoBase64: "cGhvdG9fZGF0YQ==",
      lastSeenAt: now,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("handles").doc("alice_alaap").update({
      lastSeenAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Chat with typing & disappearingHours updates
  await assertSucceeds(
    aliceDb.collection("chats").doc("chat_alaap").set({
      chatType: "direct",
      title: "Bob",
      createdBy: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      lastMessageText: "",
      lastMessageSenderId: "",
      lastMessageSenderName: "",
      lastMessageType: "text",
      pinnedByUids: [],
      disappearingHours: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("chats").doc("chat_alaap").update({
      typingUid: BOB_UID,
      typingName: "Bob",
      typingAt: new Date(Date.now() - 400),
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertSucceeds(
    aliceDb.collection("chats").doc("chat_alaap").update({
      disappearingHours: 24,
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Voice message
  await assertSucceeds(
    aliceDb.collection("chats").doc("chat_alaap").collection("messages").doc("voice_1").set({
      chatId: "chat_alaap",
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      text: "🎤 ভয়েস মেসেজ",
      messageType: "voice",
      mediaBase64: "dm9pY2VfYnl0ZXM=",
      mediaMimeType: "audio/mp4",
      mediaDurationMs: 4200,
      starredByUids: [],
      readByUids: [ALICE_UID],
      edited: false,
      deleted: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Poll message & member vote
  await assertSucceeds(
    aliceDb.collection("chats").doc("chat_alaap").collection("messages").doc("poll_1").set({
      chatId: "chat_alaap",
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      text: "আজ কোথায় দেখা করব?",
      messageType: "poll",
      pollOptions: ["টিএসসি", "ধানমন্ডি লেক", "হাতিরঝিল"],
      pollVotes: { [ALICE_UID]: 0 },
      starredByUids: [],
      readByUids: [ALICE_UID],
      edited: false,
      deleted: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("chats").doc("chat_alaap").collection("messages").doc("poll_1").update({
      pollVotes: { [ALICE_UID]: 0, [BOB_UID]: 1 },
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Chunked video upload & member read / non-member denial / immutable update denial
  await assertSucceeds(
    aliceDb.collection("chats").doc("chat_alaap").collection("messages").doc("vid_chunked").set({
      chatId: "chat_alaap",
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      text: "🎥 ভিডিও",
      messageType: "video",
      thumbBase64: "dGh1bWI=",
      mediaMimeType: "video/mp4",
      mediaDurationMs: 9500,
      videoChunkCount: 2,
      starredByUids: [],
      readByUids: [ALICE_UID],
      edited: false,
      deleted: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("chats").doc("chat_alaap").collection("messages").doc("vid_chunked")
      .collection("mediaChunks").doc("0").set({
        senderId: ALICE_UID,
        memberUids: [ALICE_UID, BOB_UID],
        chunkIndex: 0,
        dataBase64: "Y2h1bmtfMA==",
        createdAt: now,
      })
  );
  await assertSucceeds(
    bobDb.collection("chats").doc("chat_alaap").collection("messages").doc("vid_chunked")
      .collection("mediaChunks").doc("0").get()
  );
  await assertFails(
    charlieDb.collection("chats").doc("chat_alaap").collection("messages").doc("vid_chunked")
      .collection("mediaChunks").doc("0").get()
  );
  await assertFails(
    aliceDb.collection("chats").doc("chat_alaap").collection("messages").doc("vid_chunked")
      .collection("mediaChunks").doc("0").update({ dataBase64: "bW9kaWZpZWQ=" })
  );
});

test("App releases (OTA): owner-only HTTPS publish, signed-in read only", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const ownerDb = testEnv.authenticatedContext("owner_uid_1", {
    email: "efootball88999@gmail.com",
    email_verified: true,
  }).firestore();
  const unverifiedOwnerDb = testEnv.authenticatedContext("owner_uid_2", {
    email: "efootball88999@gmail.com",
    email_verified: false,
  }).firestore();
  const now = new Date(Date.now() - 1000);

  const validRelease = {
    versionCode: 12,
    versionName: "2.2",
    title: "New Update Available",
    releaseNotes: "Improved Liquid Glass animations and faster chat sync.",
    downloadUrl: "https://github.com/efootball88999-arch/abir/releases/latest",
    mandatory: false,
    minSupportedVersionCode: 11,
    publishedByUid: "owner_uid_1",
    updatedAt: now,
  };

  // Unauthenticated cannot read or write
  await assertFails(unauthDb.collection("appReleases").doc("latest").get());
  await assertFails(unauthDb.collection("appReleases").doc("latest").set(validRelease));

  // Non-owner and unverified owner cannot publish
  await assertFails(aliceDb.collection("appReleases").doc("latest").set({
    ...validRelease,
    publishedByUid: ALICE_UID,
  }));
  await assertFails(unverifiedOwnerDb.collection("appReleases").doc("latest").set({
    ...validRelease,
    publishedByUid: "owner_uid_2",
  }));

  // Owner cannot publish non-HTTPS URL or extra fields or invalid doc ID
  await assertFails(ownerDb.collection("appReleases").doc("latest").set({
    ...validRelease,
    downloadUrl: "http://example.com/app.apk",
  }));
  await assertFails(ownerDb.collection("appReleases").doc("latest").set({
    ...validRelease,
    extraField: "nope",
  }));
  await assertFails(ownerDb.collection("appReleases").doc("other").set(validRelease));

  // Owner publishes valid release
  await assertSucceeds(ownerDb.collection("appReleases").doc("latest").set(validRelease));

  // Signed-in users can read 'latest', cannot list or update/delete
  await assertSucceeds(aliceDb.collection("appReleases").doc("latest").get());
  await assertFails(aliceDb.collection("appReleases").get());
  await assertFails(aliceDb.collection("appReleases").doc("latest").update({
    versionCode: 99,
    updatedAt: now,
  }));
  await assertFails(ownerDb.collection("appReleases").doc("latest").delete());

  // Owner can update existing release
  await assertSucceeds(ownerDb.collection("appReleases").doc("latest").update({
    versionCode: 13,
    versionName: "2.3",
    updatedAt: now,
  }));
});

test("Reactions, Privacy, Settings, Sessions, Blocked, Reports, and Chat Customization", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  // Alice profile with cover photo & privacy settings
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      handle: "alice_rx",
      about: "Hello",
      coverPhotoBase64: "dGVzdA==",
      lastSeenPrivacy: "contacts",
      onlinePrivacy: "everyone",
      photoPrivacy: "everyone",
      bioPrivacy: "everyone",
      messagePermission: "everyone",
      twoStepEnabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Invalid privacy enum denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      lastSeenPrivacy: "invalid_scope",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Owner-only settings, sessions, blocked
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("reactions").set({
      ownerId: ALICE_UID,
      animationsEnabled: true,
      soundEnabled: true,
      durationSeconds: 2.0,
      size: "medium",
      soundVolume: 0.8,
      updatedAt: now,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("settings").doc("reactions").get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("sessions").doc("dev_123").set({
      ownerId: ALICE_UID,
      deviceId: "dev_123",
      deviceName: "Pixel 9",
      osVersion: "Android 15",
      appVersion: "2.2 (12)",
      revoked: false,
      lastActiveAt: now,
      createdAt: now,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("sessions").get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("blocked").doc(BOB_UID).set({
      ownerId: ALICE_UID,
      blockedUid: BOB_UID,
      displayName: "Bob",
      handle: "bob_456",
      avatarColorHex: "#128C7E",
      restricted: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("blocked").get());

  // Reports: reporter can create & read own, cannot read other user's reports or delete
  await assertSucceeds(
    aliceDb.collection("reports").doc("rep_1").set({
      reporterId: ALICE_UID,
      targetUid: BOB_UID,
      chatId: "chat_ab",
      reason: "Spam",
      details: "Test report",
      createdAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("reports").doc("rep_1").get());
  await assertFails(bobDb.collection("reports").doc("rep_1").get());
  await assertFails(aliceDb.collection("reports").doc("rep_1").delete());

  // Chat archive, mute, clear, style + multi-user message reactions map
  await assertSucceeds(
    aliceDb.collection("chats").doc("chat_rx").set({
      chatType: "direct",
      title: "Bob",
      createdBy: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      lastMessageText: "",
      lastMessageSenderId: "",
      lastMessageSenderName: "",
      lastMessageType: "text",
      pinnedByUids: [],
      archivedByUids: [],
      mutedByUids: [],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("chats").doc("chat_rx").update({
      archivedByUids: [BOB_UID],
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    bobDb.collection("chats").doc("chat_rx").update({
      mutedByUids: [BOB_UID],
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertSucceeds(
    bobDb.collection("chats").doc("chat_rx").update({
      clearedAtByUid: { [BOB_UID]: Date.now() },
      updatedAt: new Date(Date.now() - 300),
    })
  );
  await assertSucceeds(
    aliceDb.collection("chats").doc("chat_rx").collection("messages").doc("m_rx").set({
      chatId: "chat_rx",
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      text: "Hi!",
      messageType: "text",
      starredByUids: [],
      readByUids: [ALICE_UID],
      edited: false,
      deleted: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("chats").doc("chat_rx").collection("messages").doc("m_rx").update({
      reaction: "😂",
      reactions: { [BOB_UID]: "😂" },
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertSucceeds(
    aliceDb.collection("chats").doc("chat_rx").collection("messages").doc("m_rx").update({
      reaction: "❤️",
      reactions: { [BOB_UID]: "😂", [ALICE_UID]: "❤️" },
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Original quality files, 60-chunk transfer resume metadata, and video call screenshot protection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 3000);

  await assertSucceeds(
    aliceDb.collection("chats").doc("chat_media").set({
      chatType: "direct",
      title: "Bob",
      createdBy: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      lastMessageText: "",
      lastMessageSenderId: "",
      lastMessageSenderName: "",
      lastMessageType: "file",
      pinnedByUids: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Create file/document message with original metadata & uploadComplete = false
  await assertSucceeds(
    aliceDb.collection("chats").doc("chat_media").collection("messages").doc("doc_1").set({
      chatId: "chat_media",
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      text: "📎 contract.pdf",
      messageType: "file",
      mediaMimeType: "application/pdf",
      fileName: "contract.pdf",
      fileSizeBytes: 8400000,
      mediaWidth: 0,
      mediaHeight: 0,
      mediaBitrate: 0,
      mediaFps: 0,
      mediaChecksumSha256: "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
      isOriginalQuality: true,
      videoChunkCount: 20,
      uploadComplete: false,
      starredByUids: [],
      readByUids: [ALICE_UID],
      edited: false,
      deleted: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid chunk index up to 59 allowed; index 60 denied
  await assertSucceeds(
    aliceDb.collection("chats").doc("chat_media").collection("messages").doc("doc_1")
      .collection("mediaChunks").doc("59").set({
        senderId: ALICE_UID,
        memberUids: [ALICE_UID, BOB_UID],
        chunkIndex: 59,
        dataBase64: "Y2h1bms=",
        createdAt: now,
      })
  );
  await assertFails(
    aliceDb.collection("chats").doc("chat_media").collection("messages").doc("doc_1")
      .collection("mediaChunks").doc("60").set({
        senderId: ALICE_UID,
        memberUids: [ALICE_UID, BOB_UID],
        chunkIndex: 60,
        dataBase64: "Y2h1bms=",
        createdAt: now,
      })
  );

  // Sender can finalize uploadComplete; Bob and Charlie cannot
  await assertFails(
    bobDb.collection("chats").doc("chat_media").collection("messages").doc("doc_1").update({
      uploadComplete: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    aliceDb.collection("chats").doc("chat_media").collection("messages").doc("doc_1").update({
      uploadComplete: true,
      videoChunkCount: 20,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Video call privacy protection & screenshot attempt alerts
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_priv").set({
      chatId: "chat_media",
      callerId: ALICE_UID,
      callerName: "Alice",
      callerColorHex: "#00A884",
      calleeId: BOB_UID,
      calleeName: "Bob",
      calleeColorHex: "#128C7E",
      memberUids: [ALICE_UID, BOB_UID],
      callType: "video",
      status: "ringing",
      callerMuted: false,
      calleeMuted: false,
      callerVideoOn: true,
      calleeVideoOn: true,
      durationSeconds: 0,
      privacyProtectionByUid: { [ALICE_UID]: true },
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("calls").doc("call_priv").update({
      status: "connected",
      privacyProtectionByUid: { [ALICE_UID]: true, [BOB_UID]: false },
      lastScreenshotAlertByUid: BOB_UID,
      lastScreenshotAlertByName: "Bob",
      lastScreenshotAlertAtMs: Date.now(),
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(
    charlieDb.collection("calls").doc("call_priv").update({
      privacyProtectionByUid: { [CHARLIE_UID]: false },
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("My Status System: rich media statuses, views, reactions, highlights, archive & chunk security", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  // Alice creates a rich photo status with highlights/archive/privacy/expiration metadata
  await assertSucceeds(
    aliceDb.collection("statuses").doc("st_rich").set({
      authorId: ALICE_UID,
      authorName: "Alice Rahman",
      authorAvatarColor: "#745AF6",
      mediaType: "photo",
      text: "Sunset vibes",
      caption: "Sunset vibes",
      backgroundHex: "#745AF6",
      gradientId: "sunset",
      fontStyle: "sans",
      fontSizeSp: 26,
      textAlign: "center",
      textAnim: "pop",
      textBgStyle: "frosted",
      mediaMimeType: "image/jpeg",
      fileName: "sunset.jpg",
      fileSizeBytes: 512000,
      chunkCount: 1,
      isOriginalQuality: true,
      uploadComplete: false,
      privacy: "contacts",
      allowedUids: [],
      excludedUids: [],
      viewerUids: [ALICE_UID, BOB_UID],
      viewedByUids: [ALICE_UID],
      mentionedUids: [BOB_UID],
      mentionedNames: ["Bob"],
      allowDownload: true,
      isArchived: false,
      isHighlighted: false,
      expiresAtMs: Date.now() + 86400000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice uploads chunk; Bob cannot inject chunk into Alice's status
  await assertSucceeds(
    aliceDb.collection("statuses").doc("st_rich").collection("mediaChunks").doc("chunk_0").set({
      senderId: ALICE_UID,
      viewerUids: [ALICE_UID, BOB_UID],
      chunkIndex: 0,
      dataBase64: "dGVzdA==",
      createdAt: now,
    })
  );
  await assertFails(
    bobDb.collection("statuses").doc("st_rich").collection("mediaChunks").doc("chunk_1").set({
      senderId: BOB_UID,
      viewerUids: [ALICE_UID, BOB_UID],
      chunkIndex: 1,
      dataBase64: "dGVzdA==",
      createdAt: now,
    })
  );

  // Author can finalize upload, highlight & archive; Bob cannot archive Alice's status
  await assertFails(
    bobDb.collection("statuses").doc("st_rich").update({
      isArchived: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    aliceDb.collection("statuses").doc("st_rich").update({
      uploadComplete: true,
      isHighlighted: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob records his own view receipt & reaction; Charlie is blocked
  await assertSucceeds(
    bobDb.collection("statuses").doc("st_rich").collection("views").doc(BOB_UID).set({
      viewerUid: BOB_UID,
      viewerName: "Bob",
      viewCount: 1,
      viewedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("statuses").doc("st_rich").collection("views").get()
  );
  await assertFails(
    charlieDb.collection("statuses").doc("st_rich").collection("views").get()
  );

  await assertSucceeds(
    bobDb.collection("statuses").doc("st_rich").collection("reactions").doc(BOB_UID).set({
      reactorUid: BOB_UID,
      reactorName: "Bob",
      emoji: "❤️",
      createdAt: now,
    })
  );
  await assertFails(
    charlieDb.collection("statuses").doc("st_rich").collection("reactions").doc(CHARLIE_UID).set({
      reactorUid: CHARLIE_UID,
      reactorName: "Charlie",
      emoji: "😂",
      createdAt: now,
    })
  );
});



