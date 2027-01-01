package com.mashrafe.mytheme;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.UriPermission;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;

/**
 * Backup system (v2.3): one SAF folder chosen ONCE (File Manager or
 * Google Drive from the system picker), persistable read+write
 * permission, automatic backup every day at 9:00 pm Asia/Dhaka even
 * when the app is closed (alarm + boot re-arm + catch-up on open),
 * Change Folder / Refresh (backup now) / Restore (Yes/No), last
 * backup time always shown, NO notification, corruption guard
 * (temp file + read-back SHA-256 verify before the real file is
 * replaced; restore validates checksum before touching any data),
 * and a clear warning when folder permission is lost.
 * Data: Liked (favourites), downloads list and settings/profile.
 * The backup folder choice itself is never overwritten by a restore.
 */
public class Backup {
    static final String FILE = "my-theme-backup.json";
    static final String TMP = "my-theme-backup.tmp.json";
    static final String TZ = "Asia/Dhaka";

    static SharedPreferences p(Context c) { return Receivers.prefs(c); }
    static String folderUri(Context c) { return p(c).getString("backupFolder", ""); }
    static String folderKind(Context c) { return p(c).getString("backupKind", ""); }
    static long lastBackup(Context c) { return p(c).getLong("backupLastAt", 0); }
    static String lastError(Context c) { return p(c).getString("backupLastError", ""); }
    static boolean hasFolder(Context c) { return !folderUri(c).isEmpty(); }

    /** True only while the one-time persistable grant is still alive. */
    static boolean permissionOk(Context c) {
        String f = folderUri(c);
        if (f.isEmpty()) return false;
        Uri want = Uri.parse(f);
        for (UriPermission up : c.getContentResolver().getPersistedUriPermissions()) {
            if (up.getUri().equals(want) && up.isReadPermission() && up.isWritePermission())
                return true;
        }
        return false;
    }

    static String folderName(Context c) {
        try {
            Uri tree = Uri.parse(folderUri(c));
            Uri doc = DocumentsContract.buildDocumentUriUsingTree(tree,
                DocumentsContract.getTreeDocumentId(tree));
            try (Cursor cur = c.getContentResolver().query(doc,
                    new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME},
                    null, null, null)) {
                if (cur != null && cur.moveToFirst() && cur.getString(0) != null)
                    return cur.getString(0);
            }
        } catch (Exception ignored) {}
        return "";
    }

    static String fmtTime(long at) {
        if (at <= 0) return "এখনো backup হয়নি";
        SimpleDateFormat f = new SimpleDateFormat("d MMM yyyy, h:mm a", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone(TZ));
        return f.format(new Date(at)) + " (Dhaka)";
    }

    // ---------- payload ----------
    static String sha256(String s) throws Exception {
        byte[] d = MessageDigest.getInstance("SHA-256")
            .digest(s.getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (byte b : d) sb.append(String.format(Locale.ROOT, "%02x", b));
        return sb.toString();
    }

    static JSONArray sortedArray(Set<String> set) {
        List<String> l = new ArrayList<>(set);
        Collections.sort(l);
        return new JSONArray(l);
    }

    static String buildBackup(Context c) throws Exception {
        SharedPreferences sp = p(c);
        JSONObject data = new JSONObject();
        data.put("favs", sortedArray(sp.getStringSet("favs", new HashSet<>())));
        data.put("downloads", sortedArray(sp.getStringSet("downloads", new HashSet<>())));
        data.put("mode", sp.getString("mode", "Dark"));
        data.put("themeId", sp.getString("themeId", ""));
        data.put("fontId", sp.getString("fontId", ""));
        data.put("autoUpdate", sp.getBoolean("autoUpdate", true));
        data.put("chargingFx", sp.getBoolean("chargingFx", false));
        data.put("multiWp", sp.getBoolean("multiWp", false));
        data.put("profileName", sp.getString("profileName", ""));
        data.put("profileAbout", sp.getString("profileAbout", ""));
        data.put("profilePhoto", sp.getString("profilePhoto", ""));
        String payload = data.toString();
        JSONObject root = new JSONObject();
        root.put("app", "MyTheme");
        root.put("format", 1);
        root.put("version", MainActivity.VERSION);
        root.put("exportedAt", System.currentTimeMillis());
        root.put("payload", payload);
        root.put("sha256", sha256(payload));
        return root.toString();
    }

    /** Fully validate a backup text BEFORE anything is applied.
     *  Returns the payload object; throws with a plain reason. */
    static JSONObject validate(String text) throws Exception {
        if (text == null || text.trim().isEmpty()) throw new Exception("backup file খালি");
        JSONObject root = new JSONObject(text);
        if (!"MyTheme".equals(root.optString("app", "")))
            throw new Exception("এটা My Theme-এর backup file না");
        if (root.optInt("format", 0) != 1)
            throw new Exception("backup format মিলছে না");
        String payload = root.optString("payload", "");
        if (payload.isEmpty() || !sha256(payload).equals(root.optString("sha256", "")))
            throw new Exception("backup file নষ্ট (checksum মিলছে না) — কিছু বদলানো হয়নি");
        JSONObject data = new JSONObject(payload);
        readSet(data, "favs"); readSet(data, "downloads"); // type-check both sets
        String mode = data.optString("mode", "Dark");
        if (!mode.equals("Dark") && !mode.equals("Mid")
                && !mode.equals("Light") && !mode.equals("System"))
            throw new Exception("backup-এর settings ঠিক নেই");
        return data;
    }

    static Set<String> readSet(JSONObject data, String key) throws Exception {
        Set<String> out = new HashSet<>();
        JSONArray a = data.optJSONArray(key);
        if (a == null) return out;
        if (a.length() > 10000) throw new Exception("backup file অস্বাভাবিক বড়");
        for (int i = 0; i < a.length(); i++) {
            Object v = a.get(i);
            if (!(v instanceof String) || ((String) v).length() > 200)
                throw new Exception("backup file নষ্ট");
            out.add((String) v);
        }
        return out;
    }

    /** Apply a validated payload in one commit. Backup-folder keys,
     *  catalog cache and update state are deliberately untouched. */
    static void apply(Context c, JSONObject data) throws Exception {
        SharedPreferences.Editor e = p(c).edit();
        e.putStringSet("favs", readSet(data, "favs"));
        e.putStringSet("downloads", readSet(data, "downloads"));
        e.putString("mode", data.optString("mode", "Dark"));
        e.putString("themeId", data.optString("themeId", ""));
        e.putString("fontId", data.optString("fontId", ""));
        e.putBoolean("autoUpdate", data.optBoolean("autoUpdate", true));
        e.putBoolean("chargingFx", data.optBoolean("chargingFx", false));
        e.putBoolean("multiWp", data.optBoolean("multiWp", false));
        e.putString("profileName", data.optString("profileName", ""));
        e.putString("profileAbout", data.optString("profileAbout", ""));
        e.putString("profilePhoto", data.optString("profilePhoto", ""));
        e.putBoolean("idsMigrated", true);
        if (!e.commit()) throw new Exception("restore save হয়নি");
    }

    // ---------- SAF folder file access ----------
    static Uri findChild(Context c, Uri tree, String name) {
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree,
            DocumentsContract.getTreeDocumentId(tree));
        try (Cursor cur = c.getContentResolver().query(children,
                new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                             DocumentsContract.Document.COLUMN_DISPLAY_NAME},
                null, null, null)) {
            if (cur != null) while (cur.moveToNext()) {
                if (name.equals(cur.getString(1)))
                    return DocumentsContract.buildDocumentUriUsingTree(tree, cur.getString(0));
            }
        } catch (Exception ignored) {}
        return null;
    }

    static Uri childOrCreate(Context c, Uri tree, String name) throws Exception {
        Uri found = findChild(c, tree, name);
        if (found != null) return found;
        Uri parent = DocumentsContract.buildDocumentUriUsingTree(tree,
            DocumentsContract.getTreeDocumentId(tree));
        Uri created = DocumentsContract.createDocument(
            c.getContentResolver(), parent, "application/json", name);
        if (created == null) throw new Exception("folder-এ file তৈরি করা যায়নি");
        return created;
    }

    static void writeDoc(Context c, Uri doc, String text) throws Exception {
        try (OutputStream os = c.getContentResolver().openOutputStream(doc, "wt")) {
            if (os == null) throw new Exception("file খোলা যায়নি");
            os.write(text.getBytes(StandardCharsets.UTF_8));
            os.flush();
        }
    }

    static String readDoc(Context c, Uri doc) throws Exception {
        try (InputStream in = c.getContentResolver().openInputStream(doc)) {
            if (in == null) throw new Exception("file পড়া যায়নি");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192]; int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
                if (out.size() > 5_000_000) throw new Exception("backup file অস্বাভাবিক বড়");
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    /**
     * Run one backup now (synchronous; call off the UI thread).
     * Corruption guard: write temp file, read it back and verify its
     * checksum, only then replace the real backup and verify that
     * too; the temp file is removed last, so a crash mid-write can
     * never destroy the previous good backup. No notification ever.
     * Returns "" on success, else a plain error message.
     */
    static synchronized String runBackup(Context c) {
        if (!hasFolder(c)) return "আগে backup folder বেছে নিন";
        p(c).edit().putLong("backupLastAttempt", System.currentTimeMillis()).apply();
        try {
            if (!permissionOk(c))
                throw new Exception("folder permission হারিয়ে গেছে — Change Folder দিয়ে আবার বেছে নিন");
            Uri tree = Uri.parse(folderUri(c));
            String text = buildBackup(c);
            Uri tmp = childOrCreate(c, tree, TMP);
            writeDoc(c, tmp, text);
            validate(readDoc(c, tmp)); // temp must be perfect first
            Uri real = childOrCreate(c, tree, FILE);
            writeDoc(c, real, text);
            validate(readDoc(c, real)); // and the real file too
            try { DocumentsContract.deleteDocument(c.getContentResolver(), tmp); }
            catch (Exception ignored) {}
            p(c).edit().putLong("backupLastAt", System.currentTimeMillis())
                .putString("backupLastError", "").apply();
            return "";
        } catch (Exception e) {
            String msg = e.getMessage() == null ? "backup হয়নি" : e.getMessage();
            p(c).edit().putString("backupLastError", msg).apply();
            return msg;
        }
    }

    /** Read the current backup (real file, temp as fallback) for restore. */
    static String readBackupText(Context c) throws Exception {
        if (!hasFolder(c)) throw new Exception("আগে backup folder বেছে নিন");
        if (!permissionOk(c))
            throw new Exception("folder permission হারিয়ে গেছে — Change Folder দিয়ে আবার বেছে নিন");
        Uri tree = Uri.parse(folderUri(c));
        Uri real = findChild(c, tree, FILE);
        if (real != null) {
            try { String t = readDoc(c, real); validate(t); return t; }
            catch (Exception e) {
                Uri tmp = findChild(c, tree, TMP);
                if (tmp == null) throw e;
                String t = readDoc(c, tmp); validate(t); return t;
            }
        }
        Uri tmp = findChild(c, tree, TMP);
        if (tmp != null) { String t = readDoc(c, tmp); validate(t); return t; }
        throw new Exception("এই folder-এ কোনো backup file নেই — আগে Refresh চাপুন");
    }

    // ---------- daily 9:00 pm Asia/Dhaka schedule ----------
    static long nextSlot(long now) {
        Calendar cal = Calendar.getInstance(TimeZone.getTimeZone(TZ));
        cal.setTimeInMillis(now);
        cal.set(Calendar.HOUR_OF_DAY, 21);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        if (cal.getTimeInMillis() <= now) cal.add(Calendar.DAY_OF_YEAR, 1);
        return cal.getTimeInMillis();
    }

    static long lastSlot(long now) { return nextSlot(now) - 24L * 60 * 60 * 1000; }

    /** Arm the next 9:00 pm (Dhaka) alarm. Inexact repeating wakeup:
     *  no exact-alarm permission to ask for; battery saver may shift
     *  it a little, and catch-up below covers a missed slot. */
    static void schedule(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        Intent i = new Intent(c, Receivers.BackupAlarm.class);
        PendingIntent pi = PendingIntent.getBroadcast(c, 9003, i,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (!hasFolder(c)) { am.cancel(pi); return; }
        long at = nextSlot(System.currentTimeMillis());
        p(c).edit().putLong("backupNextAt", at).apply();
        // One-shot (re-armed by the receiver, boot and every app
        // open) stays closer to 9:00 pm than a repeating alarm.
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
    }

    /** Missed-slot catch-up (phone off / battery saver / app update):
     *  if the last 9:00 pm slot passed without a backup, run one now.
     *  A failed attempt is retried at most once an hour. */
    static void catchUpIfMissed(final Context c) {
        if (!hasFolder(c)) return;
        long now = System.currentTimeMillis();
        if (lastBackup(c) >= lastSlot(now)) return;
        long attempt = p(c).getLong("backupLastAttempt", 0);
        if (attempt >= lastSlot(now) && now - attempt < 60L * 60 * 1000) return;
        new Thread(() -> runBackup(c)).start();
    }
}
