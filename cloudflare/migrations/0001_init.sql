-- PipChat (PipVoice) Cloudflare D1 Schema
-- Keeps Firebase Auth, Firestore, Rules, and Chat Database completely untouched.

CREATE TABLE IF NOT EXISTS scheduled_messages (
  id TEXT PRIMARY KEY,
  owner_uid TEXT NOT NULL,
  idempotency_key TEXT NOT NULL,
  target_chat_ids_json TEXT NOT NULL,
  target_chat_titles_json TEXT NOT NULL DEFAULT '[]',
  text TEXT NOT NULL DEFAULT '',
  message_type TEXT NOT NULL DEFAULT 'text' CHECK (message_type IN ('text', 'image', 'video', 'file', 'document')),
  media_base64 TEXT NOT NULL DEFAULT '',
  thumb_base64 TEXT NOT NULL DEFAULT '',
  media_mime_type TEXT NOT NULL DEFAULT '',
  file_name TEXT NOT NULL DEFAULT '',
  file_size_bytes INTEGER NOT NULL DEFAULT 0,
  scheduled_at_ms INTEGER NOT NULL,
  timezone_id TEXT NOT NULL DEFAULT 'Asia/Dhaka',
  recurrence TEXT NOT NULL DEFAULT 'once' CHECK (recurrence IN ('once', 'daily', 'weekly', 'monthly', 'custom')),
  custom_interval_hours INTEGER NOT NULL DEFAULT 24,
  status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending', 'sending', 'sent', 'failed', 'paused', 'cancelled')),
  retry_count INTEGER NOT NULL DEFAULT 0,
  max_retries INTEGER NOT NULL DEFAULT 3,
  sent_count INTEGER NOT NULL DEFAULT 0,
  last_sent_at_ms INTEGER NOT NULL DEFAULT 0,
  sending_started_at_ms INTEGER NOT NULL DEFAULT 0,
  last_error TEXT NOT NULL DEFAULT '',
  sender_name TEXT NOT NULL DEFAULT 'User',
  is_secret_chat INTEGER NOT NULL DEFAULT 0,
  encrypted_envelope_json TEXT NOT NULL DEFAULT '',
  created_at_ms INTEGER NOT NULL,
  updated_at_ms INTEGER NOT NULL,
  UNIQUE(owner_uid, idempotency_key)
);

CREATE INDEX IF NOT EXISTS idx_scheduled_due
  ON scheduled_messages(status, scheduled_at_ms);

CREATE INDEX IF NOT EXISTS idx_scheduled_owner
  ON scheduled_messages(owner_uid, scheduled_at_ms);

CREATE INDEX IF NOT EXISTS idx_scheduled_stale
  ON scheduled_messages(status, sending_started_at_ms);

CREATE TABLE IF NOT EXISTS auto_reply_settings (
  owner_uid TEXT PRIMARY KEY,
  enabled INTEGER NOT NULL DEFAULT 0,
  active_from_ms INTEGER NOT NULL DEFAULT 0,
  active_until_ms INTEGER NOT NULL DEFAULT 0,
  schedule_start_hhmm TEXT NOT NULL DEFAULT '',
  schedule_end_hhmm TEXT NOT NULL DEFAULT '',
  timezone_id TEXT NOT NULL DEFAULT 'Asia/Dhaka',
  preset_mode TEXT NOT NULL DEFAULT 'normal' CHECK (preset_mode IN ('normal', 'busy', 'sleeping', 'meeting')),
  busy_reply_text TEXT NOT NULL DEFAULT 'আমি এখন একটু ব্যস্ত আছি, পরে কথা বলবো।',
  sleeping_reply_text TEXT NOT NULL DEFAULT 'আমি এখন ঘুমাচ্ছি। সকালে রিপ্লাই দেবো! 😴',
  meeting_reply_text TEXT NOT NULL DEFAULT 'আমি এখন একটি মিটিংয়ে আছি, শেষ হলে যোগাযোগ করবো।',
  default_reply_enabled INTEGER NOT NULL DEFAULT 0,
  default_reply_text TEXT NOT NULL DEFAULT 'আপনার মেসেজটি পেয়েছি, একটু পর উত্তর দিচ্ছি।',
  scope TEXT NOT NULL DEFAULT 'everyone' CHECK (scope IN ('everyone', 'contacts_only', 'selected_chats')),
  allowed_chat_ids_json TEXT NOT NULL DEFAULT '[]',
  global_cooldown_seconds INTEGER NOT NULL DEFAULT 45,
  allow_in_secret_chats INTEGER NOT NULL DEFAULT 0,
  sender_name TEXT NOT NULL DEFAULT 'Auto Reply',
  updated_at_ms INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS auto_reply_rules (
  id TEXT PRIMARY KEY,
  owner_uid TEXT NOT NULL,
  title TEXT NOT NULL,
  triggers_json TEXT NOT NULL,
  reply_text TEXT NOT NULL,
  match_mode TEXT NOT NULL DEFAULT 'keyword' CHECK (match_mode IN ('exact', 'keyword', 'smart_ai')),
  priority INTEGER NOT NULL DEFAULT 50,
  enabled INTEGER NOT NULL DEFAULT 1,
  cooldown_seconds INTEGER NOT NULL DEFAULT 60,
  target_chat_ids_json TEXT NOT NULL DEFAULT '[]',
  hit_count INTEGER NOT NULL DEFAULT 0,
  last_triggered_at_ms INTEGER NOT NULL DEFAULT 0,
  created_at_ms INTEGER NOT NULL,
  updated_at_ms INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_rules_owner_priority
  ON auto_reply_rules(owner_uid, enabled, priority DESC);

CREATE TABLE IF NOT EXISTS auto_reply_history (
  id TEXT PRIMARY KEY,
  owner_uid TEXT NOT NULL,
  chat_id TEXT NOT NULL,
  chat_title TEXT NOT NULL DEFAULT '',
  sender_id TEXT NOT NULL,
  sender_name TEXT NOT NULL DEFAULT '',
  incoming_text TEXT NOT NULL DEFAULT '',
  incoming_message_id TEXT NOT NULL,
  matched_rule_id TEXT NOT NULL DEFAULT '',
  matched_rule_title TEXT NOT NULL DEFAULT '',
  match_method TEXT NOT NULL DEFAULT '',
  sent_reply_text TEXT NOT NULL DEFAULT '',
  status TEXT NOT NULL DEFAULT 'sent' CHECK (status IN ('sent', 'skipped_cooldown', 'failed')),
  created_at_ms INTEGER NOT NULL,
  UNIQUE(owner_uid, incoming_message_id)
);

CREATE INDEX IF NOT EXISTS idx_history_owner_time
  ON auto_reply_history(owner_uid, created_at_ms DESC);

CREATE INDEX IF NOT EXISTS idx_history_owner_chat_time
  ON auto_reply_history(owner_uid, chat_id, created_at_ms DESC);

CREATE TABLE IF NOT EXISTS auto_reply_cursor (
  chat_id TEXT PRIMARY KEY,
  last_message_at_ms INTEGER NOT NULL DEFAULT 0,
  last_message_id TEXT NOT NULL DEFAULT '',
  updated_at_ms INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS user_fcm_tokens (
  owner_uid TEXT NOT NULL,
  token TEXT NOT NULL,
  platform TEXT NOT NULL DEFAULT 'android',
  updated_at_ms INTEGER NOT NULL,
  PRIMARY KEY (owner_uid, token)
);

CREATE TABLE IF NOT EXISTS error_logs (
  id TEXT PRIMARY KEY,
  level TEXT NOT NULL DEFAULT 'error' CHECK (level IN ('info', 'warn', 'error')),
  scope TEXT NOT NULL,
  owner_uid TEXT NOT NULL DEFAULT '',
  ref_id TEXT NOT NULL DEFAULT '',
  message TEXT NOT NULL,
  details TEXT NOT NULL DEFAULT '',
  created_at_ms INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_error_logs_time
  ON error_logs(created_at_ms DESC);

CREATE TABLE IF NOT EXISTS rate_limits (
  rate_key TEXT PRIMARY KEY,
  window_start_ms INTEGER NOT NULL,
  count INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS worker_state (
  state_key TEXT PRIMARY KEY,
  state_value TEXT NOT NULL,
  updated_at_ms INTEGER NOT NULL
);
