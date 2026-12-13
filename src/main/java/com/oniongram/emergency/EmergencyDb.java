package com.oniongram.emergency;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.ArrayList;
import java.util.List;

/**
 * Isolated local SQLite database for Onionresh Emergency Mode (onionresh_emergency.db).
 * Completely independent from Telegram's cache4.db.
 */
public final class EmergencyDb extends SQLiteOpenHelper {

    private static final String DB_NAME = "onionresh_emergency.db";
    private static final int DB_VERSION = 1;

    private static volatile EmergencyDb instance;

    public static final class Contact {
        public String onionId;
        public String displayName;
        public String pubKeyB64;
        public String lastMsg;
        public long lastTs;
        public int unread;
    }

    public static final class Message {
        public String msgUuid;
        public String peerId;
        public boolean incoming;
        public String kind; // text | sos | geo | voice
        public String body;
        public String status; // queued | sent | delivered
        public long createdAt;
    }

    public static final class QueuedEnvelope {
        public String msgUuid;
        public String toOnionId;
        public String kind;
        public String ciphertextB64;
        public String ivB64;
        public long createdAt;
        public int retries;
        public long nextRetryAt;
    }

    private EmergencyDb(Context ctx) {
        super(ctx.getApplicationContext(), DB_NAME, null, DB_VERSION);
    }

    public static EmergencyDb getInstance(Context ctx) {
        if (instance == null) {
            synchronized (EmergencyDb.class) {
                if (instance == null) {
                    instance = new EmergencyDb(ctx);
                }
            }
        }
        return instance;
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE contacts ("
                + "onion_id TEXT PRIMARY KEY,"
                + "display_name TEXT NOT NULL,"
                + "pubkey_b64 TEXT NOT NULL,"
                + "last_msg TEXT DEFAULT '',"
                + "last_ts INTEGER DEFAULT 0,"
                + "unread INTEGER DEFAULT 0)");

        db.execSQL("CREATE TABLE messages ("
                + "msg_uuid TEXT PRIMARY KEY,"
                + "peer_id TEXT NOT NULL,"
                + "incoming INTEGER NOT NULL,"
                + "kind TEXT NOT NULL DEFAULT 'text',"
                + "body TEXT NOT NULL,"
                + "status TEXT NOT NULL DEFAULT 'queued',"
                + "created_at INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX idx_msg_peer ON messages(peer_id, created_at)");

        db.execSQL("CREATE TABLE outbox_queue ("
                + "msg_uuid TEXT PRIMARY KEY,"
                + "to_onion_id TEXT NOT NULL,"
                + "kind TEXT NOT NULL,"
                + "ciphertext_b64 TEXT NOT NULL,"
                + "iv_b64 TEXT NOT NULL,"
                + "created_at INTEGER NOT NULL,"
                + "retries INTEGER DEFAULT 0,"
                + "next_retry_at INTEGER DEFAULT 0)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {}

    public synchronized void upsertContact(String onionId, String name, String pubKeyB64) {
        SQLiteDatabase db = getWritableDatabase();
        String oid = onionId.trim().toUpperCase();
        String cleanName = (name == null || name.trim().isEmpty()) ? oid : name.trim();
        Cursor c = db.rawQuery("SELECT onion_id FROM contacts WHERE onion_id = ?", new String[]{oid});
        boolean exists = c.moveToFirst();
        c.close();

        ContentValues cv = new ContentValues();
        cv.put("display_name", cleanName);
        if (pubKeyB64 != null && !pubKeyB64.isEmpty()) {
            cv.put("pubkey_b64", pubKeyB64);
        }
        if (exists) {
            db.update("contacts", cv, "onion_id = ?", new String[]{oid});
        } else {
            cv.put("onion_id", oid);
            cv.put("pubkey_b64", pubKeyB64 != null ? pubKeyB64 : "");
            cv.put("last_msg", "");
            cv.put("last_ts", System.currentTimeMillis());
            cv.put("unread", 0);
            db.insert("contacts", null, cv);
        }
    }

    public synchronized Contact getContact(String onionId) {
        if (onionId == null) return null;
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT onion_id, display_name, pubkey_b64, last_msg, last_ts, unread FROM contacts WHERE onion_id = ?",
                new String[]{onionId.trim().toUpperCase()})) {
            if (!c.moveToFirst()) return null;
            return readContact(c);
        }
    }

    public synchronized List<Contact> listContacts() {
        List<Contact> out = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT onion_id, display_name, pubkey_b64, last_msg, last_ts, unread FROM contacts ORDER BY last_ts DESC",
                null)) {
            while (c.moveToNext()) out.add(readContact(c));
        }
        return out;
    }

    private static Contact readContact(Cursor c) {
        Contact ct = new Contact();
        ct.onionId = c.getString(0);
        ct.displayName = c.getString(1);
        ct.pubKeyB64 = c.getString(2);
        ct.lastMsg = c.getString(3);
        ct.lastTs = c.getLong(4);
        ct.unread = c.getInt(5);
        return ct;
    }

    public synchronized void clearUnread(String peerId) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("unread", 0);
        db.update("contacts", cv, "onion_id = ?", new String[]{peerId.trim().toUpperCase()});
    }

    public synchronized boolean insertMessage(Message m, boolean incrementUnread) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("msg_uuid", m.msgUuid);
        cv.put("peer_id", m.peerId.toUpperCase());
        cv.put("incoming", m.incoming ? 1 : 0);
        cv.put("kind", m.kind);
        cv.put("body", m.body);
        cv.put("status", m.status);
        cv.put("created_at", m.createdAt);
        long res = db.insertWithOnConflict("messages", null, cv, SQLiteDatabase.CONFLICT_IGNORE);
        if (res == -1) return false; // deduplicated by msg_uuid

        String preview = "voice".equals(m.kind) ? "[Голосовое сообщение]"
                : ("geo".equals(m.kind) ? "[Координаты]" : m.body);
        if (preview.length() > 64) preview = preview.substring(0, 64) + "...";

        db.execSQL("UPDATE contacts SET last_msg = ?, last_ts = ?, unread = unread + ? WHERE onion_id = ?",
                new Object[]{preview, m.createdAt, incrementUnread ? 1 : 0, m.peerId.toUpperCase()});
        return true;
    }

    public synchronized List<Message> listMessages(String peerId) {
        List<Message> out = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT msg_uuid, peer_id, incoming, kind, body, status, created_at FROM messages WHERE peer_id = ? ORDER BY created_at ASC LIMIT 200",
                new String[]{peerId.trim().toUpperCase()})) {
            while (c.moveToNext()) {
                Message m = new Message();
                m.msgUuid = c.getString(0);
                m.peerId = c.getString(1);
                m.incoming = c.getInt(2) == 1;
                m.kind = c.getString(3);
                m.body = c.getString(4);
                m.status = c.getString(5);
                m.createdAt = c.getLong(6);
                out.add(m);
            }
        }
        return out;
    }

    public synchronized void updateMessageStatus(String msgUuid, String status) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("status", status);
        db.update("messages", cv, "msg_uuid = ?", new String[]{msgUuid});
    }

    public synchronized void enqueueOutbox(QueuedEnvelope q) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("msg_uuid", q.msgUuid);
        cv.put("to_onion_id", q.toOnionId.toUpperCase());
        cv.put("kind", q.kind);
        cv.put("ciphertext_b64", q.ciphertextB64);
        cv.put("iv_b64", q.ivB64);
        cv.put("created_at", q.createdAt);
        cv.put("retries", q.retries);
        cv.put("next_retry_at", q.nextRetryAt);
        db.insertWithOnConflict("outbox_queue", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public synchronized List<QueuedEnvelope> getDueOutbox(long nowMs) {
        List<QueuedEnvelope> out = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT msg_uuid, to_onion_id, kind, ciphertext_b64, iv_b64, created_at, retries, next_retry_at "
                        + "FROM outbox_queue WHERE next_retry_at <= ? ORDER BY created_at ASC LIMIT 25",
                new String[]{String.valueOf(nowMs)})) {
            while (c.moveToNext()) {
                QueuedEnvelope q = new QueuedEnvelope();
                q.msgUuid = c.getString(0);
                q.toOnionId = c.getString(1);
                q.kind = c.getString(2);
                q.ciphertextB64 = c.getString(3);
                q.ivB64 = c.getString(4);
                q.createdAt = c.getLong(5);
                q.retries = c.getInt(6);
                q.nextRetryAt = c.getLong(7);
                out.add(q);
            }
        }
        return out;
    }

    public synchronized int getOutboxCount() {
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT COUNT(*) FROM outbox_queue", null)) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    public synchronized void removeOutbox(String msgUuid) {
        getWritableDatabase().delete("outbox_queue", "msg_uuid = ?", new String[]{msgUuid});
    }

    public synchronized void scheduleOutboxRetry(String msgUuid, int retries, long nextRetryAt) {
        ContentValues cv = new ContentValues();
        cv.put("retries", retries);
        cv.put("next_retry_at", nextRetryAt);
        getWritableDatabase().update("outbox_queue", cv, "msg_uuid = ?", new String[]{msgUuid});
    }
}
