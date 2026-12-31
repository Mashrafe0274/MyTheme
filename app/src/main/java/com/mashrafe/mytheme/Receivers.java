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
            if (!prefs(ctx).getBoolean("chargingFx", false)) return;
            int pct = -1;
            Intent b = ctx.registerReceiver(null, new android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (b != null) { int level = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = b.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                if (level >= 0 && scale > 0) pct = level * 100 / scale; }
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26)
                nm.createNotificationChannel(new NotificationChannel("charging", "Charging", NotificationManager.IMPORTANCE_DEFAULT));
            Intent open = new Intent(ctx, MainActivity.class);
            PendingIntent pi = PendingIntent.getActivity(ctx, 7, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder nb = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(ctx, "charging") : new Notification.Builder(ctx);
            nb.setSmallIcon(android.R.drawable.ic_lock_idle_charging)
              .setContentTitle("⚡ Charging" + (pct >= 0 ? " • " + pct + "%" : ""))
              .setContentText("My Theme charging effect is on")
              .setContentIntent(pi).setAutoCancel(true);
            try { nm.notify(7001, nb.build()); } catch (Exception ignored) {}
        }
    }

    public static class Rotate extends BroadcastReceiver {
        @Override public void onReceive(Context ctx, Intent intent) {
            SharedPreferences p = prefs(ctx);
            if (!p.getBoolean("multiWp", false)) return;
            String spec = p.getString("rotateNext", "");
            if (spec.isEmpty()) return;
            String[] f = spec.split("\\|");
            if (f.length < 5) return;
            final String seed = f[0];
            final int c1, c2, c3, pat;
            try { c1 = Integer.parseInt(f[1]); c2 = Integer.parseInt(f[2]);
                  c3 = Integer.parseInt(f[3]); pat = Integer.parseInt(f[4]); }
            catch (Exception e) { return; }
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

    public static class Boot extends BroadcastReceiver {
        @Override public void onReceive(Context ctx, Intent intent) { scheduleRotate(ctx); }
    }

    /** Arm/disarm the 6-hour rotation alarm to match the toggle. */
    public static void scheduleRotate(Context ctx) {
        android.app.AlarmManager am = (android.app.AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        Intent i = new Intent(ctx, Rotate.class);
        PendingIntent pi = PendingIntent.getBroadcast(ctx, 9001, i,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (prefs(ctx).getBoolean("multiWp", false)) {
            long interval = 6L * 60 * 60 * 1000;
            am.setInexactRepeating(android.app.AlarmManager.RTC_WAKEUP,
                System.currentTimeMillis() + interval, interval, pi);
        } else {
            am.cancel(pi);
        }
    }
}
