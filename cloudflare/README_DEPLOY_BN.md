# PipChat Cloudflare Workers + D1 ডিপ্লয় গাইড (Firebase Blaze ছাড়াই)

এই গাইড অনুসরণ করলে **Firebase Blaze Plan** ছাড়াই আপনার বিদ্যমান Firebase Auth, Firestore এবং Chat Database আগের মতো রেখে **Cloudflare Free Plan**-এ ২৪/৭ Auto Message ও Auto Reply চালু করতে পারবেন।

---

## ধাপ ১: Cloudflare অ্যাকাউন্টে লগইন করুন
কম্পিউটার বা টার্মিনালে প্রজেক্টের `cloudflare` ফোল্ডারে যান:
```bash
cd cloudflare
npm install
npx wrangler login
```
ব্রাউজারে Cloudflare অ্যাকাউন্ট দিয়ে **Allow** করুন।

## ধাপ ২: D1 Database তৈরি করুন
```bash
npx wrangler d1 create pipchat_automation_db
```
টার্মিনালে একটি `database_id` দেখাবে। সেই ID-টি কপি করে `cloudflare/wrangler.jsonc` ফাইলের নিচের লাইনে বসিয়ে দিন:
```jsonc
"database_id": "আপনার_D1_DATABASE_ID"
```

## ধাপ ৩: D1 Database Migration চালান
```bash
npx wrangler d1 migrations apply pipchat_automation_db --remote
```
এতে `scheduled_messages`, `auto_reply_settings`, `auto_reply_rules`, `auto_reply_history`, `auto_reply_cursor`, `error_logs`, `rate_limits`, `worker_state` ও `user_fcm_tokens` টেবিল তৈরি হবে।

## ধাপ ৪: Firebase Service Account Secret যোগ করুন (নিরাপদ)
1. **Firebase Console** → প্রজেক্ট **`gen-lang-client-0972558167`** → **Project Settings** → **Service Accounts** → **Generate new private key** ক্লিক করে JSON ফাইল ডাউনলোড করুন।
2. Cloudflare Worker-এ Secret সেট করুন (এই তথ্য কখনো Android অ্যাপ বা GitHub-এ দেবেন না):
```bash
npx wrangler secret put FIREBASE_SERVICE_ACCOUNT_EMAIL
# JSON ফাইলের client_email পেস্ট করুন

npx wrangler secret put FIREBASE_PRIVATE_KEY
# JSON ফাইলের private_key পেস্ট করুন (-----BEGIN PRIVATE KEY----- থেকে -----END PRIVATE KEY----- পর্যন্ত)
```

## ধাপ ৫: Worker ডিপ্লয় করুন
```bash
npx wrangler deploy
```
সফল হলে আপনি একটি URL পাবেন, যেমন:
`https://pipchat-automation-worker.<your-name>.workers.dev`

*(প্রতি ১ মিনিটের Cron Trigger `["* * * * *"]` স্বয়ংক্রিয়ভাবে চালু হয়ে যাবে!)*

## ধাপ ৬: PipChat অ্যাপে URL বসান
1. PipChat অ্যাপ খুলুন → **Settings** → **Smart Auto Message & Reply** → **Dashboard**।
2. **Cloudflare Worker Server** কার্ডে আপনার `https://...workers.dev` URL পেস্ট করে **Save & Connect** চাপুন।
3. **Server Status: ONLINE** দেখালেই কাজ শেষ!

---

## গুরুত্বপূর্ণ নিরাপত্তা ও পরীক্ষা
- লোকাল টেস্ট চালাতে: `cd cloudflare && npm test`
- কোনো Private Key বা Secret কখনো অ্যাপে বা Git-এ রাখা হয় না।
- **Secret Chat (`secret_` / `sc_`)** এর End-to-End Encryption সুরক্ষিত রাখতে সার্ভার থেকে কোনো Plaintext মেসেজ পাঠানো হয় না।
- বাংলাদেশ সময় (`Asia/Dhaka`, UTC+6) সহ সব IANA Timezone সঠিকভাবে সমর্থিত।
