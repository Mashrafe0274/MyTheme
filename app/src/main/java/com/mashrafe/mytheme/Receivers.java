package com.mashrafe.mytheme;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.WallpaperManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.os.Build;

/** Real background behaviour for the Charging and Multiple-wallpapers toggles. */
public class Receivers {
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("mytheme", Context.MODE_PRIVATE); }

    public static class Charging extends BroadcastReceiver {
        @Override public void onReceive(Context ctx, Intent intent) {
            String action = intent == null ? "" : intent.getAction();
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (Intent.ACTION_POWER_DISCONNECTED.equals(action)) { nm.cancel(7001); return; }
            if (!prefs(ctx).getBoolean("chargingFx", false)) return;
            int pct = -1; boolean charging = true, full = false;
            Intent b = Intent.ACTION_BATTERY_CHANGED.equals(action) ? intent
                : ctx.registerReceiver(null, new android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (b != null) {
                int level = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = b.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                if (level >= 0 && scale > 0) pct = level * 100 / scale;
                int status = b.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                    || status == BatteryManager.BATTERY_STATUS_FULL;
                full = status == BatteryManager.BATTERY_STATUS_FULL || pct >= 100;
                // Toggle turned ON while unplugged must not fake "Charging".
                if (Intent.ACTION_POWER_CONNECTED.equals(action)
                        && b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) == 0 && !charging) {
                    nm.cancel(7001); return;
                }
            }
            if (Intent.ACTION_BATTERY_CHANGED.equals(action) && !charging) { nm.cancel(7001); return; }
            // Only re-notify when the percentage actually changes.
            if (pct == prefs(ctx).getInt("chargingPct", -2)
                    && Intent.ACTION_BATTERY_CHANGED.equals(action)) return;
            prefs(ctx).edit().putInt("chargingPct", pct).apply();
            if (Build.VERSION.SDK_INT >= 26)
                nm.createNotificationChannel(new NotificationChannel("charging", "Charging", NotificationManager.IMPORTANCE_LOW));
            Intent open = new Intent(ctx, MainActivity.class);
            PendingIntent pi = PendingIntent.getActivity(ctx, 7, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder nb = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(ctx, "charging") : new Notification.Builder(ctx);
            nb.setSmallIcon(android.R.drawable.ic_lock_idle_charging)
              .setContentTitle(full ? "✓ Battery full" : "⚡ Charging" + (pct >= 0 ? " • " + pct + "%" : ""))
              .setContentText(full ? "Charging complete" : "My Theme charging effect is on")
              .setContentIntent(pi).setOngoing(!full).setOnlyAlertOnce(true);
            try { nm.notify(7001, nb.build()); } catch (Exception ignored) {}
        }
    }

    public static class Rotate extends BroadcastReceiver {
        @Override public void onReceive(Context ctx, Intent intent) {
            SharedPreferences p = prefs(ctx);
            if (!p.getBoolean("multiWp", false)) return;
            String list = p.getString("rotateList", "");
            String[] specs = list.isEmpty() ? new String[0] : list.split(";");
            if (specs.length == 0) {
                String one = p.getString("rotateNext", "");
                if (!one.isEmpty()) specs = new String[]{one};
            }
            if (specs.length == 0) return;
            int idx = Math.abs(p.getInt("rotateIdx", 0)) % specs.length;
            String[] f = specs[idx].split("\\|");
            if (f.length < 5) return;
            final String seed = f[0];
            final int c1, c2, c3, pat;
            try { c1 = Integer.parseInt(f[1]); c2 = Integer.parseInt(f[2]);
                  c3 = Integer.parseInt(f[3]); pat = Integer.parseInt(f[4]); }
            catch (Exception e) { return; }
            // Advance BEFORE applying, so the next alarm uses the NEXT wallpaper.
            int next = (idx + 1) % specs.length;
            p.edit().putInt("rotateIdx", next).putString("rotateNext", specs[next])
             .putLong("rotateNextAt", System.currentTimeMillis() + 6L*60*60*1000).apply();
            final PendingResult pr = goAsync();
            new Thread(() -> {
                try {
                    WallpaperManager wm = WallpaperManager.getInstance(ctx);
                    int w = Math.max(720, Math.min(1440, wm.getDesiredMinimumWidth()));
                    int h = Math.max(1280, Math.min(3200, wm.getDesiredMinimumHeight()));
                    if (Build.VERSION.SDK_INT >= 24)
                        wm.setBitmap(Art.render(seed, c1, c2, c3, pat, w, h), null, true,
                            WallpaperManager.FLAG_SYSTEM | WallpaperManager.FLAG_LOCK);
                    else wm.setBitmap(Art.render(seed, c1, c2, c3, pat, w, h));
                } catch (Exception ignored) {
                } finally { pr.finish(); }
            }).start();
        }
    }

    /** Boot AND app-update (MY_PACKAGE_REPLACED): alarms do not
     *  survive either, so re-arm both and check for an update now. */
    /** Daily 9:00 pm (Asia/Dhaka) auto backup. Silent: no
     *  notification, success/failure is shown inside the app. */
    public static class BackupAlarm extends BroadcastReceiver {
        @Override public void onReceive(Context ctx, Intent intent) {
            Backup.schedule(ctx); // arm tomorrow first
            final PendingResult pr = goAsync();
            new Thread(() -> {
                try { Backup.runBackup(ctx); }
                finally { pr.finish(); }
            }).start();
        }
    }

    public static class Boot extends BroadcastReceiver {
        @Override public void onReceive(Context ctx, Intent intent) {
            scheduleRotate(ctx, true); scheduleUpdateCheck(ctx, true);
            Backup.schedule(ctx); Backup.catchUpIfMissed(ctx);
            if (!prefs(ctx).getBoolean("autoUpdate", true)) return;
            final PendingResult pr = goAsync();
            new Thread(() -> {
                try { UpdateChecker.checkBackgroundSync(ctx); }
                finally { pr.finish(); }
            }).start();
        }
    }

    public static class UpdateCheck extends BroadcastReceiver {
        @Override public void onReceive(Context ctx, Intent intent) {
            if (!prefs(ctx).getBoolean("autoUpdate", true)) {
                scheduleUpdateCheck(ctx, true); // cancels the alarm
                return;
            }
            // Arm the NEXT 15-minute check first, then check now.
            // goAsync keeps the process alive until the check ends;
            // a bare thread could be killed before notifying.
            scheduleUpdateCheck(ctx, true);
            final PendingResult pr = goAsync();
            new Thread(() -> {
                try { UpdateChecker.checkBackgroundSync(ctx); }
                finally { pr.finish(); }
            }).start();
        }
    }

    /** Arm the 6-hour rotation alarm WITHOUT resetting an already-armed one
     *  (opening the app must not push rotation 6 hours into the future). */
    public static void scheduleRotate(Context ctx) { scheduleRotate(ctx, false); }
    public static void scheduleRotate(Context ctx, boolean force) {
        android.app.AlarmManager am = (android.app.AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        Intent i = new Intent(ctx, Rotate.class);
        PendingIntent pi = PendingIntent.getBroadcast(ctx, 9001, i,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        SharedPreferences p = prefs(ctx);
        if (!p.getBoolean("multiWp", false)) { am.cancel(pi); p.edit().remove("rotateNextAt").apply(); return; }
        long interval = 6L * 60 * 60 * 1000;
        long nextAt = p.getLong("rotateNextAt", 0);
        long now = System.currentTimeMillis();
        // force = re-arm (boot / app open / app update cleared the alarm)
        // at the SAVED time; an overdue rotation runs soon, not +6 hours.
        boolean needArm = force || nextAt <= now;
        if (nextAt <= 0) nextAt = now + interval;
        else if (nextAt <= now) nextAt = now + 60_000;
        if (needArm) {
            p.edit().putLong("rotateNextAt", nextAt).apply();
            am.setInexactRepeating(android.app.AlarmManager.RTC_WAKEUP, nextAt, interval, pi);
        }
    }

    /** Background update check every ~15 minutes; notification once
     *  per version. Safe to call on every app open: the saved next
     *  time is kept (opening the app never pushes the check away),
     *  but a stale saved time from an older version (e.g. the old
     *  6-hour schedule) is clamped into the next 15 minutes. */
    public static void scheduleUpdateCheck(Context ctx, boolean force) {
        android.app.AlarmManager am = (android.app.AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        Intent i = new Intent(ctx, UpdateCheck.class);
        PendingIntent pi = PendingIntent.getBroadcast(ctx, 9002, i,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        SharedPreferences p = prefs(ctx);
        if (!p.getBoolean("autoUpdate", true)) {
            am.cancel(pi); p.edit().remove("updateCheckAt").apply(); return;
        }
        long interval = 15L * 60 * 1000;
        long nextAt = p.getLong("updateCheckAt", 0);
        long now = System.currentTimeMillis();
        // Overdue (alarm just fired / boot) or impossibly far away:
        // next check one interval from now — never +60s, which would
        // re-fire every minute, and never hours away.
        if (nextAt <= now || nextAt > now + interval) nextAt = now + interval;
        p.edit().putLong("updateCheckAt", nextAt).apply();
        am.setInexactRepeating(android.app.AlarmManager.RTC_WAKEUP, nextAt, interval, pi);
    }
}
