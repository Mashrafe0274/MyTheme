package com.mashrafe.mytheme;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.WallpaperManager;
import android.content.ContentValues;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.Outline;
import android.view.ViewOutlineProvider;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

/** My Theme — wallpapers, themes, fonts. Original design; screenshots were idea only. */
public class MainActivity extends Activity {
    static final String VERSION = "2.4";
    SharedPreferences p;
    FrameLayout root;
    LinearLayout page;
    boolean inSub=false; String tab = "home", homeTab = "Recommended", query = "";
    // Navigation history: every real page change pushes the previous page
    // (key + how to reopen it exactly). Same-key redraws are refreshes and
    // never push. Back pops one entry; exit only when empty on Home.
    static class NavEntry { String key; Runnable open; NavEntry(String k, Runnable o){key=k;open=o;} }
    final java.util.ArrayDeque<NavEntry> backStack = new java.util.ArrayDeque<>();
    String curKey = null; Runnable curOpen = null; boolean restoring = false;
    void enter(String key, Runnable reopen) {
        if (restoring || key.equals(curKey)) { curKey = key; curOpen = reopen; return; }
        // Revisiting a page already in history returns to it instead of
        // stacking the same tabs endlessly.
        boolean found = false;
        java.util.Iterator<NavEntry> it = backStack.iterator();
        while (it.hasNext()) { if (it.next().key.equals(key)) { found = true; break; } }
        if (found) {
            while (!backStack.isEmpty() && !backStack.peek().key.equals(key)) backStack.pop();
            if (!backStack.isEmpty()) backStack.pop();
        } else if (curKey != null) {
            backStack.push(new NavEntry(curKey, curOpen));
            while (backStack.size() > 30) backStack.removeLast();
        }
        curKey = key; curOpen = reopen;
    }
    void saveScroll() {
        if (curScroll != null && curKey != null) scrollPos.put(curKey, curScroll.getScrollY());
    }
    void restoreScroll(final ScrollView sv, final String key) {
        curScroll = sv;
        Integer y = scrollPos.get(key);
        if (y != null && y > 0) sv.post(() -> sv.scrollTo(0, y));
    }
    boolean splashDone = false;
    boolean catalogLoading = false; int catalogGen = 0; boolean busyAction = false;
    boolean updateDialogShowing = false; String updateShownVersion = "";
    // Last update found this session, so Cancel -> next open/resume
    // re-shows the popup immediately without waiting for network.
    String cachedUpdateVersion = "", cachedUpdateLog = "", cachedUpdateUrl = "";
    boolean forceUpdateCheck = false; // notification tap
    boolean waitingNotifPermission = false;
    boolean menuOpen = false; View menuOverlay = null;
    final java.util.Map<String,Integer> scrollPos = new java.util.HashMap<>();
    ScrollView curScroll = null; Wp pendingDownload = null; String[] pendingFont = null;
    final android.os.Handler searchHandler = new android.os.Handler();
    android.content.BroadcastReceiver chargingReceiver = null;

    // ---------- data ----------
    static class Wp { String id, name, cat; int c1, c2, c3, pat;
        Wp(String id,String n,String c,int a,int b,int d,int pt){this.id=id;name=n;cat=c;c1=a;c2=b;c3=d;pat=pt;} }
    static final List<Wp> WPS = new ArrayList<>();
    static {
        for (Object[] r : Content.WALLPAPERS)
            WPS.add(new Wp((String)r[0],(String)r[1],(String)r[2],(Integer)r[3],(Integer)r[4],(Integer)r[5],(Integer)r[6]));
    }
    static String slug(String n){ return n.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+","-").replaceAll("^-|-$",""); }

    // ---------- theme ----------
    static class Th { int bg, card, text, sub, accent, accentText, line; }
    Th th() {
        Th t = new Th();
        String mode = p.getString("mode", "Dark");
        boolean light = mode.equals("Light") || (mode.equals("System") &&
            (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) != Configuration.UI_MODE_NIGHT_YES);
        String[] theme = selectedTheme();
        int themeBg = Color.parseColor(theme[2]), themeCard = Color.parseColor(theme[3]);
        boolean themeLight = Color.red(themeBg)+Color.green(themeBg)+Color.blue(themeBg) > 520;
        t.accent = Color.parseColor(theme[4]);
        if (light || (themeLight && !mode.equals("Mid"))) {
            // Light theme: light background AND dark text (readable).
            t.bg = themeLight ? themeBg : mix(Color.parseColor("#F4F6F5"), t.accent, .06f);
            t.card = themeLight ? themeCard : Color.WHITE;
            t.text = Color.parseColor("#12211A");
            t.sub = Color.parseColor("#46564C"); t.line = Color.parseColor("#DDE5E0");
        } else if (mode.equals("Mid")) {
            t.bg = mix(Color.parseColor("#17352A"), themeBg, .35f);
            t.card = mix(Color.parseColor("#1F4636"), themeCard, .35f); t.text = Color.WHITE;
            t.sub = Color.parseColor("#C4DED2"); t.line = Color.parseColor("#2C5A46");
        } else {
            t.bg = themeBg; t.card = themeCard; t.text = Color.WHITE;
            t.sub = Color.parseColor("#B9C8C0"); t.line = Color.parseColor("#2A4A3C");
        }
        // Accent text black or white, whichever contrasts better.
        double lum = (0.299*Color.red(t.accent) + 0.587*Color.green(t.accent)
            + 0.114*Color.blue(t.accent)) / 255.0;
        t.accentText = lum > 0.55 ? Color.parseColor("#111111") : Color.WHITE;
        return t;
    }
    String[] selectedTheme() {
        String id = p.getString("themeId", "");
        for (String[] t : allThemes()) if (t[0].equals(id)) return t;
        return allThemes().get(0);
    }
    String[] selectedFont() {
        String id = p.getString("fontId", "");
        for (String[] f : allFonts()) if (f[0].equals(id)) return f;
        return allFonts().get(0);
    }
    static Typeface typefaceOf(String[] f) {
        int weight = 400, style = 0;
        try { weight = Integer.parseInt(f[3]); style = Integer.parseInt(f[4]); } catch (Exception ignored) {}
        try {
            Typeface base = Typeface.create(f[2], style);
            if (Build.VERSION.SDK_INT >= 28)
                return Typeface.create(base, weight, style == 2 || style == 3);
            return base;
        } catch (Exception e) { return Typeface.DEFAULT; }
    }
    Typeface font() { return typefaceOf(selectedFont()); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        p = getSharedPreferences("mytheme", MODE_PRIVATE); loadCatalogCache(); migrateIds(); armToggles();
        if (b != null) {
            tab = b.getString("tab", "home"); homeTab = b.getString("homeTab", "Recommended");
            query = b.getString("query", "");
        }
        if (getIntent() != null && getIntent().getBooleanExtra("open_update", false))
            forceUpdateCheck = true;
        chargingReceiver = new Receivers.Charging();
        android.content.IntentFilter cf = new android.content.IntentFilter();
        cf.addAction(Intent.ACTION_BATTERY_CHANGED);
        cf.addAction(Intent.ACTION_POWER_CONNECTED);
        cf.addAction(Intent.ACTION_POWER_DISCONNECTED);
        registerReceiver(chargingReceiver, cf);
        root = new FrameLayout(this);
        setContentView(root);
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::onBackPressed);
        }
        showSplash();
    }
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        // Notification tap: pop up immediately, even if auto-update
        // is OFF or this version was already shown/cancelled.
        if (intent != null && intent.getBooleanExtra("open_update", false)) {
            updateShownVersion = "";
            if (splashDone) checkUpdate(true); else forceUpdateCheck = true;
        }
    }
    @Override protected void onResume() {
        super.onResume();
        if (!splashDone || waitingNotifPermission) return;
        // Returning from the install-permission Settings page (or a
        // fresh open after tapping Update) resumes by itself.
        if (handlePendingInstall()) return;
        // Immediate popup on resume if a newer version exists.
        // Cancel only dismisses it for this foreground visit:
        // onStop clears the shown marker, so the next open/resume
        // shows it again. Auto-update OFF = no auto popup (manual
        // check and notification tap still work).
        if (p.getBoolean("autoUpdate", true)) checkUpdate(false);
    }
    @Override protected void onStop() {
        // Next open/resume may show the update popup again.
        updateShownVersion = "";
        super.onStop();
    }
    /** True when a pending install was handled (download resumed,
     *  or popup re-offered because permission is still off). */
    boolean handlePendingInstall() {
        String url = UpdateChecker.peekPendingInstall(this);
        if (url.isEmpty()) return false;
        String ver = UpdateChecker.pendingInstallVersion(this);
        if (Build.VERSION.SDK_INT < 26 || getPackageManager().canRequestPackageInstalls()) {
            UpdateChecker.downloadAndInstall(this, url, ver, m -> toast(m));
        } else {
            UpdateChecker.clearPendingInstall(this);
            updateShownVersion = "";
            checkUpdate(true);
        }
        return true;
    }
    /** Ask notification permission once (auto-update notification
     *  needs it on Android 13+); returns true if a request is now
     *  showing, so the caller can wait for its result. */
    boolean askNotificationPermissionOnce() {
        if (Build.VERSION.SDK_INT < 33
                || checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                    == android.content.pm.PackageManager.PERMISSION_GRANTED
                || p.getBoolean("notifAsked", false)) return false;
        p.edit().putBoolean("notifAsked", true).apply();
        waitingNotifPermission = true;
        requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 44);
        return true;
    }
    @Override protected void onDestroy() {
        try { if (chargingReceiver != null) unregisterReceiver(chargingReceiver); }
        catch (Exception ignored) {}
        super.onDestroy();
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("tab", tab); out.putString("homeTab", homeTab); out.putString("query", query);
    }
    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        if (splashDone && curOpen != null) {
            saveScroll(); restoring = true;
            try { curOpen.run(); } finally { restoring = false; }
        }
    }
    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        boolean granted = res.length > 0
            && res[0] == android.content.pm.PackageManager.PERMISSION_GRANTED;
        if (code == 42 && granted && p.getBoolean("chargingFx", false)) {
            new Receivers.Charging().onReceive(this,
                new Intent(Intent.ACTION_POWER_CONNECTED));
        }
        if (code == 42 && !granted) {
            p.edit().putBoolean("chargingFx", false).apply();
            toast("Notification permission off — charging effect turned OFF");
            if (curOpen != null) { restoring = true; try { curOpen.run(); } finally { restoring = false; } }
        }
        if (code == 44) {
            waitingNotifPermission = false;
            // Update-notification permission answered: now run the
            // open check that was waiting behind the system dialog.
            // Denied is fine — popup still works, notification waits.
            if (splashDone && !handlePendingInstall()
                    && (forceUpdateCheck || p.getBoolean("autoUpdate", true))) {
                boolean manual = forceUpdateCheck; forceUpdateCheck = false;
                checkUpdate(manual);
            }
        }
        if (code == 43) {
            if (granted && pendingDownload != null) download(pendingDownload);
            else if (granted && pendingFont != null) downloadFontPreview(pendingFont);
            else if (!granted) toast("Storage permission needed to download on this Android version");
            pendingDownload = null; pendingFont = null;
        }
    }

    /** Old versions stored favourites/downloads by name and theme/font by index.
     *  Convert once to stable IDs so catalog changes never break selections. */
    void migrateIds() {
        if (p.getBoolean("idsMigrated", false)) return;
        java.util.Map<String,String> byName = new java.util.HashMap<>();
        for (Wp w : allWps()) byName.put(w.name, w.id);
        for (String key : new String[]{"favs","downloads"}) {
            Set<String> old = p.getStringSet(key, new HashSet<>()), neo = new HashSet<>();
            for (String v : old) neo.add(byName.containsKey(v) ? byName.get(v) : v);
            p.edit().putStringSet(key, neo).apply();
        }
        if (!p.contains("themeId")) {
            java.util.List<String[]> th = allThemes();
            int i = Math.min(Math.max(p.getInt("themeIdx",0),0), th.size()-1);
            p.edit().putString("themeId", th.get(i)[0]).apply();
        }
        if (!p.contains("fontId")) {
            java.util.List<String[]> fo = allFonts();
            int i = Math.min(Math.max(p.getInt("fontIdx",0),0), fo.size()-1);
            p.edit().putString("fontId", fo.get(i)[0]).apply();
        }
        p.edit().putBoolean("idsMigrated", true).apply();
    }
    void armToggles() { Receivers.scheduleRotate(this, true); Receivers.scheduleUpdateCheck(this, true);
        Backup.schedule(this); Backup.catchUpIfMissed(this); }
    void showSplash() {
        Th t = th();
        LinearLayout l = col(t.bg); premiumBg(l,t); l.setGravity(Gravity.CENTER);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        logo.setContentDescription("My Theme logo");
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(112), dp(112));
        logoLp.gravity = Gravity.CENTER_HORIZONTAL; logo.setLayoutParams(logoLp);
        logo.setElevation(dp(10)); roundClip(logo, 28); l.addView(logo);
        l.addView(tv("My Theme", 32, t.text, true, Gravity.CENTER));
        l.addView(tv("Welcome", 17, t.sub, false, Gravity.CENTER));
        l.addView(tv("Wallpapers • Themes • Fonts", 13, t.sub, false, Gravity.CENTER));
        l.addView(tv("Version " + VERSION + "  •  Tap to skip", 12, t.sub, false, Gravity.CENTER));
        ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        pb.setMax(100);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(220), dp(10));
        lp.topMargin = dp(22); pb.setLayoutParams(lp); l.addView(pb);
        root.removeAllViews(); root.addView(l);
        final int[] v = {0};
        android.os.Handler h = new android.os.Handler();
        Runnable r = new Runnable() { public void run() {
            v[0] += 7; pb.setProgress(Math.min(100, v[0]));
            if (v[0] >= 100) finishSplash();
            else h.postDelayed(this, 160);
        }};
        h.postDelayed(r, 160);
        l.setOnClickListener(x -> { h.removeCallbacks(r); finishSplash(); });
    }

    void finishSplash() {
        if (splashDone || isFinishing() || isDestroyed()) return;
        splashDone = true; show(tab); fetchCatalog(false);
        if (handlePendingInstall()) return;
        boolean auto = p.getBoolean("autoUpdate", true);
        // Notification permission first (once, never over splash);
        // its result handler runs the waiting update check.
        if (auto && askNotificationPermissionOnce()) return;
        if (forceUpdateCheck) { forceUpdateCheck = false; checkUpdate(true); }
        else if (auto) checkUpdate(false);
        // Auto-update OFF: no popup on open. Manual check only.
    }
    // ---------- helpers ----------
    int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    int alpha(int color,int a){ return Color.argb(a,Color.red(color),Color.green(color),Color.blue(color)); }
    int mix(int a,int b,float f){ return Color.rgb((int)(Color.red(a)+(Color.red(b)-Color.red(a))*f),(int)(Color.green(a)+(Color.green(b)-Color.green(a))*f),(int)(Color.blue(a)+(Color.blue(b)-Color.blue(a))*f)); }
    android.graphics.drawable.GradientDrawable grad(int[] colors,int radius,int stroke,int strokeColor){
        android.graphics.drawable.GradientDrawable g=new android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TL_BR,colors);
        g.setCornerRadius(dp(radius)); if(stroke>0)g.setStroke(dp(stroke),strokeColor); return g;
    }
    void premiumBg(View v,Th t){
        boolean light=Color.red(t.bg)+Color.green(t.bg)+Color.blue(t.bg)>520;
        v.setBackground(grad(light?new int[]{0xFFF7FBF8,0xFFE8F4EE,t.bg}:new int[]{mix(t.bg,Color.BLACK,.45f),t.bg,mix(t.bg,t.accent,.16f)},0,0,0));
    }
    void roundClip(View v,int radius){
        v.setClipToOutline(true);
        v.setOutlineProvider(new ViewOutlineProvider(){public void getOutline(View view,Outline o){o.setRoundRect(0,0,view.getWidth(),view.getHeight(),dp(radius));}});
    }
    TextView chip(String text,int bg,int fg,int sp){
        TextView v=tv(text,sp,fg,true,Gravity.CENTER);
        v.setBackground(grad(new int[]{alpha(bg,235),alpha(mix(bg,Color.BLACK,.25f),235)},14,1,alpha(Color.WHITE,70)));
        v.setPadding(dp(9),dp(4),dp(9),dp(4)); return v;
    }
    FrameLayout heroCard(Th t,Wp w,String eyebrow,String title,String sub,int height){
        FrameLayout f=new FrameLayout(this);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(height)); lp.setMargins(dp(12),dp(8),dp(12),dp(10)); f.setLayoutParams(lp);
        ImageView iv=new ImageView(this); iv.setImageBitmap(art(w,760,Math.max(200,dp(height)*2))); iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        f.addView(iv,new FrameLayout.LayoutParams(-1,-1));
        View shade=new View(this); shade.setBackground(grad(new int[]{0x18000000,0x33000000,0xD9000000},22,1,alpha(Color.WHITE,55)));
        f.addView(shade,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout texts=col(Color.TRANSPARENT); texts.setPadding(dp(18),dp(16),dp(18),dp(16)); texts.setGravity(Gravity.BOTTOM);
        TextView e=chip(eyebrow,t.accent,t.accentText,10); LinearLayout.LayoutParams el=new LinearLayout.LayoutParams(-2,-2); e.setLayoutParams(el); texts.addView(e);
        TextView h=tv(title,27,Color.WHITE,true,Gravity.START); h.setShadowLayer(8,0,3,Color.BLACK); texts.addView(h);
        TextView d=tv(sub,13,0xFFE8F5EE,false,Gravity.START); d.setShadowLayer(6,0,2,Color.BLACK); texts.addView(d);
        FrameLayout.LayoutParams tl=new FrameLayout.LayoutParams(-1,-1); f.addView(texts,tl);
        roundClip(f,22); f.setElevation(dp(8)); f.setOnClickListener(v->showWallpaper(w)); return f;
    }
    LinearLayout col(int bg) { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setBackgroundColor(bg); return l; }
    LinearLayout row() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.HORIZONTAL); l.setGravity(Gravity.CENTER_VERTICAL); return l; }
    TextView tv(String s, int sp, int color, boolean bold, int grav) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        t.setGravity(grav); t.setTypeface(font(), bold ? Typeface.BOLD : Typeface.NORMAL);
        t.setPadding(dp(4), dp(3), dp(4), dp(3)); return t;
    }
    Button btn(String s, int bg, int fg, int sp) {
        Button b = new Button(this); b.setText(s); b.setTextSize(sp); b.setTextColor(fg);
        b.setTypeface(font(), Typeface.BOLD); b.setAllCaps(false);
        b.setBackground(grad(new int[]{mix(bg,Color.WHITE,.18f),bg,mix(bg,Color.BLACK,.20f)},15,1,alpha(Color.WHITE,65)));
        b.setElevation(dp(3)); b.setStateListAnimator(null);
        b.setPadding(dp(10), dp(6), dp(10), dp(6));
        b.setMinHeight(dp(48)); b.setMinimumHeight(dp(48));
        return b;
    }
    LinearLayout card(Th t) {
        LinearLayout l = col(Color.TRANSPARENT);
        l.setBackground(grad(new int[]{alpha(mix(t.card,Color.WHITE,.10f),242),alpha(t.card,232),alpha(mix(t.card,Color.BLACK,.18f),242)},20,1,alpha(t.accent,72)));
        l.setElevation(dp(5));
        l.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dp(12), dp(6), dp(12), dp(6)); l.setLayoutParams(lp); return l;
    }
    void add(LinearLayout parent, View v) { parent.addView(v); }
    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
    Set<String> favs() { return new HashSet<>(p.getStringSet("favs", new HashSet<>())); }
    Set<String> downloads() { return new HashSet<>(p.getStringSet("downloads", new HashSet<>())); }
    boolean isFav(Wp w) { return favs().contains(w.id); }
    void toggleFav(Wp w) {
        Set<String> s = favs(); if (s.contains(w.id)) s.remove(w.id); else s.add(w.id);
        p.edit().putStringSet("favs", s).apply(); updateRotateNext();
    }
    /** Keep the next rotation wallpaper ready for the background receiver. */
    void updateRotateNext() {
        List<Wp> fav = new ArrayList<>();
        for (Wp w : allWps()) if (isFav(w)) fav.add(w);
        if (fav.isEmpty()) { p.edit().remove("rotateNext").remove("rotateList").apply(); return; }
        StringBuilder sb = new StringBuilder();
        for (Wp w : fav) {
            if (sb.length() > 0) sb.append(";");
            sb.append(w.id).append("|").append(w.c1).append("|").append(w.c2)
              .append("|").append(w.c3).append("|").append(w.pat);
        }
        int idx = Math.abs(p.getInt("rotateIdx", 0)) % fav.size();
        Wp w = fav.get(idx);
        p.edit().putString("rotateList", sb.toString())
            .putString("rotateNext", w.id + "|" + w.c1 + "|" + w.c2 + "|" + w.c3 + "|" + w.pat).apply();
    }

    // ---------- wallpaper art (cached thumbnails) ----------
    static final android.util.LruCache<String,Bitmap> ART_CACHE =
        new android.util.LruCache<String,Bitmap>((int)(Runtime.getRuntime().maxMemory()/1024/8)) {
            @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount()/1024; }
        };
    Bitmap art(Wp w, int width, int height) {
        String key = w.id + "@" + width + "x" + height;
        Bitmap b = ART_CACHE.get(key);
        if (b == null) { b = Art.render(w.id, w.c1, w.c2, w.c3, w.pat, width, height); ART_CACHE.put(key, b); }
        return b;
    }
    ImageView thumb(Wp w, int wdp, int hdp) {
        ImageView iv = new ImageView(this);
        iv.setImageBitmap(art(w, 240, 380));
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP); roundClip(iv,17); iv.setElevation(dp(5));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(wdp), dp(hdp));
        lp.setMargins(dp(4), dp(4), dp(4), dp(4)); iv.setLayoutParams(lp);
        iv.setOnClickListener(v -> showWallpaper(w));
        return iv;
    }

    // ---------- remote catalog (new items without app update) ----------
    static final String CATALOG_URL = "https://raw.githubusercontent.com/Mashrafe0274/MyTheme/main/catalog.json";
    List<Wp> remoteWps = new ArrayList<>();
    List<String[]> remoteThemes = new ArrayList<>(), remoteFonts = new ArrayList<>();
    List<Wp> allWps() { List<Wp> l = new ArrayList<>(WPS); l.addAll(remoteWps); return l; }
    List<String[]> allThemes() { List<String[]> l = new ArrayList<>(); for (String[] x : Content.THEMES) l.add(x); l.addAll(remoteThemes); return l; }
    List<String[]> allFonts() { List<String[]> l = new ArrayList<>(); for (String[] x : Content.FONTS) l.add(x); l.addAll(remoteFonts); return l; }
    java.io.File catalogFile() { return new java.io.File(getFilesDir(), "catalog.json"); }
    void loadCatalogCache() {
        // Parse off the main thread; refresh the page when ready.
        new Thread(() -> {
            String s = "";
            try {
                java.io.File f = catalogFile();
                if (f.isFile()) s = new String(java.nio.file.Files.readAllBytes(f.toPath()), "UTF-8");
                else s = p.getString("catalog", ""); // migrate old storage
            } catch (Exception ignored) {}
            if (s.isEmpty()) return;
            final String body = s;
            runOnUiThread(() -> {
                if (parseCatalog(body) && splashDone && curOpen != null) {
                    restoring = true; try { curOpen.run(); } finally { restoring = false; }
                }
            });
        }).start();
    }
    static int safeColor(String v, int fallback) {
        try { return Color.parseColor(v); } catch (Exception e) { return fallback; }
    }
    /** Parse into temp lists first: a broken/partial catalog never wipes the
     *  good one, duplicates (by ID, incl. bundled) and junk entries are dropped. */
    boolean parseCatalog(String s) {
        try {
            org.json.JSONObject o = new org.json.JSONObject(s);
            List<Wp> nw = new ArrayList<>();
            List<String[]> nt = new ArrayList<>(), nf = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (Wp w : WPS) seen.add(w.id);
            org.json.JSONArray wa = o.optJSONArray("wallpapers");
            if (wa != null) for (int i = 0; i < wa.length() && nw.size() < 500; i++) {
                org.json.JSONObject w = wa.optJSONObject(i); if (w == null) continue;
                String name = w.optString("name","").trim(); if (name.isEmpty()) continue;
                String id = w.optString("id","").trim(); if (id.isEmpty()) id = "cat-" + slug(name);
                id = id.replaceAll("[^A-Za-z0-9._-]", "-");
                if (!seen.add(id)) continue;
                String cat = w.optString("cat","Nature");
                boolean knownCat = false;
                for (String k : new String[]{"Nature","Sky","Plants","Abstract","Minimalist",
                        "Business","Photograph","Cartoon","Anime","Animals","Travel","OS"})
                    if (k.equals(cat)) knownCat = true;
                if (!knownCat) cat = "Abstract";
                int pat = Math.max(1, Math.min(7, w.optInt("pat", 6)));
                nw.add(new Wp(id, name, cat,
                    safeColor(w.optString("c1",""), 0xFF04231A), safeColor(w.optString("c2",""), 0xFF0B5C43),
                    safeColor(w.optString("c3",""), 0xFFF5C542), pat));
            }
            Set<String> seenT = new HashSet<>(); for (String[] x : Content.THEMES) seenT.add(x[0]);
            org.json.JSONArray ta = o.optJSONArray("themes");
            if (ta != null) for (int i = 0; i < ta.length() && nt.size() < 200; i++) {
                org.json.JSONObject w = ta.optJSONObject(i); if (w == null) continue;
                String name = w.optString("name","").trim(); if (name.isEmpty()) continue;
                String id = w.optString("id","").trim(); if (id.isEmpty()) id = "cat-" + slug(name);
                id = id.replaceAll("[^A-Za-z0-9._-]", "-");
                if (!seenT.add(id)) continue;
                nt.add(new String[]{id, name,
                    String.format("#%06X", safeColor(w.optString("bg",""),0xFF04231A)&0xFFFFFF),
                    String.format("#%06X", safeColor(w.optString("card",""),0xFF0B3D2E)&0xFFFFFF),
                    String.format("#%06X", safeColor(w.optString("accent",""),0xFFD4AF37)&0xFFFFFF)});
            }
            Set<String> seenF = new HashSet<>(); for (String[] x : Content.FONTS) seenF.add(x[0]);
            org.json.JSONArray fa = o.optJSONArray("fonts");
            if (fa != null) for (int i = 0; i < fa.length() && nf.size() < 200; i++) {
                org.json.JSONObject w = fa.optJSONObject(i); if (w == null) continue;
                String name = w.optString("name","").trim(); if (name.isEmpty()) continue;
                String id = w.optString("id","").trim(); if (id.isEmpty()) id = "cat-" + slug(name);
                id = id.replaceAll("[^A-Za-z0-9._-]", "-");
                if (!seenF.add(id)) continue;
                int weight = Math.max(100, Math.min(900, w.optInt("weight", 400)));
                int style = Math.max(0, Math.min(3, w.optInt("style", 0)));
                String fam = w.optString("family","sans-serif");
                boolean knownFam = false;
                for (String k : new String[]{"sans-serif","sans-serif-condensed",
                        "sans-serif-smallcaps","serif","serif-monospace","monospace","cursive","casual"})
                    if (k.equals(fam)) knownFam = true;
                if (!knownFam) fam = "sans-serif";
                nf.add(new String[]{id, name, fam,
                    String.valueOf(weight), String.valueOf(style)});
            }
            // A missing/empty section never wipes the good saved section.
            if (!nw.isEmpty()) remoteWps = nw;
            if (!nt.isEmpty()) remoteThemes = nt;
            if (!nf.isEmpty()) remoteFonts = nf;
            return true;
        } catch (Exception e) { return false; }
    }
    void fetchCatalog(boolean manual) {
        if (catalogLoading) { if (manual) toast("Catalog is already loading…"); return; }
        catalogLoading = true;
        final int gen = ++catalogGen;
        final String prevTheme = p.getString("themeId", "");
        final String prevFont = p.getString("fontId", "");
        new Thread(() -> {
            try {
                java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(CATALOG_URL).openConnection();
                c.setConnectTimeout(8000); c.setReadTimeout(8000);
                c.setRequestProperty("User-Agent", "MyTheme/" + VERSION);
                if (c.getResponseCode() != 200) throw new Exception("HTTP " + c.getResponseCode());
                StringBuilder sb = new StringBuilder();
                try (java.io.BufferedReader r = new java.io.BufferedReader(
                        new java.io.InputStreamReader(c.getInputStream(), "UTF-8"))) {
                    String line; while ((line = r.readLine()) != null) {
                        sb.append(line);
                        if (sb.length() > 2_000_000) throw new Exception("catalog too large");
                    }
                }
                String body = sb.toString();
                runOnUiThread(() -> {
                    catalogLoading = false;
                    if (gen != catalogGen) return; // stale response
                    if (parseCatalog(body)) {
                        try { java.nio.file.Files.write(catalogFile().toPath(),
                            body.getBytes("UTF-8")); } catch (Exception ignored) {}
                        p.edit().remove("catalog").apply();
                        boolean themeGone = !prevTheme.isEmpty()
                            && !selectedTheme()[0].equals(prevTheme);
                        boolean fontGone = !prevFont.isEmpty()
                            && !selectedFont()[0].equals(prevFont);
                        if (themeGone || fontGone)
                            toast("Your selected " + (themeGone ? "theme" : "font")
                                + " was removed from catalog — switched to default");
                        else if (manual) toast("Catalog updated: +" + remoteWps.size() + " wallpapers, +"
                            + remoteThemes.size() + " themes, +" + remoteFonts.size() + " fonts");
                        if (splashDone && curOpen != null) {
                            saveScroll(); restoring = true;
                            try { curOpen.run(); } finally { restoring = false; }
                        }
                    } else if (manual) toast("Catalog data was invalid — keeping saved catalog");
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    catalogLoading = false;
                    if (manual) toast("Offline — showing saved catalog");
                });
            }
        }).start();
    }

    // ---------- shell ----------
    void show(String which) {
        if (!which.equals(tab)) query = ""; // search never leaks across pages
        saveScroll();
        final String ht = homeTab;
        enter("tab:" + which + ":" + ht, () -> { homeTab = ht; show(which); });
        inSub=false; tab = which;
        Th t = th();
        LinearLayout shell = col(t.bg); premiumBg(shell,t);
        // top bar: menu, title, search icon / refresh
        LinearLayout top = row(); top.setPadding(dp(8), dp(10), dp(8), dp(4));
        Button menu = btn("☰", t.card, t.text, 17);
        menu.setContentDescription("Menu"); menu.setMinWidth(dp(48));
        menu.setOnClickListener(v -> showMenu());
        top.addView(menu);
        String pageTitle = which.equals("category") ? "Category"
            : which.equals("collections") ? "Collections"
            : which.equals("me") ? "Me" : "My Theme";
        TextView title = tv(pageTitle, 21, t.text, true, Gravity.START);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1)); top.addView(title);
        Button refresh = btn(catalogLoading ? "⏳" : "🔄", t.card, t.text, 15);
        refresh.setContentDescription("Refresh catalog"); refresh.setMinWidth(dp(48));
        refresh.setOnClickListener(v -> { toast("Checking for new wallpapers…"); fetchCatalog(true); });
        top.addView(refresh);
        shell.addView(top);
        ScrollView sv = new ScrollView(this);
        page = col(Color.TRANSPARENT); page.setPadding(dp(4), dp(2), dp(4), dp(16));
        sv.addView(page);
        sv.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1));
        shell.addView(sv);
        restoreScroll(sv, curKey);
        // bottom nav
        LinearLayout nav = row(); nav.setBackground(grad(new int[]{alpha(mix(t.card,Color.WHITE,.12f),245),alpha(t.card,238)},22,1,alpha(t.accent,80)));
        nav.setPadding(dp(7), dp(7), dp(7), dp(7)); nav.setElevation(dp(10));
        LinearLayout.LayoutParams navLp=new LinearLayout.LayoutParams(-1,-2); navLp.setMargins(dp(12),dp(4),dp(12),dp(12)); nav.setLayoutParams(navLp);
        String[][] items = {{"home","⌂\nHome"},{"category","▦\nCategory"},{"collections","✦\nCollections"},{"me","◉\nMe"}};
        for (String[] it : items) {
            Button b = btn(it[1], tab.equals(it[0]) ? t.accent : t.card,
                tab.equals(it[0]) ? t.accentText : t.sub, 12);
            b.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
            b.setOnClickListener(v -> show(it[0]));
            nav.addView(b);
        }
        shell.addView(nav);
        root.removeAllViews(); menuOpen = false; menuOverlay = null; root.addView(shell);
        switch (tab) {
            case "category": pageCategory(t); break;
            case "collections": pageCollections(t); break;
            case "me": pageMe(t); break;
            default: pageHome(t);
        }
    }
    LinearLayout searchBox(Th t, String hint) {
        LinearLayout wrap = row();
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(-1, -2);
        wlp.setMargins(dp(12), dp(6), dp(12), dp(6)); wrap.setLayoutParams(wlp);
        EditText e = new EditText(this); e.setHint(hint); e.setText(query);
        e.setTextColor(t.text); e.setHintTextColor(t.sub); e.setSingleLine(true);
        e.setTypeface(font());
        e.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        e.setBackground(grad(new int[]{alpha(mix(t.card,Color.WHITE,.12f),242),alpha(t.card,232)},24,1,alpha(t.accent,75))); e.setElevation(dp(4));
        e.setPadding(dp(16), dp(10), dp(16), dp(10));
        e.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        e.setSelection(e.getText().length());
        e.setOnEditorActionListener((v, actionId, ev) -> {
            android.view.inputmethod.InputMethodManager imm =
                (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
            refreshResults(); return true;
        });
        e.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable s) {
                String q = s.toString();
                if (!q.equals(query)) {
                    query = q;
                    // Debounce: re-rendering 52 theme / 39 font cards on
                    // every keystroke lags typing.
                    searchHandler.removeCallbacksAndMessages(null);
                    searchHandler.postDelayed(() -> refreshResults(), 250);
                }
            }
        });
        wrap.addView(e);
        Button clear = btn("✕", t.card, t.text, 15);
        clear.setContentDescription("Clear search"); clear.setMinWidth(dp(48));
        clear.setOnClickListener(v -> { query = ""; show(tab); });
        wrap.addView(clear);
        return wrap;
    }
    LinearLayout resultsBox = null;
    /** Re-render only the list under the search box, so typing never loses
     *  focus or closes the keyboard. */
    void refreshResults() {
        if (resultsBox == null) { show(tab); return; }
        Th t = th();
        LinearLayout saved = page;
        page = resultsBox; resultsBox.removeAllViews();
        if (tab.equals("category")) renderCategories(t);
        else renderHomeContent(t);
        page = saved;
    }
    String normalizedQuery() {
        String q = query.trim().toLowerCase(Locale.ROOT);
        String[][] syn = {{"ওয়ালপেপার","wallpaper"},{"থিম","theme"},{"ফন্ট","font"},
            {"ডার্ক","dark"},{"কালো","dark"},{"প্রকৃতি","nature"},{"আকাশ","sky"},
            {"গাছ","plants"},{"পশু","animals"},{"বিড়াল","cat"},{"ভ্রমণ","travel"},
            {"সংগ্রহ","collection"},{"পছন্দ","liked"}};
        for (String[] pair : syn) if (q.contains(pair[0])) q = q.replace(pair[0], pair[1]);
        return q;
    }
    boolean match(String s) {
        String q = normalizedQuery();
        return q.isEmpty() || s.toLowerCase(Locale.ROOT).contains(q);
    }
    /** Searching the word "wallpaper"/"theme"/"font" (or Bangla) shows that
     *  whole section instead of nothing. */
    boolean matchKind(String s, String kind) {
        String q = normalizedQuery();
        if (q.contains(kind)) {
            String rest = q.replace(kind, "").trim();
            return rest.isEmpty() || s.toLowerCase(Locale.ROOT).contains(rest);
        }
        return match(s);
    }

    int gridCols() {
        int wdp = getResources().getConfiguration().screenWidthDp;
        return Math.max(2, Math.min(6, wdp / 118));
    }
    void wallpaperGrid(Th t, List<Wp> list) { wallpaperGrid(t, list, "Nothing found. Try another search."); }
    void wallpaperGrid(Th t, List<Wp> list, String emptyMsg) {
        if (list.isEmpty()) { page.addView(tv(emptyMsg, 14, t.sub, false, Gravity.CENTER)); return; }
        LinearLayout box = col(Color.TRANSPARENT); page.addView(box);
        gridChunk(t, list, 0, box);
    }
    void gridChunk(Th t, List<Wp> list, int start, LinearLayout box) {
        int cols = gridCols();
        int cellW = Math.max(92, getResources().getConfiguration().screenWidthDp / cols - 14);
        int end = Math.min(list.size(), start + 30);
        LinearLayout r = null;
        for (int i = start; i < end; i++) {
            if ((i - start) % cols == 0) { r = row(); r.setGravity(Gravity.CENTER); box.addView(r); }
            Wp w = list.get(i);
            LinearLayout cell = col(Color.TRANSPARENT); cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setBackground(grad(new int[]{alpha(mix(t.card,Color.WHITE,.10f),238),alpha(t.card,228)},19,1,alpha(t.accent,58)));
            cell.setPadding(dp(4),dp(4),dp(4),dp(7)); cell.setElevation(dp(4));
            LinearLayout.LayoutParams cellLp=new LinearLayout.LayoutParams(dp(cellW+8),-2);
            cellLp.setMargins(dp(4),dp(5),dp(4),dp(5)); cell.setLayoutParams(cellLp);
            cell.setOnClickListener(v -> showWallpaper(w));
            cell.addView(thumb(w, cellW, (int)(cellW*1.58)));
            TextView n = tv(w.name, 11, t.text, true, Gravity.CENTER);
            n.setMaxLines(2); n.setEllipsize(android.text.TextUtils.TruncateAt.END);
            n.setLayoutParams(new LinearLayout.LayoutParams(dp(cellW), -2));
            cell.addView(n);
            LinearLayout chipRow = row(); chipRow.setGravity(Gravity.CENTER);
            boolean dl = downloads().contains(w.id);
            TextView dlChip = chip(dl ? "✓ DOWNLOADED" : "✦ FREE", alpha(t.accent,210), t.accentText, 8);
            dlChip.setPadding(dp(6), dp(4), dp(6), dp(4));
            chipRow.addView(dlChip);
            Button heart = btn(isFav(w) ? "❤️" : "🤍", t.card, t.text, 12);
            heart.setContentDescription(isFav(w) ? "Remove from Liked" : "Add to Liked");
            heart.setMinWidth(dp(40)); heart.setPadding(dp(4), dp(6), dp(4), dp(6));
            heart.setOnClickListener(v -> { toggleFav(w);
                heart.setText(isFav(w) ? "❤️" : "🤍"); });
            chipRow.addView(heart);
            cell.addView(chipRow);
            r.addView(cell);
        }
        if (end < list.size()) {
            Button more = btn("Load More (" + (list.size()-end) + " left)", t.accent, t.accentText, 13);
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1,-2);
            mlp.setMargins(dp(12),dp(8),dp(12),dp(8)); more.setLayoutParams(mlp);
            more.setOnClickListener(v -> { box.removeView(more); gridChunk(t, list, end, box); });
            box.addView(more);
        }
    }
    List<Wp> filtered(String cat) {
        List<Wp> l = new ArrayList<>();
        for (Wp w : allWps()) if ((cat == null || w.cat.equals(cat)) && matchKind(w.name + " " + w.cat, "wallpaper")) l.add(w);
        return l;
    }

    void pageHome(Th t) {
        page.addView(searchBox(t, "🔍 Search wallpaper, theme, font"));
        HorizontalScrollView hs = new HorizontalScrollView(this); hs.setHorizontalScrollBarEnabled(false);
        LinearLayout tabs = row(); tabs.setPadding(dp(10), dp(4), dp(10), dp(4));
        for (String s : new String[]{"Recommended","Themes","Fonts","Wallpapers"}) {
            Button b = btn(s, homeTab.equals(s) ? t.accent : t.card, homeTab.equals(s) ? t.accentText : t.text, 14);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.setMargins(dp(3),0,dp(3),0);
            b.setLayoutParams(lp);
            b.setOnClickListener(v -> { homeTab = s; query = ""; show("home"); });
            tabs.addView(b);
        }
        hs.addView(tabs); page.addView(hs);
        resultsBox = col(Color.TRANSPARENT); page.addView(resultsBox);
        LinearLayout saved = page; page = resultsBox; renderHomeContent(t); page = saved;
    }
    String countLine() {
        if (remoteWps.isEmpty())
            return WPS.size() + " wallpapers bundled • connect internet for more (online catalog)";
        return allWps().size() + " wallpapers • mostly dark • all free";
    }
    void renderHomeContent(Th t) {
        if (!query.trim().isEmpty()) {
            // Search finds wallpaper + theme + font together.
            boolean any = false;
            List<Wp> wl = filtered(null);
            if (!wl.isEmpty()) { any = true;
                page.addView(tv("Wallpapers", 16, t.text, true, Gravity.START));
                wallpaperGrid(t, wl); }
            boolean themeHit = false;
            for (String[] x : allThemes()) if (matchKind(x[1], "theme")) themeHit = true;
            if (themeHit) { any = true;
                page.addView(tv("Themes", 16, t.text, true, Gravity.START)); themeList(t); }
            boolean fontHit = false;
            for (String[] x : allFonts()) if (matchKind(x[1], "font")) fontHit = true;
            if (fontHit) { any = true;
                page.addView(tv("Fonts", 16, t.text, true, Gravity.START)); fontList(t); }
            if (!any) page.addView(tv("Nothing found. Try another search.", 14, t.sub, false, Gravity.CENTER));
            return;
        }
        if (homeTab.equals("Themes")) { themeList(t); return; }
        if (homeTab.equals("Fonts")) { fontList(t); return; }
        if (homeTab.equals("Wallpapers")) {
            page.addView(tv(countLine(), 12, t.sub, false, Gravity.CENTER));
            wallpaperGrid(t, filtered(null)); return;
        }
        List<Wp> all=allWps();
        int week = java.util.Calendar.getInstance().get(java.util.Calendar.WEEK_OF_YEAR);
        Wp featured=all.get(Math.abs(week*7)%all.size());
        page.addView(heroCard(t,featured,"✦ WEEKLY PICK","Dark. Rich.\nBeautiful.",allWps().size()+" wallpapers • "+allThemes().size()+" themes • "+allFonts().size()+" fonts",218));
        LinearLayout quick=row(); quick.setPadding(dp(12),0,dp(12),dp(4));
        String[][] qa={{"🖼️\nWallpapers","Wallpapers"},{"🎨\nThemes","Themes"},{"🔤\nFonts","Fonts"},{"✦\nCollections","Collections"}};
        for(String[] q:qa){Button b=btn(q[0],t.card,t.text,12); b.setLayoutParams(new LinearLayout.LayoutParams(0,dp(62),1));
          b.setOnClickListener(v->{if(q[1].equals("Collections"))show("collections");else{homeTab=q[1];query="";show("home");}}); quick.addView(b);}
        page.addView(quick);
        page.addView(tv("Recommended Wallpapers", 16, t.text, true, Gravity.START));
        wallpaperGrid(t, filtered(null));
    }

    void themeList(Th t) {
        page.addView(tv(allThemes().size() + " themes • mostly dark", 12, t.sub, false, Gravity.CENTER));
        boolean anyTheme = false;
        for (String[] x : allThemes()) if (matchKind(x[1], "theme")) anyTheme = true;
        if (!anyTheme) { page.addView(tv("Nothing found. Try another search.", 14, t.sub, false, Gravity.CENTER)); return; }
        String curId = selectedTheme()[0];
        for (String[] s : allThemes()) {
            if (!matchKind(s[1], "theme")) continue;
            boolean cur = s[0].equals(curId);
            LinearLayout c = card(t);
            LinearLayout r = row();
            LinearLayout sw = col(Color.parseColor(s[2]));
            sw.setBackground(grad(new int[]{Color.parseColor(s[2]),Color.parseColor(s[3]),mix(Color.parseColor(s[4]),Color.BLACK,.45f)},16,2,Color.parseColor(s[4])));
            sw.setElevation(dp(5)); sw.setLayoutParams(new LinearLayout.LayoutParams(dp(96), dp(74)));
            sw.setGravity(Gravity.CENTER);
            sw.addView(tv("Aa", 20, Color.parseColor(s[4]), true, Gravity.CENTER));
            r.addView(sw);
            LinearLayout mid = col(Color.TRANSPARENT);
            mid.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
            mid.addView(tv(s[1], 15, t.text, true, Gravity.START));
            mid.addView(tv(cur ? "✓ Applied" : "Free", 12, t.sub, false, Gravity.START));
            r.addView(mid);
            Button apply = btn(cur ? "✓ Applied" : "Apply", t.accent, t.accentText, 13);
            apply.setEnabled(!cur);
            apply.setOnClickListener(v -> applyTheme(s));
            r.addView(apply);
            c.setOnClickListener(v -> { if (!cur) applyTheme(s); });
            c.addView(r);
            LinearLayout r2 = row();
            Button wall = btn("🖼️ Set Matching Wallpaper (Home+Lock)", t.card, t.text, 12);
            wall.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
            wall.setOnClickListener(v -> setWallpaper(themeWallpaper(s),
                WallpaperManager.FLAG_SYSTEM | WallpaperManager.FLAG_LOCK, "Home + Lock"));
            r2.addView(wall);
            Button dl = btn("⬇ Download", t.card, t.text, 12);
            dl.setOnClickListener(v -> download(themeWallpaper(s)));
            r2.addView(dl);
            c.addView(r2);
            page.addView(c);
        }
        page.addView(tv("Theme colours apply inside this app and as a matching phone wallpaper. Android does not let any app recolour the whole phone system — that part depends on your phone brand's theme store.", 11, t.sub, false, Gravity.CENTER));
    }
    void applyTheme(String[] s) {
        saveScroll();
        int bg = Color.parseColor(s[2]);
        boolean lightTheme = Color.red(bg)+Color.green(bg)+Color.blue(bg) > 520;
        p.edit().putString("themeId", s[0]).putString("mode", lightTheme ? "Light" : "Dark").apply();
        toast(s[1] + " applied");
        restoring = true; try { if (curOpen != null) curOpen.run(); else show(tab); }
        finally { restoring = false; }
    }
    Wp themeWallpaper(String[] s) {
        int pat = 1 + Math.abs(s[0].hashCode()) % 7;
        return new Wp("theme-" + s[0], s[1] + " Theme", "Themes",
            Color.parseColor(s[2]), Color.parseColor(s[3]), Color.parseColor(s[4]), pat);
    }
    void fontList(Th t) {
        page.addView(tv(allFonts().size() + " fonts • tap Apply to use in app", 12, t.sub, false, Gravity.CENTER));
        page.addView(tv("Note: Bangla preview may use your phone's Bengali font if the selected font has no Bangla letters. Font looks can differ by phone brand.", 11, t.sub, false, Gravity.CENTER));
        boolean anyFont = false;
        for (String[] x : allFonts()) if (matchKind(x[1], "font")) anyFont = true;
        if (!anyFont) { page.addView(tv("Nothing found. Try another search.", 14, t.sub, false, Gravity.CENTER)); return; }
        String curId = selectedFont()[0];
        for (String[] s : allFonts()) {
            if (!matchKind(s[1], "font")) continue;
            boolean cur = s[0].equals(curId);
            LinearLayout c = card(t);
            TextView prev = tv(s[1] + "\nHello • আসসালামু আলাইকুম • 1234567890", 21, t.text, false, Gravity.CENTER);
            prev.setBackground(grad(new int[]{mix(t.bg,Color.BLACK,.25f),t.card,mix(t.accent,Color.BLACK,.55f)},17,1,alpha(t.accent,90)));
            prev.setPadding(dp(12),dp(18),dp(12),dp(18)); prev.setElevation(dp(4));
            prev.setTypeface(typefaceOf(s));
            c.addView(prev);
            c.addView(tv(cur ? "✓ Applied in app" : "Free", 12, t.sub, false, Gravity.CENTER));
            LinearLayout r = row();
            Button apply = btn(cur ? "✓ Applied" : "Apply", t.accent, t.accentText, 13);
            apply.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
            apply.setEnabled(!cur);
            apply.setOnClickListener(v -> applyFont(s));
            r.addView(apply);
            c.setOnClickListener(v -> { if (!cur) applyFont(s); });
            Button dl = btn("⬇ Preview Image", t.card, t.text, 12);
            dl.setOnClickListener(v -> downloadFontPreview(s));
            r.addView(dl);
            c.addView(r); page.addView(c);
        }
        Button sys = btn("📱 Open Phone Font / Display Settings", t.accent, t.accentText, 13);
        sys.setOnClickListener(v -> openDisplaySettings());
        page.addView(sys);
        page.addView(tv("Font applies inside this app. Android does not let any app change the whole phone's system font — use the button above for your phone's own font settings (available on Samsung, Xiaomi, Vivo, Oppo etc.).", 11, t.sub, false, Gravity.CENTER));
    }
    void applyFont(String[] s) {
        saveScroll();
        p.edit().putString("fontId", s[0]).apply();
        toast(s[1] + " applied in app");
        restoring = true; try { if (curOpen != null) curOpen.run(); else show(tab); }
        finally { restoring = false; }
    }
    void openDisplaySettings() {
        String[] actions = {android.provider.Settings.ACTION_DISPLAY_SETTINGS,
                            android.provider.Settings.ACTION_SETTINGS};
        for (String a : actions) {
            try { startActivity(new Intent(a)); return; } catch (Exception ignored) {}
        }
        toast("Could not open phone settings");
    }
    void downloadFontPreview(String[] s) {
        if (Build.VERSION.SDK_INT < 29
                && checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                   != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            pendingFont = s;
            requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, 43);
            return;
        }
        new Thread(() -> {
            try {
                Bitmap bmp = Bitmap.createBitmap(1080, 720, Bitmap.Config.ARGB_8888);
                Canvas cv = new Canvas(bmp);
                Paint bg = new Paint(); bg.setColor(0xFF0B1F17); cv.drawRect(0,0,1080,720,bg);
                Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
                pt.setColor(Color.WHITE); pt.setTextAlign(Paint.Align.CENTER);
                pt.setTypeface(typefaceOf(s)); pt.setTextSize(84);
                cv.drawText(s[1], 540, 220, pt);
                pt.setTextSize(64);
                cv.drawText("Hello • আসসালামু আলাইকুম", 540, 380, pt);
                cv.drawText("ABCDEFGHIJKLM", 540, 500, pt);
                cv.drawText("1234567890", 540, 620, pt);
                saveToGallery(bmp, s[1].replaceAll("[^A-Za-z0-9]+","_") + "_font_preview.jpg");
                Set<String> dl = downloads(); dl.add("font-" + s[0]);
                p.edit().putStringSet("downloads", dl).apply();
                runOnUiThread(() -> toast("✓ Preview image (not font file) saved to Pictures/MyTheme"));
            } catch (Exception e) {
                runOnUiThread(() -> toast("Download failed: " + e.getMessage()));
            }
        }).start();
    }
    void saveToGallery(Bitmap bmp, String file) throws Exception {
        if (Build.VERSION.SDK_INT < 29) {
            File dir = new File(Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_PICTURES), "MyTheme");
            if (!dir.exists() && !dir.mkdirs()) throw new Exception("storage unavailable");
            File out = new File(dir, file);
            try (FileOutputStream os = new FileOutputStream(out)) {
                if (!bmp.compress(Bitmap.CompressFormat.JPEG, 92, os))
                    throw new Exception("could not save image");
            } catch (Exception e) { out.delete(); throw e; }
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Images.Media.DATA, out.getAbsolutePath());
            cv.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
            getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
            return;
        }
        ContentValues cv = new ContentValues();
        cv.put(MediaStore.Images.Media.DISPLAY_NAME, file);
        cv.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
        cv.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/MyTheme");
        cv.put(MediaStore.Images.Media.IS_PENDING, 1);
        Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
        if (uri == null) throw new Exception("storage unavailable");
        try (OutputStream os = getContentResolver().openOutputStream(uri)) {
            if (os == null || !bmp.compress(Bitmap.CompressFormat.JPEG, 92, os))
                throw new Exception("could not save image");
        } catch (Exception e) {
            try { getContentResolver().delete(uri, null, null); } catch (Exception ignored) {}
            throw e;
        }
        ContentValues done = new ContentValues();
        done.put(MediaStore.Images.Media.IS_PENDING, 0);
        getContentResolver().update(uri, done, null, null);
    }

    void pageCategory(Th t) {
        page.addView(searchBox(t, "🔍 Search category"));
        resultsBox = col(Color.TRANSPARENT); page.addView(resultsBox);
        LinearLayout saved = page; page = resultsBox; renderCategories(t); page = saved;
    }
    void renderCategories(Th t) {
        section(t, "Lockscreen", new String[]{"Auto Rotate","All Wallpapers","Tap Preview"});
        section(t, "Content", new String[]{"Cartoon","Animals","Nature","Sky","Plants","Travel","OS"});
        section(t, "Style", new String[]{"Minimalist","Anime","Business","Abstract","Photograph"});
        section(t, "Special Effects", new String[]{"Charging effect","Multiple wallpapers"});
        boolean any = false;
        for (String c : new String[]{"Auto Rotate","All Wallpapers","Tap Preview","Cartoon","Animals",
                "Nature","Sky","Plants","Travel","OS","Minimalist","Anime","Business","Abstract",
                "Photograph","Charging effect","Multiple wallpapers"})
            if (match(c)) any = true;
        if (!any) page.addView(tv("Nothing found. Try another search.", 14, t.sub, false, Gravity.CENTER));
    }
    void section(Th t, String title, String[] cats) {
        boolean any = false;
        for (String c : cats) if (match(c)) any = true;
        if (!any) return;
        page.addView(tv(title, 16, t.text, true, Gravity.START));
        LinearLayout r = null; int shown = 0;
        for (String cat : cats) {
            if (!match(cat)) continue;
            if (shown % 2 == 0) { r = row(); page.addView(r); }
            shown++;
            Wp sample = null;
            for (Wp w : allWps()) if (w.cat.equals(cat)) { sample = w; break; }
            if (sample == null) sample = allWps().get(Math.abs(cat.hashCode()) % allWps().size());
            FrameLayout f = new FrameLayout(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(92), 1);
            lp.setMargins(dp(6), dp(5), dp(6), dp(5)); f.setLayoutParams(lp);
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(art(sample, 360, 184));
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            f.addView(iv, new FrameLayout.LayoutParams(-1, -1));
            View shade=new View(this); shade.setBackground(grad(new int[]{0x66000000,0x11000000,0x99000000},18,1,alpha(Color.WHITE,55)));
            f.addView(shade,new FrameLayout.LayoutParams(-1,-1)); roundClip(f,18); f.setElevation(dp(6));
            int cnt=0; for (Wp w2 : allWps()) if (w2.cat.equals(cat)) cnt++;
            if (cat.equals("All Wallpapers") || cat.equals("Tap Preview")) cnt = allWps().size();
            if (cat.equals("Auto Rotate") || cat.equals("Multiple wallpapers")) {
                cnt = 0; for (Wp w2 : allWps()) if (isFav(w2)) cnt++;
            }
            String labelText = cat.equals("Charging effect")
                ? cat + " • " + (p.getBoolean("chargingFx", false) ? "ON" : "OFF")
                : cat + " • " + cnt;
            TextView label = chip(labelText,0xAA000000,Color.WHITE,14);
            label.setShadowLayer(6, 0, 2, Color.BLACK);
            FrameLayout.LayoutParams llp = new FrameLayout.LayoutParams(-2, -2);
            llp.gravity = Gravity.TOP | Gravity.START; llp.setMargins(dp(10), dp(8), 0, 0);
            f.addView(label, llp);
            f.setOnClickListener(v -> openCategory(cat));
            r.addView(f);
        }
    }
    void openCategory(String cat) {
        if (cat.equals("Auto Rotate") || cat.equals("Multiple wallpapers")) { showEffects("multiple"); return; }
        if (cat.equals("Charging effect")) { showEffects("charging"); return; }
        if (cat.equals("Tap Preview")) { showEffects("interactive"); return; }
        if (cat.equals("All Wallpapers")) { query = ""; showList("All Wallpapers", filtered(null)); return; }
        showList(cat, filtered(cat));
    }
    List<Wp> listForTitle(String title) {
        if (title.contains("Liked")) { List<Wp> l=new ArrayList<>();
            for (Wp w : allWps()) if (isFav(w)) l.add(w); return l; }
        if (title.contains("Downloads")) { List<Wp> l=new ArrayList<>();
            for (Wp w : allWps()) if (downloads().contains(w.id)) l.add(w); return l; }
        if (title.contains("Resources")) { List<Wp> l=new ArrayList<>();
            for (Wp w : allWps()) if (isFav(w) || downloads().contains(w.id)) l.add(w); return l; }
        if (title.equals("All Wallpapers")) return filtered(null);
        if (title.equals("Dark Collection")) { List<Wp> l = new ArrayList<>();
            for (Wp w : allWps()) if (Color.red(w.c1) + Color.green(w.c1) + Color.blue(w.c1) < 220) l.add(w);
            return l; }
        return filtered(title);
    }
    void showList(String title, List<Wp> list) { inSub=true;
        enter("list:" + title, () -> showList(title, listForTitle(title)));
        Th t = th();
        LinearLayout shell = col(t.bg); premiumBg(shell,t);
        LinearLayout top = row(); top.setPadding(dp(8), dp(10), dp(8), dp(4));
        Button back = btn("←", t.card, t.text, 17); back.setOnClickListener(v -> onBackPressed());
        top.addView(back); top.addView(tv(title, 19, t.text, true, Gravity.START));
        shell.addView(top);
        ScrollView sv = new ScrollView(this); page = col(Color.TRANSPARENT); sv.addView(page);
        sv.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1)); shell.addView(sv);
        root.removeAllViews(); menuOpen = false; menuOverlay = null; root.addView(shell);
        restoreScroll(sv, curKey);
        page.addView(tv(list.size() + " wallpapers • Free", 12, t.sub, false, Gravity.CENTER));
        String empty = title.contains("Liked") ? "No liked wallpapers yet. Tap 🤍 on any wallpaper."
            : title.contains("Downloads") ? "Nothing downloaded yet."
            : title.contains("Resources") ? "Your liked and downloaded wallpapers will appear here."
            : "Nothing found. Try another search.";
        wallpaperGrid(t, list, empty);
        if (title.contains("Downloads") || title.contains("Resources")) {
            for (String[] th2 : allThemes())
                if (downloads().contains("theme-" + th2[0]))
                    page.addView(tv("🎨 Theme wallpaper downloaded: " + th2[1], 13, t.text, false, Gravity.CENTER));
            for (String[] fo : allFonts())
                if (downloads().contains("font-" + fo[0]))
                    page.addView(tv("🔤 Font preview image downloaded: " + fo[1], 13, t.text, false, Gravity.CENTER));
        }
    }

    void pageCollections(Th t) {
        page.addView(tv("✦ Collections", 22, t.text, true, Gravity.START));
        if(!allWps().isEmpty()) {
            FrameLayout hero = heroCard(t,allWps().get(7%allWps().size()),"✦ COLLECTIONS","Collections","Picks • Travel • Dark gallery — tap for Dark Collection",190);
            hero.setOnClickListener(v -> {
                List<Wp> dark2 = new ArrayList<>();
                for (Wp w : allWps()) if (Color.red(w.c1)+Color.green(w.c1)+Color.blue(w.c1) < 220) dark2.add(w);
                showList("Dark Collection", dark2);
            });
            page.addView(hero);
        }
        page.addView(tv("Picks For You", 16, t.text, true, Gravity.START));
        List<Wp> weekly = new ArrayList<>();
        List<Wp> all = allWps();
        int week = java.util.Calendar.getInstance().get(java.util.Calendar.WEEK_OF_YEAR);
        for (int i = 0; i < Math.min(6, all.size()); i++) weekly.add(all.get((week + i * 5) % all.size()));
        wallpaperGrid(t, weekly);
        page.addView(tv("Travel Around World", 16, t.text, true, Gravity.START));
        wallpaperGrid(t, filtered("Travel"));
        page.addView(tv("Dark Collection", 16, t.text, true, Gravity.START));
        List<Wp> dark = new ArrayList<>();
        for (Wp w : all) if (Color.red(w.c1) + Color.green(w.c1) + Color.blue(w.c1) < 220) dark.add(w);
        wallpaperGrid(t, dark);
        LinearLayout c = card(t);
        c.addView(tv("Selected Fonts", 15, t.text, true, Gravity.START));
        int shownFonts = 0;
        for (String[] fo : allFonts()) {
            if (shownFonts >= 3) break; shownFonts++;
            TextView fp = tv(fo[1] + " — Hello 123", 17, t.text, false, Gravity.START);
            fp.setTypeface(typefaceOf(fo)); c.addView(fp);
        }
        Button b = btn("View Fonts", t.accent, t.accentText, 13);
        b.setOnClickListener(v -> { homeTab = "Fonts"; show("home"); });
        c.addView(b); page.addView(c);
    }

    // ---------- wallpaper detail ----------
    void showWallpaper(Wp w) { inSub=true;
        enter("wp:" + w.id, () -> showWallpaper(w));
        Th t = th();
        LinearLayout shell = col(t.bg); premiumBg(shell,t);
        LinearLayout top = row(); top.setPadding(dp(8), dp(10), dp(8), dp(4));
        Button back = btn("←", t.card, t.text, 17); back.setOnClickListener(v -> onBackPressed());
        top.addView(back);
        TextView title = tv(w.name, 18, t.text, true, Gravity.START);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1)); top.addView(title);
        Button fav = btn(isFav(w) ? "❤️" : "🤍", t.card, t.text, 16);
        fav.setContentDescription("Like wallpaper"); fav.setMinWidth(dp(48));
        fav.setOnClickListener(v -> { toggleFav(w); fav.setText(isFav(w) ? "❤️" : "🤍"); });
        top.addView(fav);
        shell.addView(top);
        ScrollView sv = new ScrollView(this); LinearLayout body = col(Color.TRANSPARENT); sv.addView(body);
        sv.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1)); shell.addView(sv);
        restoreScroll(sv, curKey);
        ImageView iv = new ImageView(this);
        int[] ds = deviceSize();
        int previewH = Math.max(700, Math.min(1600, 720 * ds[1] / Math.max(1, ds[0])));
        iv.setImageBitmap(art(w, 720, previewH));
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP); roundClip(iv,24); iv.setElevation(dp(10));
        int screenW = getResources().getConfiguration().screenWidthDp;
        int imgH = Math.min(560, Math.max(320, (screenW - 28) * ds[1] / Math.max(1, ds[0])));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(-1, dp(imgH));
        ilp.setMargins(dp(14), dp(6), dp(14), dp(6)); iv.setLayoutParams(ilp);
        body.addView(iv);
        body.addView(tv(w.name + " • " + w.cat + " • Free • " + deviceSize()[0] + "×" + deviceSize()[1], 14, t.sub, false, Gravity.CENTER));
        LinearLayout r1 = row(); r1.setGravity(Gravity.CENTER);
        Button home = btn("🏠 Set Home", t.accent, t.accentText, 13);
        home.setOnClickListener(v -> setWallpaper(w, WallpaperManager.FLAG_SYSTEM, "Home screen"));
        Button lock = btn("🔒 Set Lock", t.accent, t.accentText, 13);
        lock.setOnClickListener(v -> setWallpaper(w, WallpaperManager.FLAG_LOCK, "Lock screen"));
        Button both = btn("✦ Set Both", t.accent, t.accentText, 13);
        both.setOnClickListener(v -> setWallpaper(w, WallpaperManager.FLAG_SYSTEM | WallpaperManager.FLAG_LOCK, "Home + Lock"));
        home.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        lock.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        both.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        r1.addView(home); r1.addView(lock); r1.addView(both); body.addView(r1);
        LinearLayout r2 = row(); r2.setGravity(Gravity.CENTER);
        Button dl = btn("⬇ Download", t.card, t.text, 13);
        dl.setOnClickListener(v -> download(w));
        Button share = btn("↗ Share", t.card, t.text, 13);
        share.setOnClickListener(v -> share(w));
        dl.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        share.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        r2.addView(dl); r2.addView(share); body.addView(r2);
        root.removeAllViews(); menuOpen = false; menuOverlay = null; root.addView(shell);
    }
    int[] deviceSize() {
        WallpaperManager wm = WallpaperManager.getInstance(this);
        int w = wm.getDesiredMinimumWidth(), h = wm.getDesiredMinimumHeight();
        if (w <= 0 || h <= 0) {
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            w = dm.widthPixels; h = dm.heightPixels;
        }
        w = Math.max(720, Math.min(1440, w));
        h = Math.max(1280, Math.min(3200, h));
        return new int[]{w, h};
    }
    Bitmap fullArt(Wp w) { int[] d = deviceSize(); return Art.render(w.id, w.c1, w.c2, w.c3, w.pat, d[0], d[1]); }
    void setWallpaper(Wp w, int flags, String where) {
        if (busyAction) { toast("Please wait, previous action is running…"); return; }
        busyAction = true;
        toast("Setting wallpaper…");
        new Thread(() -> {
            try {
                WallpaperManager wm = WallpaperManager.getInstance(this);
                if (Build.VERSION.SDK_INT >= 24) wm.setBitmap(fullArt(w), null, true, flags);
                else wm.setBitmap(fullArt(w));
                runOnUiThread(() -> { busyAction = false; toast("✓ Wallpaper set on " + where); });
            } catch (Exception e) {
                runOnUiThread(() -> { busyAction = false;
                    toast("Could not set wallpaper: " + e.getMessage()); });
            }
        }).start();
    }
    void download(Wp w) {
        if (Build.VERSION.SDK_INT < 29
                && checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                   != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            pendingDownload = w;
            requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, 43);
            return;
        }
        if (downloads().contains(w.id) && galleryHas(w.name.replaceAll("[^A-Za-z0-9]+", "_") + ".jpg")) {
            toast("Already downloaded — see Pictures/MyTheme"); return;
        }
        if (busyAction) { toast("Please wait, previous action is running…"); return; }
        busyAction = true;
        toast("Downloading…");
        new Thread(() -> {
            try {
                saveToGallery(fullArt(w), w.name.replaceAll("[^A-Za-z0-9]+", "_") + ".jpg");
                Set<String> s = downloads(); s.add(w.id);
                p.edit().putStringSet("downloads", s).apply();
                runOnUiThread(() -> { busyAction = false;
                    toast("✓ Saved to Pictures/MyTheme (" + deviceSize()[0] + "×" + deviceSize()[1] + ")"); });
            } catch (Exception e) {
                runOnUiThread(() -> { busyAction = false;
                    toast("Download failed: " + e.getMessage()); });
            }
        }).start();
    }
    boolean galleryHas(String file) {
        try (android.database.Cursor cur = getContentResolver().query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                new String[]{MediaStore.Images.Media._ID},
                MediaStore.Images.Media.DISPLAY_NAME + "=?", new String[]{file}, null)) {
            return cur != null && cur.moveToFirst();
        } catch (Exception e) { return false; }
    }
    void share(Wp w) {
        if (busyAction) { toast("Please wait, previous action is running…"); return; }
        busyAction = true;
        toast("Preparing share…");
        new Thread(() -> {
            try {
                File f = new File(getCacheDir(), w.name.replaceAll("[^A-Za-z0-9]+", "_") + ".jpg");
                try (FileOutputStream os = new FileOutputStream(f)) {
                    fullArt(w).compress(Bitmap.CompressFormat.JPEG, 92, os);
                }
                Uri uri = Uri.parse("content://com.mashrafe.mytheme.fileprovider/cache/" + f.getName());
                Intent i = new Intent(Intent.ACTION_SEND);
                i.setType("image/jpeg"); i.putExtra(Intent.EXTRA_STREAM, uri);
                i.putExtra(Intent.EXTRA_TEXT, w.name + " wallpaper — My Theme");
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                runOnUiThread(() -> { busyAction = false;
                    try { startActivity(Intent.createChooser(i, "Share wallpaper")); }
                    catch (Exception e) { toast("Share failed: " + e.getMessage()); } });
            } catch (Exception e) {
                runOnUiThread(() -> { busyAction = false; toast("Share failed: " + e.getMessage()); });
            }
        }).start();
    }

    // ---------- effects ----------
    void showEffects(String kind) { inSub=true;
        enter("fx:" + kind, () -> showEffects(kind));
        Th t = th();
        LinearLayout shell = col(t.bg); premiumBg(shell,t);
        LinearLayout top = row(); top.setPadding(dp(8), dp(10), dp(8), dp(4));
        Button back = btn("←", t.card, t.text, 17); back.setOnClickListener(v -> onBackPressed());
        top.addView(back);
        top.addView(tv(kind.equals("charging") ? "⚡ Charging Effect" :
            kind.equals("interactive") ? "✨ Tap Preview" : "🔄 Multiple Wallpapers",
            18, t.text, true, Gravity.START));
        shell.addView(top);
        ScrollView sv = new ScrollView(this); LinearLayout body = col(Color.TRANSPARENT); sv.addView(body);
        sv.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1)); shell.addView(sv);
        LinearLayout c = card(t); body.addView(c);
        if (kind.equals("charging")) {
            boolean on = p.getBoolean("chargingFx", false);
            c.addView(tv("⚡", 44, t.accent, true, Gravity.CENTER));
            c.addView(tv(on ? "Charging effect is ON" : "Charging effect is OFF", 16, t.text, true, Gravity.CENTER));
            c.addView(tv("When ON, plugging in the charger shows a real ⚡ charging notification with battery % (updates while My Theme is open; full charge is announced). Phone lockscreen charging animation itself depends on your phone brand.", 12, t.sub, false, Gravity.CENTER));
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(
                    android.Manifest.permission.POST_NOTIFICATIONS)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED)
                c.addView(tv("⚠️ Notification permission is OFF — charging notification will not show. Turn ON to allow it.", 12, t.text, true, Gravity.CENTER));
            Button b = btn(on ? "Turn Off" : "Turn On", t.accent, t.accentText, 14);
            b.setOnClickListener(v -> { setToggle("chargingFx", !on); showEffects(kind); });
            c.addView(b);
        } else if (kind.equals("interactive")) {
            c.addView(tv("Tap any wallpaper to preview it full screen, then set it on Home, Lock or Both. This is not a live/interactive lockscreen — that needs a live-wallpaper service from your phone brand.", 13, t.sub, false, Gravity.CENTER));
            Button b = btn("Browse Wallpapers", t.accent, t.accentText, 14);
            b.setOnClickListener(v -> { homeTab = "Wallpapers"; show("home"); });
            c.addView(b);
        } else {
            boolean on = p.getBoolean("multiWp", false);
            c.addView(tv(on ? "Multiple wallpapers ON" : "Multiple wallpapers OFF", 16, t.text, true, Gravity.CENTER));
            c.addView(tv("When ON, your ❤️ Liked wallpapers rotate automatically every 6 hours (Home + Lock), next one each time. Battery saver may delay it on some phones.", 12, t.sub, false, Gravity.CENTER));
            int likedCount = 0; for (Wp w2 : allWps()) if (isFav(w2)) likedCount++;
            c.addView(tv("❤️ Liked wallpapers: " + likedCount, 13, t.text, true, Gravity.CENTER));
            if (likedCount == 0)
                c.addView(tv("⚠️ Like some wallpapers first — rotation needs Liked wallpapers.", 12, t.text, true, Gravity.CENTER));
            Button toggle = btn(on ? "Turn Off" : "Turn On", t.accent, t.accentText, 14);
            toggle.setOnClickListener(v -> { setToggle("multiWp", !on); showEffects(kind); });
            c.addView(toggle);
            Button rotate = btn("🔄 Rotate Now", t.card, t.text, 14);
            rotate.setOnClickListener(v -> {
                List<Wp> fav = new ArrayList<>();
                for (Wp w : allWps()) if (isFav(w)) fav.add(w);
                if (fav.isEmpty()) { toast("Like some wallpapers first ❤️"); return; }
                int idx = (p.getInt("rotateIdx", 0) + 1) % fav.size();
                p.edit().putInt("rotateIdx", idx)
                    .putLong("rotateNextAt", System.currentTimeMillis() + 6L*60*60*1000).apply();
                updateRotateNext(); Receivers.scheduleRotate(this, true);
                setWallpaper(fav.get(idx), WallpaperManager.FLAG_SYSTEM | WallpaperManager.FLAG_LOCK, "Home + Lock");
            });
            c.addView(rotate);
        }
        root.removeAllViews(); menuOpen = false; menuOverlay = null; root.addView(shell);
    }

    // ---------- Me / Settings ----------
    void pageMe(Th t) {
        LinearLayout c = card(t);
        String name = p.getString("profileName", "");
        String about = p.getString("profileAbout", "");
        String photoUri = p.getString("profilePhoto", "");
        LinearLayout avatarWrap = row(); avatarWrap.setGravity(Gravity.CENTER);
        if (!photoUri.isEmpty()) {
            ImageView avatar = new ImageView(this);
            try {
                // Sampled decode: a full camera photo can lag / run out of memory.
                android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                try (java.io.InputStream in = getContentResolver().openInputStream(Uri.parse(photoUri))) {
                    android.graphics.BitmapFactory.decodeStream(in, null, o);
                }
                o.inSampleSize = 1;
                while (o.outWidth / o.inSampleSize > 512 || o.outHeight / o.inSampleSize > 512)
                    o.inSampleSize *= 2;
                o.inJustDecodeBounds = false;
                try (java.io.InputStream in = getContentResolver().openInputStream(Uri.parse(photoUri))) {
                    avatar.setImageBitmap(android.graphics.BitmapFactory.decodeStream(in, null, o));
                }
            } catch (Exception ignored) {}
            avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
            avatar.setContentDescription("Profile photo");
            avatar.setLayoutParams(new LinearLayout.LayoutParams(dp(86), dp(86)));
            roundClip(avatar, 43); avatar.setElevation(dp(7));
            avatarWrap.addView(avatar);
        } else {
            TextView avatar = tv(name.isEmpty() ? "◉" : name.substring(0,1).toUpperCase(Locale.ROOT),
                38, t.accentText, true, Gravity.CENTER);
            avatar.setBackground(grad(new int[]{mix(t.accent,Color.WHITE,.3f),t.accent,mix(t.accent,Color.BLACK,.3f)},42,2,alpha(Color.WHITE,110)));
            avatar.setLayoutParams(new LinearLayout.LayoutParams(dp(86),dp(86)));
            avatar.setElevation(dp(7)); avatarWrap.addView(avatar);
        }
        c.addView(avatarWrap);
        c.addView(tv(name.isEmpty() ? "Your Profile" : name, 18, t.text, true, Gravity.CENTER));
        c.addView(tv(about.isEmpty()
            ? (name.isEmpty() ? "Tap Edit to add your name and photo" : "Tap Edit to add about you")
            : about, 12, t.sub, false, Gravity.CENTER));
        Button edit = btn("✏️ Edit Profile", t.accent, t.accentText, 13);
        edit.setOnClickListener(v -> showEditProfile(t));
        c.addView(edit); page.addView(c);
        LinearLayout r = row();
        String[][] tiles = {{"🗂️\nMy Resources","resources"},{"❤️\nLiked","liked"},{"⬇\nDownloads","downloads"}};
        for (String[] tile : tiles) {
            Button b = btn(tile[0], t.card, t.text, 13);
            b.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
            b.setOnClickListener(v -> {
                if (tile[1].equals("liked")) {
                    List<Wp> l = new ArrayList<>();
                    for (Wp w : allWps()) if (isFav(w)) l.add(w);
                    showList("❤️ Liked", l);
                } else if (tile[1].equals("downloads")) {
                    List<Wp> l = new ArrayList<>();
                    for (Wp w : allWps()) if (downloads().contains(w.id)) l.add(w);
                    showList("⬇ Downloads", l);
                } else {
                    List<Wp> l = new ArrayList<>();
                    for (Wp w : allWps()) if (isFav(w) || downloads().contains(w.id)) l.add(w);
                    showList("🗂️ My Resources", l);
                }
            });
            r.addView(b);
        }
        page.addView(r);
        menuRow(t, "💾 Backup" + backupRowSuffix(), v -> showBackup());
        menuRow(t, "⚙️ Settings", v -> showSettings());
        menuRow(t, "🌟 সব Feature", v -> showFeatures());
        menuRow(t, "👨‍💻 Developer Info", v -> showDeveloper());
        menuRow(t, "❓ Help & Feedback", v -> showHelp());
    }
    void showEditProfile(Th t) {
        LinearLayout box = col(Color.TRANSPARENT); box.setPadding(dp(8), dp(4), dp(8), dp(4));
        EditText nameE = new EditText(this);
        nameE.setText(p.getString("profileName", "")); nameE.setHint("Your name (max 40 letters)");
        nameE.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(40)});
        nameE.setTextColor(t.text); nameE.setHintTextColor(t.sub); nameE.setTypeface(font());
        box.addView(nameE);
        EditText aboutE = new EditText(this);
        aboutE.setText(p.getString("profileAbout", "")); aboutE.setHint("About you (optional)");
        aboutE.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(120)});
        aboutE.setTextColor(t.text); aboutE.setHintTextColor(t.sub); aboutE.setTypeface(font());
        box.addView(aboutE);
        Button photo = btn("🖼️ Choose Profile Photo (Gallery)", t.card, t.text, 13);
        final AlertDialog[] holder = new AlertDialog[1];
        photo.setOnClickListener(v -> {
            // Save typed name/about first: picking a photo dismisses this
            // dialog and must not lose what was typed.
            p.edit().putString("profileName", nameE.getText().toString().trim())
                .putString("profileAbout", aboutE.getText().toString().trim()).apply();
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.setType("image/*"); i.addCategory(Intent.CATEGORY_OPENABLE);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            try { startActivityForResult(i, 77); }
            catch (Exception e) { toast("No gallery app found"); }
            if (holder[0] != null) holder[0].dismiss();
        });
        box.addView(photo);
        holder[0] = premiumDialog(t, "✏️ Edit Profile", box, "Save", () -> {
            p.edit().putString("profileName", nameE.getText().toString().trim())
                .putString("profileAbout", aboutE.getText().toString().trim()).apply();
            show("me");
        }, "Cancel", null);
    }
    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == 77 && res == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            try { getContentResolver().takePersistableUriPermission(uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception ignored) {}
            p.edit().putString("profilePhoto", uri.toString()).apply();
            toast("✓ Profile photo saved");
            show("me");
        }
        if (req == 78 && res == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            // Google Drive বেছে থাকলে Drive-এর folder-ই হতে হবে: picker-এ
            // ভুল করে ফোনের folder বেছে ফেললে সেটা Drive বলে save হবে না।
            String auth = uri.getAuthority();
            boolean isDrive = "com.google.android.apps.docs.storage".equals(auth)
                || "com.google.android.apps.docs.storage.legacy".equals(auth);
            if ("Google Drive".equals(pendingBackupKind) && !isDrive) {
                toast("⚠️ এটা Google Drive-এর folder না — সেখানে backup রাখা হয়নি");
                chooseBackupFolder();
                return;
            }
            // One-time permission: persist read+write so auto backup
            // never asks again (until the user revokes it).
            try {
                getContentResolver().takePersistableUriPermission(uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                        | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            } catch (Exception e) {
                toast("⚠️ Folder permission পাওয়া যায়নি — আবার চেষ্টা করুন");
                return;
            }
            p.edit().putString("backupFolder", uri.toString())
                .putString("backupKind", isDrive ? "Google Drive"
                    : (pendingBackupKind.isEmpty() ? "File Manager" : pendingBackupKind))
                .putString("backupLastError", "").apply();
            Backup.schedule(this);
            toast("✓ Backup folder set — এখনই প্রথম backup হচ্ছে…");
            refreshBackup(true);
        }
    }
    String pendingBackupKind = "";
    boolean backupBusy = false;

    /** Two folder options through the system folder picker (SAF),
     *  each opening AT the place chosen: File Manager at the phone's
     *  storage, Google Drive straight inside Drive (EXTRA_INITIAL_URI
     *  pointing at Drive's own root). Permission is asked once. */
    void chooseBackupFolder() {
        Th t = th();
        LinearLayout box = col(Color.TRANSPARENT);
        box.addView(tv("কোথায় backup রাখবেন? একবার folder বেছে দিলেই হবে — প্রতিদিন রাত ৯টায় (Dhaka) নিজে নিজে backup হবে, app বন্ধ থাকলেও। Permission বারবার চাইবে না।",
            13, t.sub, false, Gravity.START));
        final AlertDialog[] holder = new AlertDialog[1];
        Button fm = btn("📁 File Manager (ফোনের folder)", t.accent, t.accentText, 13);
        fm.setOnClickListener(v -> { if (holder[0] != null) holder[0].dismiss(); launchBackupPicker("File Manager"); });
        box.addView(fm);
        Button gd = btn("☁️ Google Drive", t.card, t.text, 13);
        gd.setOnClickListener(v -> { if (holder[0] != null) holder[0].dismiss(); launchBackupPicker("Google Drive"); });
        box.addView(gd);
        box.addView(tv("Google Drive চাপলেই সরাসরি Drive খুলবে — সেখান থেকে folder বেছে দিন।",
            12, t.sub, false, Gravity.START));
        holder[0] = premiumDialog(t, "💾 Backup Folder", box, null, null, "Cancel", null);
    }
    void launchBackupPicker(String kind) {
        pendingBackupKind = kind;
        if ("Google Drive".equals(kind)) {
            // Resolve Drive's real root first (off the UI thread), so
            // the picker opens inside Drive itself — never back at the
            // phone's File Manager / last-used folder.
            toast("☁️ Google Drive খোলা হচ্ছে…");
            new Thread(() -> {
                Uri initial = driveInitialUri();
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (initial == null) {
                        Th t = th();
                        premiumDialog(t, "☁️ Google Drive পাওয়া যায়নি",
                            tv("এই ফোনে Google Drive app চালু অবস্থায় পাওয়া যায়নি, তাই Drive-এর folder বাছা যাচ্ছে না।\n\nGoogle Drive app install করে নিজের account দিয়ে sign in করুন, তারপর আবার চেষ্টা করুন। অথবা File Manager-এ backup রাখুন।",
                                14, t.text, false, Gravity.START),
                            "📁 File Manager", () -> launchBackupPicker("File Manager"),
                            "Cancel", null);
                    } else startBackupPicker(initial);
                });
            }).start();
            return;
        }
        startBackupPicker(DocumentsContract.buildDocumentUri(
            "com.android.externalstorage.documents", "primary:Download"));
    }
    void startBackupPicker(Uri initial) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
            | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        if (initial != null)
            i.putExtra(DocumentsContract.EXTRA_INITIAL_URI, initial);
        try { startActivityForResult(i, 78); }
        catch (Exception e) { toast("Folder picker খোলা যায়নি"); }
    }
    /** Drive's root document URI, or null when no Drive documents
     *  provider exists on this phone. Asks the provider for its real
     *  root document id (per-account), falling back to Drive's known
     *  "root" document id. */
    Uri driveInitialUri() {
        String[] authorities = {
            "com.google.android.apps.docs.storage",
            "com.google.android.apps.docs.storage.legacy"};
        for (String auth : authorities) {
            try {
                if (getPackageManager().resolveContentProvider(auth, 0) == null)
                    continue;
            } catch (Exception e) { continue; }
            try (android.database.Cursor c = getContentResolver().query(
                    DocumentsContract.buildRootsUri(auth),
                    new String[]{DocumentsContract.Root.COLUMN_DOCUMENT_ID},
                    null, null, null)) {
                if (c != null && c.moveToFirst()) {
                    String docId = c.getString(0);
                    if (docId != null && !docId.isEmpty())
                        return DocumentsContract.buildDocumentUri(auth, docId);
                }
            } catch (Exception ignored) {}
            return DocumentsContract.buildDocumentUri(auth, "root");
        }
        return null;
    }
    /** Refresh = re-check folder/permission and back up right now. */
    void refreshBackup(boolean goToPage) {
        if (backupBusy) { toast("Backup চলছে…"); return; }
        if (!Backup.hasFolder(this)) { chooseBackupFolder(); return; }
        backupBusy = true;
        new Thread(() -> {
            String err = Backup.runBackup(this);
            runOnUiThread(() -> {
                backupBusy = false;
                if (isFinishing() || isDestroyed()) return;
                toast(err.isEmpty() ? "✓ Backup হয়েছে" : "⚠️ " + err);
                if (goToPage) { restoring = true; try { showBackup(); } finally { restoring = false; } }
            });
        }).start();
    }
    void restoreBackup() {
        if (backupBusy) { toast("Backup চলছে…"); return; }
        if (!Backup.hasFolder(this)) { chooseBackupFolder(); return; }
        backupBusy = true;
        new Thread(() -> {
            try {
                String text = Backup.readBackupText(this);
                org.json.JSONObject data = Backup.validate(text);
                long at = new org.json.JSONObject(text).optLong("exportedAt", 0);
                int favs = Backup.readSet(data, "favs").size();
                int dls = Backup.readSet(data, "downloads").size();
                runOnUiThread(() -> {
                    backupBusy = false;
                    if (isFinishing() || isDestroyed()) return;
                    Th t = th();
                    TextView body = tv("Backup-এর তারিখ: " + Backup.fmtTime(at)
                        + "\nLiked: " + favs + "টি • Downloads: " + dls
                        + "টি\nSettings ও profile-ও ফিরে আসবে।\n\nবর্তমান Liked, downloads list ও settings backup দিয়ে বদলে যাবে। Restore করবেন?",
                        14, t.text, false, Gravity.START);
                    premiumDialog(t, "↩️ Restore Backup?", body, "Yes, Restore", () -> {
                        try {
                            Backup.apply(this, data);
                            updateRotateNext(); armToggles(); setToggleSideEffects();
                            toast("✓ Restore হয়েছে");
                            restoring = true; try { showBackup(); } finally { restoring = false; }
                        } catch (Exception e) {
                            toast("⚠️ Restore হয়নি: " + e.getMessage());
                        }
                    }, "No", null);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    backupBusy = false;
                    if (!isFinishing() && !isDestroyed())
                        toast("⚠️ " + (e.getMessage() == null ? "Restore হয়নি" : e.getMessage()));
                });
            }
        }).start();
    }
    /** After a restore, make restored toggles take effect at once. */
    void setToggleSideEffects() {
        Receivers.scheduleRotate(this, true);
        Receivers.scheduleUpdateCheck(this, true);
        if (!p.getBoolean("chargingFx", false)) {
            android.app.NotificationManager nm = (android.app.NotificationManager)
                getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(7001);
        }
    }
    void showBackup() { inSub=true;
        enter("sub:backup", () -> showBackup());
        Th t = th(); subShell(t, "💾 Backup");
        LinearLayout c = card(t);
        c.addView(tv("Auto Backup", 16, t.text, true, Gravity.START));
        c.addView(tv("Liked, downloads list, settings ও profile — প্রতিদিন রাত ৯টায় (Asia/Dhaka) নিজে নিজে backup হবে, app বন্ধ থাকলেও। কোনো notification আসবে না।",
            13, t.sub, false, Gravity.START));
        if (!Backup.hasFolder(this)) {
            c.addView(tv("⚠️ এখনো backup folder বেছে নেওয়া হয়নি।", 13, t.text, true, Gravity.START));
            Button fm = btn("📁 File Manager থেকে folder বাছুন", t.accent, t.accentText, 13);
            fm.setOnClickListener(v -> launchBackupPicker("File Manager"));
            c.addView(fm);
            Button gd = btn("☁️ Google Drive থেকে folder বাছুন", t.card, t.text, 13);
            gd.setOnClickListener(v -> launchBackupPicker("Google Drive"));
            c.addView(gd);
        } else {
            String kind = Backup.folderKind(this);
            String name = Backup.folderName(this);
            c.addView(tv("Folder: " + (kind.isEmpty() ? "" : kind + " • ")
                + (name.isEmpty() ? "বেছে নেওয়া folder" : name), 13, t.text, true, Gravity.START));
            if (!Backup.permissionOk(this))
                c.addView(tv("⚠️ Folder permission হারিয়ে গেছে! Auto backup হচ্ছে না। নিচে Change Folder চেপে folder আবার বেছে দিন।",
                    13, t.text, true, Gravity.START));
            else
                c.addView(tv("✓ Permission ঠিক আছে — বারবার চাইবে না।", 12, t.sub, false, Gravity.START));
            c.addView(tv("শেষ backup: " + Backup.fmtTime(Backup.lastBackup(this)),
                14, t.text, true, Gravity.START));
            String err = Backup.lastError(this);
            if (!err.isEmpty())
                c.addView(tv("⚠️ শেষ চেষ্টায় সমস্যা: " + err, 12, t.text, true, Gravity.START));
            c.addView(tv("পরের auto backup: আজ/কাল রাত ৯:০০টা (Dhaka)। ফোন বন্ধ থাকলে চালু হওয়ার পর নিজে ধরে নেবে।",
                12, t.sub, false, Gravity.START));
            Button refresh = btn("🔄 Refresh (এখনই backup)", t.accent, t.accentText, 13);
            refresh.setOnClickListener(v -> refreshBackup(true));
            c.addView(refresh);
            Button restore = btn("↩️ Restore (backup ফিরিয়ে আনুন)", t.card, t.text, 13);
            restore.setOnClickListener(v -> restoreBackup());
            c.addView(restore);
            Button change = btn("📁 Change Folder", t.card, t.text, 13);
            change.setOnClickListener(v -> chooseBackupFolder());
            c.addView(change);
        }
        page.addView(c);
        LinearLayout note = card(t);
        note.addView(tv("কী কী backup হয়?", 14, t.text, true, Gravity.START));
        note.addView(tv("❤️ Liked wallpapers, ⬇ downloads list, appearance/theme/font, সব toggle settings, profile নাম ও about। Download করা ছবি Gallery-তেই থাকে। Backup file নষ্ট হলে restore কিছুই বদলাবে না (checksum যাচাই হয়)।",
            12, t.sub, false, Gravity.START));
        page.addView(note);
    }
    void menuRow(Th t, String label, View.OnClickListener click) {
        LinearLayout c = card(t);
        LinearLayout r = row();
        TextView l = tv(label, 15, t.text, true, Gravity.START);
        l.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1)); r.addView(l);
        r.addView(tv("›", 18, t.sub, true, Gravity.CENTER));
        c.addView(r); c.setOnClickListener(click); page.addView(c);
    }
    LinearLayout subShell(Th t, String title) {
        LinearLayout shell = col(t.bg); premiumBg(shell,t);
        LinearLayout top = row(); top.setPadding(dp(8), dp(10), dp(8), dp(4));
        Button back = btn("←", t.card, t.text, 17);
        back.setContentDescription("Back"); back.setMinWidth(dp(48));
        back.setOnClickListener(v -> onBackPressed());
        top.addView(back); top.addView(tv(title, 19, t.text, true, Gravity.START));
        shell.addView(top);
        ScrollView sv = new ScrollView(this); page = col(Color.TRANSPARENT); sv.addView(page);
        sv.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1)); shell.addView(sv);
        root.removeAllViews(); menuOpen = false; menuOverlay = null; root.addView(shell);
        restoreScroll(sv, curKey);
        return page;
    }
    /** App-styled dialog (not plain system look). */
    AlertDialog premiumDialog(Th t, String title, View body, String okText,
                              Runnable onOk, String cancelText, Runnable onCancel) {
        LinearLayout box = col(Color.TRANSPARENT); box.setPadding(dp(14), dp(12), dp(14), dp(12));
        box.setBackground(grad(new int[]{mix(t.card,Color.WHITE,.10f),t.card},22,1,alpha(t.accent,90)));
        box.addView(tv(title, 18, t.text, true, Gravity.START));
        ScrollView sv = new ScrollView(this); sv.addView(body);
        sv.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        box.addView(sv);
        LinearLayout r = row(); r.setGravity(Gravity.END);
        AlertDialog dlg = new AlertDialog.Builder(this).setView(box).create();
        // Cancel / OK side by side, equal width.
        if (cancelText != null) {
            Button cancel = btn(cancelText, t.card, t.text, 13);
            cancel.setOnClickListener(v -> { dlg.dismiss(); if (onCancel != null) onCancel.run(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            lp.setMargins(dp(4), dp(6), dp(4), 0); cancel.setLayoutParams(lp);
            r.addView(cancel);
        }
        if (okText != null) {
            Button ok = btn(okText, t.accent, t.accentText, 13);
            ok.setOnClickListener(v -> { dlg.dismiss(); if (onOk != null) onOk.run(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            lp.setMargins(dp(4), dp(6), dp(4), 0); ok.setLayoutParams(lp);
            r.addView(ok);
        }
        box.addView(r);
        if (dlg.getWindow() != null)
            dlg.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        dlg.show();
        if (dlg.getWindow() != null) {
            int w = (int)(getResources().getDisplayMetrics().widthPixels * 0.92);
            dlg.getWindow().setLayout(w, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        // Long text (privacy / changelog) must scroll inside the dialog,
        // never push the buttons off the screen.
        final int cap = (int)(getResources().getDisplayMetrics().heightPixels * 0.55);
        sv.post(() -> {
            if (sv.getHeight() > cap) {
                sv.setLayoutParams(new LinearLayout.LayoutParams(-1, cap));
                sv.requestLayout();
            }
        });
        return dlg;
    }
    String fmtSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024*1024) return (bytes/1024) + " KB";
        return String.format(Locale.ROOT, "%.1f MB", bytes/1024.0/1024.0);
    }
    void toggleRow(Th t, String label, String key, boolean def) {
        LinearLayout c = card(t); LinearLayout r = row();
        TextView l = tv(label, 14, t.text, true, Gravity.START);
        l.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1)); r.addView(l);
        boolean on = p.getBoolean(key, def);
        Button b = btn(on ? "ON" : "OFF", on ? t.accent : t.card, on ? t.accentText : t.sub, 12);
        b.setOnClickListener(v -> { saveScroll(); setToggle(key, !on);
            restoring = true; try { showSettings(); } finally { restoring = false; } });
        r.addView(b); c.addView(r); page.addView(c);
    }
    void setToggle(String key, boolean on) {
        p.edit().putBoolean(key, on).apply();
        if (key.equals("chargingFx")) {
            if (on && Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                       != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 42);
            }
            // Immediate feedback: show now if already plugged in; turning
            // OFF must remove the ongoing notification at once.
            if (on) new Receivers.Charging().onReceive(this,
                new Intent(Intent.ACTION_POWER_CONNECTED));
            else {
                android.app.NotificationManager nm = (android.app.NotificationManager)
                    getSystemService(NOTIFICATION_SERVICE);
                if (nm != null) nm.cancel(7001);
            }
        }
        if (key.equals("multiWp")) {
            updateRotateNext(); Receivers.scheduleRotate(this);
            if (on) {
                int liked = 0; for (Wp w : allWps()) if (isFav(w)) liked++;
                if (liked == 0) toast("⚠️ Like some wallpapers first, otherwise rotation has nothing to show");
            }
        }
        if (key.equals("autoUpdate")) {
            Receivers.scheduleUpdateCheck(this, true);
            if (on) {
                // Notification needs permission on Android 13+;
                // ask now (once) and check immediately either way.
                updateShownVersion = "";
                if (!askNotificationPermissionOnce()) checkUpdate(false);
            } else {
                android.app.NotificationManager nm = (android.app.NotificationManager)
                    getSystemService(NOTIFICATION_SERVICE);
                if (nm != null) nm.cancel(7002);
            }
        }
    }
    String backupRowSuffix() {
        if (!Backup.hasFolder(this)) return "  •  folder বাছুন";
        if (!Backup.permissionOk(this)) return "  •  ⚠️ permission হারিয়েছে";
        long at = Backup.lastBackup(this);
        return at > 0 ? "  •  শেষ: " + Backup.fmtTime(at) : "  •  এখনো হয়নি";
    }
    void showSettings() { inSub=true;
        enter("sub:settings", () -> showSettings());
        Th t = th(); subShell(t, "⚙️ Settings");
        LinearLayout c = card(t);
        c.addView(tv("Appearance", 15, t.text, true, Gravity.START));
        String[] modes = {"Dark","Mid","Light","System"};
        for (int i = 0; i < modes.length; i += 2) {
            LinearLayout r = row();
            for (int j = i; j < Math.min(i+2, modes.length); j++) {
                final String m = modes[j];
                Button b = btn(m, p.getString("mode","Dark").equals(m) ? t.accent : t.card,
                    p.getString("mode","Dark").equals(m) ? t.accentText : t.text, 13);
                b.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
                b.setOnClickListener(v -> { saveScroll();
                    p.edit().putString("mode", m).apply();
                    restoring = true; try { showSettings(); } finally { restoring = false; } });
                r.addView(b);
            }
            c.addView(r);
        }
        page.addView(c);
        toggleRow(t, "Auto update app", "autoUpdate", true);
        if (p.getBoolean("autoUpdate", true) && Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                   != android.content.pm.PackageManager.PERMISSION_GRANTED)
            page.addView(tv("⚠️ Notification permission is OFF — update notification will not show (popup on open still works).", 12, t.text, true, Gravity.CENTER));
        toggleRow(t, "⚡ Charging effect", "chargingFx", false);
        if (p.getBoolean("chargingFx", false) && Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                   != android.content.pm.PackageManager.PERMISSION_GRANTED)
            page.addView(tv("⚠️ Notification permission is OFF — charging notification will not show.", 12, t.text, true, Gravity.CENTER));
        toggleRow(t, "🔄 Multiple wallpapers", "multiWp", false);
        if (p.getBoolean("multiWp", false)) {
            int liked = 0; for (Wp w : allWps()) if (isFav(w)) liked++;
            if (liked == 0)
                page.addView(tv("⚠️ No Liked wallpapers yet — rotation has nothing to show. Like some wallpapers first.", 12, t.text, true, Gravity.CENTER));
        }
        menuRow(t, "💾 Backup" + backupRowSuffix(), v -> showBackup());
        menuRow(t, "🔄 Refresh Catalog (new wallpapers)", v -> { toast("Checking catalog…"); fetchCatalog(true); });
        menuRow(t, "⬆ Check for Updates  •  v" + VERSION, v -> checkUpdate(true));
        long cache = 0; File[] files = getCacheDir().listFiles();
        if (files != null) for (File f : files) cache += f.length();
        if (catalogFile().isFile()) cache += catalogFile().length();
        menuRow(t, "🧹 Clear Cache  •  " + fmtSize(cache), v -> {
            File[] fs = getCacheDir().listFiles();
            if (fs != null) for (File f : fs) f.delete();
            catalogFile().delete();
            p.edit().remove("catalog").apply();
            remoteWps = new ArrayList<>(); remoteThemes = new ArrayList<>(); remoteFonts = new ArrayList<>();
            ART_CACHE.evictAll();
            toast("Cache cleared (catalog will reload from internet)"); showSettings();
        });
        menuRow(t, "🔒 Privacy", v -> dialog("Privacy",
            "My Theme works on your phone. Liked wallpapers, downloads list, profile name/photo and settings stay on this device — unless you choose a backup folder, where your backup file is saved (File Manager or your Google Drive).\n\nInternet is used only for: online catalog (new wallpapers/themes/fonts), app update check/download.\n\nShare sends the wallpaper image you choose. Bug report opens your email app — nothing is sent until you tap Send.\n\nCharging effect shows a notification; multiple wallpapers uses a 6-hour alarm (battery saver may delay it). No account, no tracking."));
        menuRow(t, "ℹ️ About My Theme", v -> dialog("About My Theme",
            "Version " + VERSION + "\n" + allWps().size() + " wallpapers, " + allThemes().size()
            + " themes, " + allFonts().size() + " fonts — mostly dark, easy on the eyes.\nNew items arrive through the online catalog, no app update needed.\nDesigned & developed by Md. Mashrafe Fardoush."));
    }
    @Override public void onBackPressed() {
        if (!splashDone) { finishSplash(); return; }
        if (menuOpen) { closeMenu(); return; }
        saveScroll();
        if (!backStack.isEmpty()) {
            NavEntry prev = backStack.pop();
            restoring = true;
            try { prev.open.run(); } finally { restoring = false; }
        } else if (curKey != null && !curKey.startsWith("tab:home:")) {
            restoring = true;
            try { homeTab = "Recommended"; show("home"); } finally { restoring = false; }
        } else super.onBackPressed();
    }
    void dialog(String title, String msg) {
        Th t = th();
        TextView body = tv(msg, 14, t.text, false, Gravity.START);
        premiumDialog(t, title, body, "OK", null, null, null);
    }
    void showHelp() { inSub=true;
        enter("sub:help", () -> showHelp());
        Th t = th(); subShell(t, "❓ Help & Feedback");
        LinearLayout c = card(t);
        c.addView(tv("How to set a wallpaper", 15, t.text, true, Gravity.START));
        c.addView(tv("Open any wallpaper → Set Home, Set Lock or Set Both.", 13, t.sub, false, Gravity.START));
        c.addView(tv("New wallpapers without update", 15, t.text, true, Gravity.START));
        c.addView(tv("Tap 🔄 at the top. New wallpapers, themes and fonts come from the online catalog.", 13, t.sub, false, Gravity.START));
        c.addView(tv("Theme / font not changing whole phone?", 15, t.text, true, Gravity.START));
        c.addView(tv("Android does not let any app recolour the whole phone or change the system font. Theme applies inside My Theme + as matching wallpaper. Font applies inside My Theme; use Fonts → Open Phone Font / Display Settings for your phone's own font options.", 13, t.sub, false, Gravity.START));
        c.addView(tv("Download where?", 15, t.text, true, Gravity.START));
        c.addView(tv("Pictures/MyTheme in your Gallery. Font download saves a preview image, not a font file.", 13, t.sub, false, Gravity.START));
        c.addView(tv("Rotation / charging not working?", 15, t.text, true, Gravity.START));
        c.addView(tv("Rotation needs ❤️ Liked wallpapers and runs every 6 hours; battery saver may delay it. Charging notification needs notification permission.", 13, t.sub, false, Gravity.START));
        c.addView(tv("Backup কীভাবে কাজ করে?", 15, t.text, true, Gravity.START));
        c.addView(tv("Me → Backup থেকে File Manager বা Google Drive-এর folder একবার বেছে দিন। প্রতিদিন রাত ৯টায় (Dhaka) নিজে backup হবে, app বন্ধ থাকলেও। Refresh = এখনই backup, Restore = backup ফিরিয়ে আনা (Yes/No জিজ্ঞেস করবে), Change Folder = folder বদলানো।", 13, t.sub, false, Gravity.START));
        Button bug = btn("🐞 Report a Bug", t.accent, t.accentText, 13);
        bug.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:whyitworks.science@gmail.com"));
            i.putExtra(Intent.EXTRA_SUBJECT, "My Theme Bug Report v" + VERSION);
            i.putExtra(Intent.EXTRA_TEXT, "Problem:\n\nApp: My Theme v" + VERSION
                + "\nPhone model: " + Build.MANUFACTURER + " " + Build.MODEL
                + "\nAndroid version: " + Build.VERSION.RELEASE
                + " (API " + Build.VERSION.SDK_INT + ")\n");
            try { startActivity(i); } catch (Exception e) { toast("No email app found"); }
        });
        c.addView(bug); page.addView(c);
    }
    void showFeatures() { inSub=true;
        enter("sub:features", () -> showFeatures());
        Th t = th(); subShell(t, "🌟 সব Feature");
        String[] feats = {
            "🖼️ " + allWps().size() + " wallpapers, mostly dark",
            "🏠 Set Home / 🔒 Lock / ✦ Both wallpaper",
            "⬇ Download to Pictures/MyTheme", "↗ Share wallpaper", "❤️ Liked / favourites",
            "🎨 " + allThemes().size() + " themes — apply in app + matching phone wallpaper",
            "🔤 " + allFonts().size() + " fonts — preview in own font, apply in app, phone settings shortcut",
            "🔍 Search wallpaper, theme, font, category",
            "▦ Category: Lockscreen, Content, Style, Effects",
            "✦ Collections: Picks For You, Travel, Dark",
            "🔄 Multiple wallpapers auto-rotate every 6 hours from Liked",
            "⚡ Charging notification with battery %",
            "🌐 Online catalog — new items without app update",
            "🌙 Dark / Mid / Light / System appearance",
            "☰ Menu bar with every feature",
            "⬆ In-app update popup, download & install",
            "👨‍💻 Developer Info with other apps",
            "◉ Profile with photo, name and about",
            "🗂️ My Resources — your liked + downloaded items",
            "⚙️ Settings: appearance, auto update, charging, rotation, catalog refresh, cache, privacy, about",
            "❓ Help & Feedback with bug report",
            "💾 Auto backup প্রতিদিন রাত ৯টায় (File Manager / Google Drive), Refresh ও Restore",
            "⬅️ Back goes to previous page, only Home exits",
        };
        LinearLayout c = card(t);
        for (String f : feats) c.addView(tv(f, 13, t.text, false, Gravity.START));
        page.addView(c);
    }
    void closeMenu() {
        if (menuOverlay != null) root.removeView(menuOverlay);
        menuOverlay = null; menuOpen = false;
    }
    void showMenu() {
        if (menuOpen) { closeMenu(); return; }
        Th t = th();
        menuOpen = true;
        FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(0x99000000);
        overlay.setOnClickListener(v -> closeMenu());
        // Drawer panel: dark emerald/gold glass, rounded, grouped icon tiles.
        LinearLayout drawer = col(Color.TRANSPARENT);
        boolean lightBg = Color.red(t.bg)+Color.green(t.bg)+Color.blue(t.bg) > 520;
        drawer.setBackground(grad(lightBg
            ? new int[]{0xFFFFFFFF, 0xFFF2F7F3, mix(t.bg, t.accent, .10f)}
            : new int[]{mix(t.bg, Color.BLACK, .35f), t.bg, mix(t.bg, t.accent, .18f)},
            26, 1, alpha(t.accent, 110)));
        drawer.setElevation(dp(16));
        drawer.setPadding(dp(16), dp(18), dp(16), dp(18));
        drawer.setOnClickListener(v -> {});
        int drawerW = Math.min(dp(330),
            (int)(getResources().getDisplayMetrics().widthPixels * 0.84));
        FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(drawerW, -1);
        dlp.gravity = Gravity.START;
        dlp.setMargins(dp(10), dp(10), 0, dp(10));
        overlay.addView(drawer, dlp);
        // Header: real logo + name + version + close
        LinearLayout head = row();
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        logo.setContentDescription("My Theme logo");
        logo.setLayoutParams(new LinearLayout.LayoutParams(dp(54), dp(54)));
        roundClip(logo, 15); head.addView(logo);
        LinearLayout headText = col(Color.TRANSPARENT);
        LinearLayout.LayoutParams htp = new LinearLayout.LayoutParams(0, -2, 1);
        htp.setMarginStart(dp(12)); headText.setLayoutParams(htp);
        headText.addView(tv("My Theme", 20, t.text, true, Gravity.START));
        headText.addView(tv("Wallpapers • Themes • Fonts\nVersion " + VERSION, 11, t.sub, false, Gravity.START));
        head.addView(headText);
        Button close = btn("✕", t.card, t.text, 15);
        close.setContentDescription("Close menu"); close.setMinWidth(dp(48));
        close.setOnClickListener(v -> closeMenu());
        head.addView(close);
        drawer.addView(head);
        View goldLine = new View(this);
        goldLine.setBackground(grad(new int[]{t.accent, mix(t.accent, Color.WHITE, .4f)}, 3, 0, 0));
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(-1, dp(3));
        glp.setMargins(0, dp(14), 0, dp(8)); goldLine.setLayoutParams(glp);
        drawer.addView(goldLine);
        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout list = col(Color.TRANSPARENT);
        sv.addView(list); drawer.addView(sv);
        // {section, icon, label, actionIndex}
        String[][] rows = {
            {"Browse","⌂","Home","0"},{"Browse","🖼️","Wallpapers","1"},
            {"Browse","🎨","Themes","2"},{"Browse","🔤","Fonts","3"},
            {"Browse","▦","Category","4"},{"Browse","✦","Collections","5"},
            {"Library","❤️","Liked","6"},{"Library","⬇","Downloads","7"},
            {"Library","🗂️","My Resources","13"},
            {"Effects","⚡","Charging Effect","8"},{"Effects","🔄","Multiple Wallpapers","9"},
            {"App","💾","Backup","15"},{"App","🌟","সব Feature","10"},{"App","⚙️","Settings","11"},
            {"App","👨‍💻","Developer Info","12"},{"App","❓","Help & Feedback","14"},
        };
        String lastSection = "";
        for (String[] rowDef : rows) {
            if (!rowDef[0].equals(lastSection)) {
                lastSection = rowDef[0];
                TextView sec = tv(lastSection.toUpperCase(Locale.ROOT), 11, t.accent, true, Gravity.START);
                sec.setPadding(dp(6), dp(14), dp(6), dp(4));
                list.addView(sec);
            }
            final int idx = Integer.parseInt(rowDef[3]);
            LinearLayout item = row();
            item.setBackground(grad(new int[]{alpha(mix(t.card,Color.WHITE,.10f),238),
                alpha(t.card,228)}, 17, 1, alpha(t.accent, 55)));
            item.setElevation(dp(3));
            item.setPadding(dp(10), dp(8), dp(10), dp(8));
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(-1, -2);
            ilp.setMargins(0, dp(4), 0, dp(4)); item.setLayoutParams(ilp);
            TextView icon = tv(rowDef[1], 17, t.accentText, true, Gravity.CENTER);
            icon.setBackground(grad(new int[]{mix(t.accent,Color.WHITE,.25f), t.accent}, 13, 1, alpha(Color.WHITE,70)));
            icon.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
            item.addView(icon);
            TextView label = tv(rowDef[2], 15, t.text, true, Gravity.START);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0, -2, 1);
            llp.setMarginStart(dp(12)); label.setLayoutParams(llp);
            item.addView(label);
            item.addView(tv("›", 18, t.sub, true, Gravity.CENTER));
            item.setContentDescription(rowDef[2]);
            item.setOnClickListener(v -> {
                closeMenu();
                switch (idx) {
                    case 0: show("home"); break;
                    case 1: homeTab = "Wallpapers"; query = ""; show("home"); break;
                    case 2: homeTab = "Themes"; query = ""; show("home"); break;
                    case 3: homeTab = "Fonts"; query = ""; show("home"); break;
                    case 4: show("category"); break;
                    case 5: show("collections"); break;
                    case 6: { List<Wp> l = new ArrayList<>();
                        for (Wp w : allWps()) if (isFav(w)) l.add(w); showList("❤️ Liked", l); break; }
                    case 7: { List<Wp> l = new ArrayList<>();
                        for (Wp w : allWps()) if (downloads().contains(w.id)) l.add(w); showList("⬇ Downloads", l); break; }
                    case 13: { List<Wp> l = new ArrayList<>();
                        for (Wp w : allWps()) if (isFav(w) || downloads().contains(w.id)) l.add(w);
                        showList("🗂️ My Resources", l); break; }
                    case 8: showEffects("charging"); break;
                    case 9: showEffects("multiple"); break;
                    case 10: showFeatures(); break;
                    case 11: showSettings(); break;
                    case 14: showHelp(); break;
                    case 15: showBackup(); break;
                    default: showDeveloper();
                }
            });
            list.addView(item);
        }
        TextView foot = tv(allWps().size() + " wallpapers • " + allThemes().size()
            + " themes • " + allFonts().size() + " fonts",
            11, t.sub, false, Gravity.CENTER);
        foot.setPadding(0, dp(14), 0, 0);
        drawer.addView(foot);
        menuOverlay = overlay;
        root.addView(overlay, new FrameLayout.LayoutParams(-1, -1));
        drawer.setTranslationX(-drawerW);
        drawer.animate().translationX(0).setDuration(220).start();
    }
    void showDeveloper() { inSub=true;
        enter("sub:developer", () -> showDeveloper());
        Th t = th(); subShell(t, "👨‍💻 Developer Info");
        LinearLayout c = card(t);
        ImageView photo = new ImageView(this);
        photo.setImageResource(R.drawable.dev_photo);
        photo.setScaleType(ImageView.ScaleType.CENTER_CROP); roundClip(photo,55); photo.setElevation(dp(7));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(dp(110), dp(110));
        plp.gravity = Gravity.CENTER_HORIZONTAL; photo.setLayoutParams(plp);
        c.addView(photo);
        c.addView(tv("DESIGNED & DEVELOPED BY", 11, t.sub, true, Gravity.CENTER));
        c.addView(tv("Md. Mashrafe Fardoush", 19, t.text, true, Gravity.CENTER));
        c.addView(tv("My Theme • Version " + VERSION + " • Android\n© 2026", 12, t.sub, false, Gravity.CENTER));
        page.addView(c);
        page.addView(tv("More Apps", 16, t.text, true, Gravity.START));
        String[][] apps = {
            {"1","My Strength Builder","You are stronger than the urge.","https://github.com/Mashrafe0274/my-strength-builder-updates/releases/latest/download/My-Strength-Builder.apk","Open Now"},
            {"2","My Step Counter","Walk daily, stay healthy.","https://github.com/Mashrafe0274/MyStepCounter/releases/latest/download/MyStepCounter.apk","Open Now"},
            {"3","My Expense","Track easily, spend wisely.","https://github.com/Mashrafe0274/MyExpense/releases/latest/download/MyExpense.apk","Open Now"},
            {"4","My Social Tracker","All your social followers in one place.","https://github.com/Mashrafe0274/MySocialTracker/releases/latest/download/MySocialTracker.apk","Open Now"},
            {"5","My Gaming App","Play, win, level up.","https://github.com/Mashrafe0274/MyGamingApp/releases/latest/download/MyGamingApp.apk","Play Now"},
            {"6","My GK Master","Grow knowledge, be a Master.","https://github.com/Mashrafe0274/MyGKMaster/releases/latest/download/MyGKMaster.apk","Open Now"},
            {"7","My Weather App","Weather, alerts and disasters.","https://github.com/Mashrafe0274/MyWeatherApp/releases/latest/download/MyWeatherApp.apk","Open Now"},
            {"8","My Calculator Pro","Fast, exact, professional.","https://github.com/Mashrafe0274/MyCalculatorPro/releases/latest/download/MyCalculatorPro.apk","Open Now"},
            {"10","My Ramadan","Ramadan, prayer & peace.","https://github.com/Mashrafe0274/MyRamadan/releases/latest/download/MyRamadan.apk","Open Now"},
        };
        int[] logos = {R.drawable.promo_strength_builder, R.drawable.promo_step_counter,
            R.drawable.promo_expense, R.drawable.promo_social_tracker, R.drawable.promo_gaming_app,
            R.drawable.promo_gk_master, R.drawable.promo_weather_app, R.drawable.promo_calculator_pro,
            R.drawable.promo_ramadan};
        for (int i = 0; i < apps.length; i++) {
            String[] a = apps[i];
            LinearLayout ac = card(t); LinearLayout r = row();
            // Actual app logo, prominent; serial is only a small corner badge.
            FrameLayout logoBox = new FrameLayout(this);
            ImageView logo = new ImageView(this);
            logo.setImageResource(logos[i]);
            logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            logo.setContentDescription(a[1] + " logo");
            roundClip(logo, 14); logo.setElevation(dp(3));
            FrameLayout.LayoutParams logoLp = new FrameLayout.LayoutParams(dp(56), dp(56));
            logoLp.gravity = Gravity.TOP | Gravity.START;
            logoBox.addView(logo, logoLp);
            TextView badge = tv(a[0], 10, t.accentText, true, Gravity.CENTER);
            badge.setBackground(grad(new int[]{mix(t.accent,Color.WHITE,.25f),t.accent},10,1,alpha(Color.WHITE,80)));
            badge.setPadding(0, 0, 0, 0); badge.setElevation(dp(5));
            FrameLayout.LayoutParams badgeLp = new FrameLayout.LayoutParams(dp(18), dp(18));
            badgeLp.gravity = Gravity.BOTTOM | Gravity.END;
            logoBox.addView(badge, badgeLp);
            logoBox.setLayoutParams(new LinearLayout.LayoutParams(dp(62), dp(62)));
            r.addView(logoBox);
            LinearLayout mid = col(Color.TRANSPARENT);
            LinearLayout.LayoutParams midLp = new LinearLayout.LayoutParams(0, -2, 1);
            midLp.setMarginStart(dp(10)); mid.setLayoutParams(midLp);
            mid.addView(tv(a[1], 14, t.text, true, Gravity.START));
            TextView tag = tv(a[2], 11, t.sub, false, Gravity.START);
            tag.setMaxLines(2); tag.setEllipsize(android.text.TextUtils.TruncateAt.END);
            mid.addView(tag);
            r.addView(mid);
            Button open = btn(a[4], a[4].equals("Play Now") ? t.accent : t.card,
                a[4].equals("Play Now") ? t.accentText : t.text, 12);
            View.OnClickListener openLink = v -> {
                try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(a[3]))); }
                catch (Exception e) { toast("Could not open link"); }
            };
            open.setOnClickListener(openLink);
            ac.setOnClickListener(openLink);
            r.addView(open); ac.addView(r); page.addView(ac);
        }
    }
    void showUpdatePopup(String version, String changelog, String url) {
        if (updateDialogShowing || isFinishing() || isDestroyed()) return;
        updateShownVersion = version; updateDialogShowing = true;
        Th t = th();
        TextView body = tv("What Is New In This Version\n\n" + changelog,
            14, t.text, false, Gravity.START);
        // Update / Cancel side by side. Cancel dismisses only for
        // this visit; next open/resume shows the popup again.
        AlertDialog dlg = premiumDialog(t, "⬆ Update Available " + version, body,
            "Update", () -> UpdateChecker.downloadAndInstall(this, url, version, m -> toast(m)),
            "Cancel", null);
        dlg.setOnDismissListener(d -> updateDialogShowing = false);
    }
    void checkUpdate(boolean manual) {
        // Cached newer version: popup at once on open/resume, then a
        // network refresh below catches anything even newer.
        if (!manual && !cachedUpdateVersion.isEmpty()
                && !cachedUpdateVersion.equals(updateShownVersion)
                && UpdateChecker.cmp(cachedUpdateVersion, VERSION) > 0)
            showUpdatePopup(cachedUpdateVersion, cachedUpdateLog, cachedUpdateUrl);
        UpdateChecker.check(this, (status, message, version, changelog, url) -> {
            if (isFinishing() || isDestroyed()) return;
            if (status.equals("update")) {
                cachedUpdateVersion = version; cachedUpdateLog = changelog; cachedUpdateUrl = url;
                if (updateDialogShowing) return;
                if (!manual && version.equals(updateShownVersion)) return;
                showUpdatePopup(version, changelog, url);
            } else if (status.equals("latest")) {
                cachedUpdateVersion = ""; cachedUpdateLog = ""; cachedUpdateUrl = "";
                if (manual) toast(message.isEmpty() ? "You are on the latest version" : message);
            } else if (manual) {
                toast(message.isEmpty() ? "Could not check update (no internet?)" : message);
            }
            // Auto check offline/error: completely silent.
        });
    }
}
