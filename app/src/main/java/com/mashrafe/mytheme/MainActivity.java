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
    static final String VERSION = "1.4";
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
        if (curKey != null) backStack.push(new NavEntry(curKey, curOpen));
        curKey = key; curOpen = reopen;
    }
    boolean splashDone = false;

    // ---------- data ----------
    static class Wp { String name, cat; int c1, c2, c3, pat; Wp(String n,String c,int a,int b,int d,int pt){name=n;cat=c;c1=a;c2=b;c3=d;pat=pt;} }
    static final List<Wp> WPS = new ArrayList<>();
    static {
        Object[][] d = {
            {"Emerald Dawn","Nature",0xFF04231A,0xFF0B5C43,0xFFF5C542,6},
            {"Golden Valley","Nature",0xFF123524,0xFF7FB069,0xFFFFD166,3},
            {"Mountain Mist","Nature",0xFF1B263B,0xFF415A77,0xFFE0E1DD,3},
            {"Forest Light","Plants",0xFF081C15,0xFF2D6A4F,0xFFB7E4C7,1},
            {"Rose Garden","Plants",0xFF3D0C2E,0xFF9D4EDD,0xFFFFC8DD,1},
            {"Ocean Breeze","Sky",0xFF023E8A,0xFF0096C7,0xFFADE8F4,2},
            {"Sunset Sky","Sky",0xFF370617,0xFFDC2F02,0xFFFFBA08,6},
            {"Starry Night","Sky",0xFF03071E,0xFF14213D,0xFFFCA311,4},
            {"Rainbow Road","Abstract",0xFF10002B,0xFF5A189A,0xFFFF8500,5},
            {"Neon Waves","Abstract",0xFF0D0221,0xFF261447,0xFF00F5D4,2},
            {"Psychedelic Smoke","Abstract",0xFF1A1A2E,0xFF533483,0xFFE94560,1},
            {"Golden Geometry","Minimalist",0xFF111111,0xFF2B2B2B,0xFFD4AF37,7},
            {"Calm Grey","Minimalist",0xFF343A40,0xFF6C757D,0xFFF8F9FA,5},
            {"Pure White","Minimalist",0xFFE9ECEF,0xFFCED4DA,0xFF495057,1},
            {"Business Navy","Business",0xFF0A1128,0xFF1C3D5A,0xFFD4AF37,7},
            {"Office Blue","Business",0xFF102A43,0xFF243B53,0xFF9FB3C8,5},
            {"City Lights","Photograph",0xFF0B132B,0xFF1C2541,0xFFF4D35E,4},
            {"Lake Mirror","Photograph",0xFF264653,0xFF2A9D8F,0xFFE9C46A,2},
            {"Desert Dune","Photograph",0xFF7F5539,0xFFB08968,0xFFEDE0D4,2},
            {"Snow Peak","Photograph",0xFF33415C,0xFF7D8597,0xFFFFFFFF,3},
            {"Cute Pastel","Cartoon",0xFFFFAFCC,0xFFFFC8DD,0xFFA2D2FF,1},
            {"Magic Forest","Cartoon",0xFF1B4332,0xFF40916C,0xFFFFD60A,4},
            {"Anime Sky","Anime",0xFF5E60CE,0xFF64DFDF,0xFFFFCFE2,6},
            {"Anime Night","Anime",0xFF22223B,0xFF4A4E69,0xFFF2E9E4,4},
            {"Cat Silhouette","Animals",0xFF2B2D42,0xFF8D99AE,0xFFEDF2F4,6},
            {"Bird Flight","Animals",0xFF0077B6,0xFF90E0EF,0xFFFFFFFF,2},
            {"Bangladesh Green","Travel",0xFF006A4E,0xFF00A651,0xFFF42A41,6},
            {"River Delta","Travel",0xFF054A29,0xFF2E933C,0xFFB7E4C7,2},
            {"Russia Domes","Travel",0xFF7FB3D5,0xFFD6EAF8,0xFFC0392B,3},
            {"Vietnam Pagoda","Travel",0xFFB7E4C7,0xFFFEF9E7,0xFFE67E22,6},
            {"Japan Sakura","Travel",0xFFFFC8DD,0xFFFFE5EC,0xFFC9184A,1},
            {"Mecha Knight","OS",0xFF0D1B2A,0xFF1B263B,0xFFB6FF00,7},
            {"Circuit Board","OS",0xFF02140C,0xFF065F46,0xFF34D399,7},
            {"Hot Air Balloon","Sky",0xFF48CAE4,0xFFADE8F4,0xFFFF8500,6},
            {"Magic Wonderland","Cartoon",0xFF386641,0xFF6A994E,0xFFBC4749,1},
            {"Virtual Disco","Abstract",0xFF000000,0xFF0F4C5C,0xFF00F5D4,7},
        };
        for (Object[] r : d) WPS.add(new Wp((String)r[0],(String)r[1],(Integer)r[2],(Integer)r[3],(Integer)r[4],(Integer)r[5]));
    }
    static final String[][] THEMES = {
        {"Emerald Gold","#04231A","#0B3D2E","#D4AF37"},{"Ocean Blue","#041E42","#0A355E","#38BDF8"},
        {"Royal Purple","#1E0A3C","#32115E","#C084FC"},{"Sunset Orange","#2B0A04","#4A1808","#FB923C"},
        {"Rose Pink","#2E0A1E","#4A1230","#F472B6"},{"Midnight Black","#050505","#171717","#F5C542"},
        {"Forest Green","#061A0E","#0E2E1B","#4ADE80"},{"Sky Light","#E8F4FC","#FFFFFF","#0284C7"},
        {"Sand Light","#FBF3E4","#FFFFFF","#B45309"},{"Mint Light","#E6F7F0","#FFFFFF","#059669"},
        {"Lavender Light","#F1EAFC","#FFFFFF","#7C3AED"},{"Charcoal","#14181D","#1F262E","#FACC15"},
    };
    static final String[][] FONTS = {
        {"Default","sans-serif"},{"Sans Bold","sans-serif"},{"Serif","serif"},
        {"Monospace","monospace"},{"Sans Light","sans-serif-light"},
        {"Condensed","sans-serif-condensed"},{"Medium","sans-serif-medium"},
        {"Cursive","cursive"},{"Serif Italic","serif"},{"Casual","casual"},
    };

    // ---------- theme ----------
    static class Th { int bg, card, text, sub, accent, accentText, line; }
    Th th() {
        Th t = new Th();
        String mode = p.getString("mode", "Dark");
        boolean light = mode.equals("Light") || (mode.equals("System") &&
            (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) != Configuration.UI_MODE_NIGHT_YES);
        java.util.List<String[]> _th=allThemes(); String[] theme=_th.get(Math.min(p.getInt("themeIdx",0),_th.size()-1));
        if (light) {
            t.bg = Color.parseColor("#F4F6F5"); t.card = Color.WHITE; t.text = Color.parseColor("#12211A");
            t.sub = Color.parseColor("#5B6B62"); t.line = Color.parseColor("#DDE5E0");
        } else if (mode.equals("Mid")) {
            t.bg = Color.parseColor("#17352A"); t.card = Color.parseColor("#1F4636"); t.text = Color.WHITE;
            t.sub = Color.parseColor("#B9D6C8"); t.line = Color.parseColor("#2C5A46");
        } else {
            t.bg = Color.parseColor(theme[1]); t.card = Color.parseColor(theme[2]); t.text = Color.WHITE;
            t.sub = Color.parseColor("#B9C8C0"); t.line = Color.parseColor("#2A4A3C");
        }
        t.accent = Color.parseColor(theme[3]);
        t.accentText = Color.parseColor("#111111");
        return t;
    }
    Typeface font() {
        java.util.List<String[]> _fo=allFonts(); String[] f=_fo.get(Math.min(p.getInt("fontIdx",0),_fo.size()-1));
        int style = f[0].contains("Bold") ? Typeface.BOLD : f[0].contains("Italic") ? Typeface.ITALIC : Typeface.NORMAL;
        try { return Typeface.create(f[1], style); } catch (Exception e) { return Typeface.DEFAULT; }
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        p = getSharedPreferences("mytheme", MODE_PRIVATE); loadCatalogCache();
        root = new FrameLayout(this);
        setContentView(root);
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::onBackPressed);
        }
        showSplash();
    }
    @Override protected void onResume() {
        super.onResume();
        if (splashDone && p.getBoolean("autoUpdate", true)) checkUpdate(false);
    }

    void showSplash() {
        Th t = th();
        LinearLayout l = col(t.bg); premiumBg(l,t); l.setGravity(Gravity.CENTER);
        TextView logo=tv("✦",54,t.accentText,true,Gravity.CENTER); logo.setBackground(grad(new int[]{mix(t.accent,Color.WHITE,.28f),t.accent,mix(t.accent,Color.BLACK,.28f)},28,1,alpha(Color.WHITE,100))); logo.setLayoutParams(new LinearLayout.LayoutParams(dp(104),dp(104))); logo.setElevation(dp(10)); l.addView(logo);
        l.addView(tv("My Theme", 32, t.text, true, Gravity.CENTER));
        l.addView(tv("Welcome", 17, t.sub, false, Gravity.CENTER));
        l.addView(tv("Wallpapers • Themes • Fonts", 13, t.sub, false, Gravity.CENTER));
        ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        pb.setMax(100);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(220), dp(10));
        lp.topMargin = dp(22); pb.setLayoutParams(lp); l.addView(pb);
        root.removeAllViews(); root.addView(l);
        final int[] v = {0};
        android.os.Handler h = new android.os.Handler();
        Runnable r = new Runnable() { public void run() {
            v[0] += 4; pb.setProgress(v[0]);
            if (v[0] >= 100) { splashDone = true; show(tab); checkUpdate(false); fetchCatalog(false); }
            else h.postDelayed(this, 160);
        }};
        h.postDelayed(r, 160);
        l.setOnClickListener(x -> { h.removeCallbacks(r); splashDone = true; show(tab); });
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
        ImageView iv=new ImageView(this); iv.setImageBitmap(art(w,dp(380),dp(height))); iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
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
        b.setPadding(dp(10), dp(6), dp(10), dp(6)); return b;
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
    boolean isFav(String n) { return favs().contains(n); }
    void toggleFav(String n) {
        Set<String> s = favs(); if (s.contains(n)) s.remove(n); else s.add(n);
        p.edit().putStringSet("favs", s).apply();
    }

    // ---------- wallpaper art ----------
    Bitmap art(Wp w, int width, int height) {
        Bitmap bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp); Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
        pt.setShader(new LinearGradient(0, 0, width, height, new int[]{w.c1, w.c2, w.c1}, null, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, width, height, pt); pt.setShader(null);
        Random rnd = new Random(w.name.hashCode());
        pt.setColor(w.c3);
        switch (w.pat) {
            case 1: // circles
                for (int i = 0; i < 26; i++) { pt.setAlpha(40 + rnd.nextInt(120));
                    c.drawCircle(rnd.nextInt(width), rnd.nextInt(height), 8 + rnd.nextInt(width/5), pt); }
                break;
            case 2: // waves
                for (int k = 0; k < 5; k++) { pt.setAlpha(60 + k * 30); Path path = new Path();
                    float y0 = height * (0.45f + k * 0.12f); path.moveTo(0, y0);
                    for (int x = 0; x <= width; x += width/8) path.quadTo(x + width/16f, y0 - height/14f, x + width/8f, y0);
                    path.lineTo(width, height); path.lineTo(0, height); path.close(); c.drawPath(path, pt); }
                break;
            case 3: // mountains
                for (int k = 0; k < 3; k++) { pt.setAlpha(90 + k * 60); Path path = new Path();
                    float base = height * (0.62f + k * 0.13f); path.moveTo(0, base);
                    for (int i = 0; i <= 4; i++) { path.lineTo(width * i / 4f + width/8f, base - height * (0.22f - k*0.04f) * (0.6f + rnd.nextFloat()*0.7f));
                        path.lineTo(width * (i+1) / 4f, base); }
                    path.lineTo(width, height); path.lineTo(0, height); path.close(); c.drawPath(path, pt); }
                pt.setAlpha(230); c.drawCircle(width*0.78f, height*0.18f, width*0.09f, pt);
                break;
            case 4: // stars
                for (int i = 0; i < 140; i++) { pt.setAlpha(90 + rnd.nextInt(165));
                    c.drawCircle(rnd.nextInt(width), rnd.nextInt(height), 1 + rnd.nextInt(3), pt); }
                pt.setAlpha(240); c.drawCircle(width*0.76f, height*0.2f, width*0.1f, pt);
                pt.setColor(w.c1); c.drawCircle(width*0.72f, height*0.17f, width*0.09f, pt);
                break;
            case 5: // stripes
                pt.setAlpha(70);
                for (int i = -4; i < 12; i++) { Path path = new Path();
                    path.moveTo(i * width/6f, height); path.lineTo(i * width/6f + width/3f, 0);
                    path.lineTo(i * width/6f + width/3f + width/12f, 0); path.lineTo(i * width/6f + width/12f, height);
                    path.close(); c.drawPath(path, pt); }
                break;
            case 6: // sun / horizon
                pt.setAlpha(235); c.drawCircle(width/2f, height*0.42f, width*0.2f, pt);
                pt.setAlpha(90); c.drawCircle(width/2f, height*0.42f, width*0.3f, pt);
                pt.setColor(w.c1); pt.setAlpha(200);
                Path hill = new Path(); hill.moveTo(0, height*0.72f);
                hill.quadTo(width*0.3f, height*0.58f, width*0.55f, height*0.72f);
                hill.quadTo(width*0.8f, height*0.84f, width, height*0.7f);
                hill.lineTo(width, height); hill.lineTo(0, height); hill.close(); c.drawPath(hill, pt);
                break;
            default: // grid / circuit
                pt.setAlpha(110); pt.setStrokeWidth(Math.max(2, width/180f)); pt.setStyle(Paint.Style.STROKE);
                for (int i = 1; i < 8; i++) { c.drawLine(width*i/8f, 0, width*i/8f, height, pt);
                    c.drawLine(0, height*i/8f, width, height*i/8f, pt); }
                pt.setStyle(Paint.Style.FILL); pt.setAlpha(220);
                for (int i = 0; i < 18; i++) c.drawCircle(rnd.nextInt(width), rnd.nextInt(height), width/60f, pt);
        }
        pt.setAlpha(255);
        return bmp;
    }
    ImageView thumb(Wp w, int wdp, int hdp) {
        ImageView iv = new ImageView(this);
        iv.setImageBitmap(art(w, dp(wdp), dp(hdp)));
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
    List<String[]> allThemes() { List<String[]> l = new ArrayList<>(); for (String[] s : THEMES) l.add(s); l.addAll(remoteThemes); return l; }
    List<String[]> allFonts() { List<String[]> l = new ArrayList<>(); for (String[] s : FONTS) l.add(s); l.addAll(remoteFonts); return l; }
    void loadCatalogCache() {
        String s = p.getString("catalog", "");
        if (!s.isEmpty()) parseCatalog(s);
    }
    void parseCatalog(String s) {
        try {
            org.json.JSONObject o = new org.json.JSONObject(s);
            remoteWps.clear(); remoteThemes.clear(); remoteFonts.clear();
            org.json.JSONArray wa = o.optJSONArray("wallpapers");
            if (wa != null) for (int i = 0; i < wa.length(); i++) {
                org.json.JSONObject w = wa.getJSONObject(i);
                remoteWps.add(new Wp(w.optString("name","Wallpaper"), w.optString("cat","Nature"),
                    Color.parseColor(w.optString("c1","#04231A")), Color.parseColor(w.optString("c2","#0B5C43")),
                    Color.parseColor(w.optString("c3","#F5C542")), w.optInt("pat", 6)));
            }
            org.json.JSONArray ta = o.optJSONArray("themes");
            if (ta != null) for (int i = 0; i < ta.length(); i++) {
                org.json.JSONObject w = ta.getJSONObject(i);
                remoteThemes.add(new String[]{w.optString("name","Theme"), w.optString("bg","#04231A"),
                    w.optString("card","#0B3D2E"), w.optString("accent","#D4AF37")});
            }
            org.json.JSONArray fa = o.optJSONArray("fonts");
            if (fa != null) for (int i = 0; i < fa.length(); i++) {
                org.json.JSONObject w = fa.getJSONObject(i);
                remoteFonts.add(new String[]{w.optString("name","Font"), w.optString("family","sans-serif")});
            }
        } catch (Exception ignored) {}
    }
    void fetchCatalog(boolean manual) {
        new Thread(() -> {
            try {
                java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(CATALOG_URL).openConnection();
                c.setConnectTimeout(8000); c.setReadTimeout(8000);
                java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(c.getInputStream(), "UTF-8"));
                StringBuilder sb = new StringBuilder(); String line;
                while ((line = r.readLine()) != null) sb.append(line);
                String body = sb.toString();
                runOnUiThread(() -> {
                    int before = remoteWps.size() + remoteThemes.size() + remoteFonts.size();
                    parseCatalog(body);
                    p.edit().putString("catalog", body).apply();
                    int after = remoteWps.size() + remoteThemes.size() + remoteFonts.size();
                    if (manual) toast(after > 0 ? "Catalog updated: " + remoteWps.size() + " wallpapers, "
                        + remoteThemes.size() + " themes, " + remoteFonts.size() + " fonts" : "Catalog checked — no new items");
                    if (splashDone && curKey != null && curKey.startsWith("tab:")) show(tab);
                });
            } catch (Exception e) {
                if (manual) runOnUiThread(() -> toast("Offline — showing saved catalog"));
            }
        }).start();
    }

    // ---------- shell ----------
    void show(String which) {
        final String ht = homeTab;
        enter("tab:" + which + ":" + ht, () -> { homeTab = ht; show(which); });
        inSub=false; tab = which;
        Th t = th();
        LinearLayout shell = col(t.bg); premiumBg(shell,t);
        // top bar: menu, title, search icon / refresh
        LinearLayout top = row(); top.setPadding(dp(8), dp(10), dp(8), dp(4));
        Button menu = btn("☰", t.card, t.text, 17); menu.setOnClickListener(v -> showMenu());
        top.addView(menu);
        TextView title = tv("My Theme", 21, t.text, true, Gravity.START);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1)); top.addView(title);
        Button refresh = btn("🔄", t.card, t.text, 15);
        refresh.setOnClickListener(v -> { toast("Checking for new wallpapers…"); fetchCatalog(true); });
        top.addView(refresh);
        shell.addView(top);
        ScrollView sv = new ScrollView(this);
        page = col(Color.TRANSPARENT); page.setPadding(dp(4), dp(2), dp(4), dp(16));
        sv.addView(page);
        sv.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1));
        shell.addView(sv);
        // bottom nav
        LinearLayout nav = row(); nav.setBackground(grad(new int[]{alpha(mix(t.card,Color.WHITE,.12f),245),alpha(t.card,238)},22,1,alpha(t.accent,80)));
        nav.setPadding(dp(7), dp(7), dp(7), dp(7)); nav.setElevation(dp(10));
        LinearLayout.LayoutParams navLp=new LinearLayout.LayoutParams(-1,-2); navLp.setMargins(dp(12),dp(4),dp(12),dp(12)); nav.setLayoutParams(navLp);
        String[][] items = {{"home","🏠\nHome"},{"category","▦\nCategory"},{"collections","✦\nCollections"},{"me","👤\nMe"}};
        for (String[] it : items) {
            Button b = btn(it[1], tab.equals(it[0]) ? t.accent : t.card,
                tab.equals(it[0]) ? t.accentText : t.sub, 12);
            b.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
            b.setOnClickListener(v -> show(it[0]));
            nav.addView(b);
        }
        shell.addView(nav);
        root.removeAllViews(); root.addView(shell);
        switch (tab) {
            case "category": pageCategory(t); break;
            case "collections": pageCollections(t); break;
            case "me": pageMe(t); break;
            default: pageHome(t);
        }
    }
    EditText searchBox(Th t, String hint) {
        EditText e = new EditText(this); e.setHint(hint); e.setText(query);
        e.setTextColor(t.text); e.setHintTextColor(t.sub); e.setSingleLine(true);
        e.setBackground(grad(new int[]{alpha(mix(t.card,Color.WHITE,.12f),242),alpha(t.card,232)},24,1,alpha(t.accent,75))); e.setElevation(dp(4));
        e.setPadding(dp(16), dp(10), dp(16), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dp(12), dp(6), dp(12), dp(6)); e.setLayoutParams(lp);
        e.setSelection(e.getText().length());
        e.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable s) {
                String q = s.toString();
                if (!q.equals(query)) { query = q; show(tab); }
            }
        });
        return e;
    }
    boolean match(String s) { return query.trim().isEmpty() ||
        s.toLowerCase(Locale.ROOT).contains(query.trim().toLowerCase(Locale.ROOT)); }

    void wallpaperGrid(Th t, List<Wp> list) {
        if (list.isEmpty()) { page.addView(tv("Nothing found. Try another search.", 14, t.sub, false, Gravity.CENTER)); return; }
        LinearLayout r = null;
        for (int i = 0; i < list.size(); i++) {
            if (i % 3 == 0) { r = row(); r.setGravity(Gravity.CENTER); page.addView(r); }
            Wp w = list.get(i);
            LinearLayout cell = col(Color.TRANSPARENT); cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setBackground(grad(new int[]{alpha(mix(t.card,Color.WHITE,.10f),238),alpha(t.card,228)},19,1,alpha(t.accent,58)));
            cell.setPadding(dp(4),dp(4),dp(4),dp(7)); cell.setElevation(dp(4));
            LinearLayout.LayoutParams cellLp=new LinearLayout.LayoutParams(-2,-2); cellLp.setMargins(dp(4),dp(5),dp(4),dp(5)); cell.setLayoutParams(cellLp);
            cell.addView(thumb(w, 100, 158));
            TextView n = tv(w.name, 11, t.text, true, Gravity.CENTER);
            n.setMaxLines(1); n.setEllipsize(android.text.TextUtils.TruncateAt.END);
            n.setLayoutParams(new LinearLayout.LayoutParams(dp(108), -2));
            cell.addView(n);
            cell.addView(chip(isFav(w.name) ? "❤️ FREE" : "✦ FREE", alpha(t.accent,210), t.accentText, 9));
            r.addView(cell);
        }
    }
    List<Wp> filtered(String cat) {
        List<Wp> l = new ArrayList<>();
        for (Wp w : allWps()) if ((cat == null || w.cat.equals(cat)) && match(w.name + " " + w.cat)) l.add(w);
        return l;
    }

    void pageHome(Th t) {
        page.addView(searchBox(t, "🔍 Search wallpaper, theme, font"));
        // tabs
        HorizontalScrollView hs = new HorizontalScrollView(this); hs.setHorizontalScrollBarEnabled(false);
        LinearLayout tabs = row(); tabs.setPadding(dp(10), dp(4), dp(10), dp(4));
        for (String s : new String[]{"Recommended","Themes","Fonts","Wallpapers"}) {
            Button b = btn(s, homeTab.equals(s) ? t.accent : t.card, homeTab.equals(s) ? t.accentText : t.text, 14);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.setMargins(dp(3),0,dp(3),0);
            b.setLayoutParams(lp);
            b.setOnClickListener(v -> { homeTab = s; show("home"); });
            tabs.addView(b);
        }
        hs.addView(tabs); page.addView(hs);
        if (homeTab.equals("Themes")) { themeList(t); return; }
        if (homeTab.equals("Fonts")) { fontList(t); return; }
        if (homeTab.equals("Wallpapers")) { wallpaperGrid(t, filtered(null)); return; }
        List<Wp> all=allWps(); Wp featured=all.get(Math.abs(java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR)*7)%all.size());
        page.addView(heroCard(t,featured,"✦ WEEKLY PICK","Dark. Rich.\nBeautiful.","Mostly dark wallpapers & themes • New items arrive automatically",218));
        LinearLayout quick=row(); quick.setPadding(dp(12),0,dp(12),dp(4));
        String[][] qa={{"🖼️\nWallpapers","Wallpapers"},{"🎨\nThemes","Themes"},{"🔤\nFonts","Fonts"},{"✦\nCollections","Collections"}};
        for(String[] q:qa){Button b=btn(q[0],t.card,t.text,12); b.setLayoutParams(new LinearLayout.LayoutParams(0,dp(62),1));
          b.setOnClickListener(v->{if(q[1].equals("Collections"))show("collections");else{homeTab=q[1];show("home");}}); quick.addView(b);}
        page.addView(quick);
        page.addView(tv("Recommended Wallpapers", 16, t.text, true, Gravity.START));
        wallpaperGrid(t, filtered(null));
    }

    void themeList(Th t) {
        List<String[]> themes = allThemes();
        int cur = p.getInt("themeIdx", 0);
        for (int i = 0; i < themes.size(); i++) {
            String[] s = themes.get(i);
            if (!match(s[0])) continue;
            LinearLayout c = card(t);
            LinearLayout r = row();
            // preview swatch
            LinearLayout sw = col(Color.parseColor(s[1]));
            sw.setBackground(grad(new int[]{Color.parseColor(s[1]),Color.parseColor(s[2]),mix(Color.parseColor(s[3]),Color.BLACK,.45f)},16,2,Color.parseColor(s[3])));
            sw.setElevation(dp(5)); sw.setLayoutParams(new LinearLayout.LayoutParams(dp(96), dp(74)));
            sw.setGravity(Gravity.CENTER);
            sw.addView(tv("Aa", 20, Color.parseColor(s[3]), true, Gravity.CENTER));
            r.addView(sw);
            LinearLayout mid = col(t.card);
            mid.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
            mid.addView(tv(s[0], 15, t.text, true, Gravity.START));
            mid.addView(tv(i == cur ? "✓ Applied" : "Free", 12, t.sub, false, Gravity.START));
            r.addView(mid);
            final int idx = i;
            Button apply = btn(i == cur ? "Applied" : "Apply", t.accent, t.accentText, 13);
            apply.setOnClickListener(v -> { p.edit().putInt("themeIdx", idx).putString("mode","Dark").apply();
                toast(s[0] + " applied"); show(tab); });
            r.addView(apply);
            c.addView(r); page.addView(c);
        }
    }
    void fontList(Th t) {
        List<String[]> fonts = allFonts();
        int cur = p.getInt("fontIdx", 0);
        page.addView(tv("Selected Collection", 16, t.text, true, Gravity.START));
        for (int i = 0; i < fonts.size(); i++) {
            String[] s = fonts.get(i);
            if (!match(s[0])) continue;
            LinearLayout c = card(t);
            TextView prev = tv(s[0] + "\nHello • আসসালামু আলাইকুম • 1234567890", 21, Color.WHITE, false, Gravity.CENTER);
            prev.setBackground(grad(new int[]{mix(t.bg,Color.BLACK,.25f),t.card,mix(t.accent,Color.BLACK,.55f)},17,1,alpha(t.accent,90)));
            prev.setPadding(dp(12),dp(18),dp(12),dp(18)); prev.setElevation(dp(4));
            try { prev.setTypeface(Typeface.create(s[1], s[0].contains("Bold") ? Typeface.BOLD :
                s[0].contains("Italic") ? Typeface.ITALIC : Typeface.NORMAL)); } catch (Exception ignored) {}
            c.addView(prev);
            c.addView(tv(i == cur ? "✓ Applied in app" : "Free", 12, t.sub, false, Gravity.CENTER));
            final int idx = i;
            Button apply = btn(i == cur ? "Applied" : "Apply", t.accent, t.accentText, 13);
            apply.setOnClickListener(v -> { p.edit().putInt("fontIdx", idx).apply();
                toast(s[0] + " applied in app"); show(tab); });
            c.addView(apply); page.addView(c);
        }
        page.addView(tv("Note: font applies inside this app. Phone system font depends on your phone brand settings.", 11, t.sub, false, Gravity.CENTER));
    }

    void pageCategory(Th t) {
        page.addView(searchBox(t, "🔍 Search category"));
        section(t, "Lockscreen", new String[]{"Dynamic","Static","Interactive"});
        section(t, "Content", new String[]{"Cartoon","Animals","Nature","Sky","Plants","Travel","OS"});
        section(t, "Style", new String[]{"Minimalist","Anime","Business","Abstract","Photograph"});
        section(t, "Special Effects", new String[]{"Dynamic lockscreen","Charging effect","Multiple wallpapers"});
    }
    void section(Th t, String title, String[] cats) {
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
            iv.setImageBitmap(art(sample, dp(180), dp(92)));
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            f.addView(iv, new FrameLayout.LayoutParams(-1, -1));
            View shade=new View(this); shade.setBackground(grad(new int[]{0x66000000,0x11000000,0x99000000},18,1,alpha(Color.WHITE,55)));
            f.addView(shade,new FrameLayout.LayoutParams(-1,-1)); roundClip(f,18); f.setElevation(dp(6));
            TextView label = chip(cat,0xAA000000,Color.WHITE,14);
            label.setShadowLayer(6, 0, 2, Color.BLACK);
            FrameLayout.LayoutParams llp = new FrameLayout.LayoutParams(-2, -2);
            llp.gravity = Gravity.TOP | Gravity.START; llp.setMargins(dp(10), dp(8), 0, 0);
            f.addView(label, llp);
            f.setOnClickListener(v -> openCategory(cat));
            r.addView(f);
        }
    }
    void openCategory(String cat) {
        if (cat.equals("Dynamic") || cat.equals("Dynamic lockscreen") || cat.equals("Multiple wallpapers")) { showEffects("multiple"); return; }
        if (cat.equals("Charging effect")) { showEffects("charging"); return; }
        if (cat.equals("Interactive")) { showEffects("interactive"); return; }
        if (cat.equals("Static")) { showList("Static Wallpapers", filtered(null)); return; }
        showList(cat, filtered(cat));
    }
    List<Wp> listForTitle(String title) {
        if (title.contains("Liked")) { List<Wp> l=new ArrayList<>();
            for (Wp w : allWps()) if (isFav(w.name)) l.add(w); return l; }
        if (title.contains("Downloads")) { List<Wp> l=new ArrayList<>();
            for (Wp w : allWps()) if (downloads().contains(w.name)) l.add(w); return l; }
        if (title.contains("Resources") || title.equals("Static Wallpapers")) return filtered(null);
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
        root.removeAllViews(); root.addView(shell);
        page.addView(tv(list.size() + " wallpapers • Free", 12, t.sub, false, Gravity.CENTER));
        wallpaperGrid(t, list);
    }

    void pageCollections(Th t) {
        page.addView(tv("✦ Collections", 22, t.text, true, Gravity.START));
        if(!allWps().isEmpty()) page.addView(heroCard(t,allWps().get(7%allWps().size()),"✦ CURATED","Collections","Weekly picks • Travel • Dark gallery",190));
        page.addView(tv("Weekly Picks For You", 16, t.text, true, Gravity.START));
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
        Button b = btn("View Fonts", t.accent, t.accentText, 13);
        b.setOnClickListener(v -> { homeTab = "Fonts"; show("home"); });
        c.addView(b); page.addView(c);
    }

    // ---------- wallpaper detail ----------
    void showWallpaper(Wp w) { inSub=true;
        enter("wp:" + w.name, () -> showWallpaper(w));
        Th t = th();
        LinearLayout shell = col(t.bg); premiumBg(shell,t);
        LinearLayout top = row(); top.setPadding(dp(8), dp(10), dp(8), dp(4));
        Button back = btn("←", t.card, t.text, 17); back.setOnClickListener(v -> onBackPressed());
        top.addView(back);
        TextView title = tv(w.name, 18, t.text, true, Gravity.START);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1)); top.addView(title);
        Button fav = btn(isFav(w.name) ? "❤️" : "🤍", t.card, t.text, 16);
        fav.setOnClickListener(v -> { toggleFav(w.name); showWallpaper(w); });
        top.addView(fav);
        shell.addView(top);
        ScrollView sv = new ScrollView(this); LinearLayout body = col(Color.TRANSPARENT); sv.addView(body);
        sv.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1)); shell.addView(sv);
        ImageView iv = new ImageView(this);
        iv.setImageBitmap(art(w, dp(360), dp(560)));
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP); roundClip(iv,24); iv.setElevation(dp(10));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(-1, dp(520));
        ilp.setMargins(dp(14), dp(6), dp(14), dp(6)); iv.setLayoutParams(ilp);
        body.addView(iv);
        body.addView(tv(w.name + " • " + w.cat + " • Free", 14, t.sub, false, Gravity.CENTER));
        LinearLayout r1 = row(); r1.setGravity(Gravity.CENTER);
        Button home = btn("🏠 Set Home", t.accent, t.accentText, 13);
        home.setOnClickListener(v -> setWallpaper(w, WallpaperManager.FLAG_SYSTEM, "Home screen"));
        Button lock = btn("🔒 Set Lock", t.accent, t.accentText, 13);
        lock.setOnClickListener(v -> setWallpaper(w, WallpaperManager.FLAG_LOCK, "Lock screen"));
        Button both = btn("✦ Set Both", t.accent, t.accentText, 13);
        both.setOnClickListener(v -> setWallpaper(w, WallpaperManager.FLAG_SYSTEM | WallpaperManager.FLAG_LOCK, "Home + Lock"));
        r1.addView(home); r1.addView(lock); r1.addView(both); body.addView(r1);
        LinearLayout r2 = row(); r2.setGravity(Gravity.CENTER);
        Button dl = btn("⬇ Download", t.card, t.text, 13);
        dl.setOnClickListener(v -> download(w));
        Button share = btn("↗ Share", t.card, t.text, 13);
        share.setOnClickListener(v -> share(w));
        r2.addView(dl); r2.addView(share); body.addView(r2);
        root.removeAllViews(); root.addView(shell);
    }
    Bitmap fullArt(Wp w) { return art(w, 1080, 1920); }
    void setWallpaper(Wp w, int flags, String where) {
        toast("Setting wallpaper…");
        new Thread(() -> {
            try {
                WallpaperManager wm = WallpaperManager.getInstance(this);
                if (Build.VERSION.SDK_INT >= 24) wm.setBitmap(fullArt(w), null, true, flags);
                else wm.setBitmap(fullArt(w));
                runOnUiThread(() -> toast("✓ Wallpaper set on " + where));
            } catch (Exception e) {
                runOnUiThread(() -> toast("Could not set wallpaper: " + e.getMessage()));
            }
        }).start();
    }
    void download(Wp w) {
        new Thread(() -> {
            try {
                String file = w.name.replaceAll("[^A-Za-z0-9]+", "_") + ".jpg";
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.Images.Media.DISPLAY_NAME, file);
                cv.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
                if (Build.VERSION.SDK_INT >= 29)
                    cv.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/MyTheme");
                Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
                if (uri == null) throw new Exception("storage unavailable");
                try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                    fullArt(w).compress(Bitmap.CompressFormat.JPEG, 92, os);
                }
                Set<String> s = downloads(); s.add(w.name);
                p.edit().putStringSet("downloads", s).apply();
                runOnUiThread(() -> toast("✓ Saved to Pictures/MyTheme"));
            } catch (Exception e) {
                runOnUiThread(() -> toast("Download failed: " + e.getMessage()));
            }
        }).start();
    }
    void share(Wp w) {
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
            startActivity(Intent.createChooser(i, "Share wallpaper"));
        } catch (Exception e) { toast("Share failed: " + e.getMessage()); }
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
            kind.equals("interactive") ? "✨ Interactive Lockscreen" : "🔄 Multiple Wallpapers",
            18, t.text, true, Gravity.START));
        shell.addView(top);
        ScrollView sv = new ScrollView(this); LinearLayout body = col(Color.TRANSPARENT); sv.addView(body);
        sv.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1)); shell.addView(sv);
        LinearLayout c = card(t); body.addView(c);
        if (kind.equals("charging")) {
            boolean on = p.getBoolean("chargingFx", false);
            c.addView(tv("⚡", 44, t.accent, true, Gravity.CENTER));
            c.addView(tv(on ? "Charging effect is ON" : "Charging effect is OFF", 16, t.text, true, Gravity.CENTER));
            c.addView(tv("Preview shows inside this app. Phone lockscreen charging animation depends on your phone brand — this app does not fake system control.", 12, t.sub, false, Gravity.CENTER));
            Button b = btn(on ? "Turn Off" : "Turn On", t.accent, t.accentText, 14);
            b.setOnClickListener(v -> { p.edit().putBoolean("chargingFx", !on).apply(); showEffects(kind); });
            c.addView(b);
        } else if (kind.equals("interactive")) {
            c.addView(tv("Tap a wallpaper to preview it full screen, then set it on Home, Lock or Both. Live/interactive lockscreen needs a live-wallpaper service from your phone brand.", 13, t.sub, false, Gravity.CENTER));
            Button b = btn("Browse Wallpapers", t.accent, t.accentText, 14);
            b.setOnClickListener(v -> { homeTab = "Wallpapers"; show("home"); });
            c.addView(b);
        } else {
            boolean on = p.getBoolean("multiWp", false);
            c.addView(tv(on ? "Multiple wallpapers ON" : "Multiple wallpapers OFF", 16, t.text, true, Gravity.CENTER));
            c.addView(tv("Rotate through your ❤️ Liked wallpapers. Tap Rotate Now anytime; automatic background rotation can be limited by battery saver.", 12, t.sub, false, Gravity.CENTER));
            Button toggle = btn(on ? "Turn Off" : "Turn On", t.accent, t.accentText, 14);
            toggle.setOnClickListener(v -> { p.edit().putBoolean("multiWp", !on).apply(); showEffects(kind); });
            c.addView(toggle);
            Button rotate = btn("🔄 Rotate Now", t.card, t.text, 14);
            rotate.setOnClickListener(v -> {
                List<Wp> fav = new ArrayList<>();
                for (Wp w : allWps()) if (isFav(w.name)) fav.add(w);
                if (fav.isEmpty()) { toast("Like some wallpapers first ❤️"); return; }
                int idx = (p.getInt("rotateIdx", 0) + 1) % fav.size();
                p.edit().putInt("rotateIdx", idx).apply();
                setWallpaper(fav.get(idx), WallpaperManager.FLAG_SYSTEM | WallpaperManager.FLAG_LOCK, "Home + Lock");
            });
            c.addView(rotate);
        }
        root.removeAllViews(); root.addView(shell);
    }

    // ---------- Me / Settings ----------
    void pageMe(Th t) {
        LinearLayout c = card(t);
        String name = p.getString("profileName", "");
        TextView avatar=tv("👤",38,t.accentText,true,Gravity.CENTER); avatar.setBackground(grad(new int[]{mix(t.accent,Color.WHITE,.3f),t.accent,mix(t.accent,Color.BLACK,.3f)},42,2,alpha(Color.WHITE,110))); avatar.setLayoutParams(new LinearLayout.LayoutParams(dp(86),dp(86))); avatar.setElevation(dp(7)); LinearLayout avatarWrap=row(); avatarWrap.setGravity(Gravity.CENTER); avatarWrap.addView(avatar); c.addView(avatarWrap);
        c.addView(tv(name.isEmpty() ? "Your Profile" : name, 18, t.text, true, Gravity.CENTER));
        c.addView(tv(name.isEmpty() ? "Tap Edit to add your name" : "My Theme member", 12, t.sub, false, Gravity.CENTER));
        Button edit = btn("✏️ Edit Profile", t.accent, t.accentText, 13);
        edit.setOnClickListener(v -> {
            EditText e = new EditText(this); e.setText(name); e.setHint("Your name");
            new AlertDialog.Builder(this).setTitle("Edit Profile").setView(e)
                .setPositiveButton("Save", (d, w) -> { p.edit().putString("profileName", e.getText().toString().trim()).apply(); show("me"); })
                .setNegativeButton("Cancel", null).show();
        });
        c.addView(edit); page.addView(c);
        LinearLayout r = row();
        String[][] tiles = {{"🗂️\nMy Resources","resources"},{"❤️\nLiked","liked"},{"⬇\nDownloads","downloads"}};
        for (String[] tile : tiles) {
            Button b = btn(tile[0], t.card, t.text, 13);
            b.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
            b.setOnClickListener(v -> {
                if (tile[1].equals("liked")) {
                    List<Wp> l = new ArrayList<>();
                    for (Wp w : allWps()) if (isFav(w.name)) l.add(w);
                    showList("❤️ Liked", l);
                } else if (tile[1].equals("downloads")) {
                    List<Wp> l = new ArrayList<>();
                    for (Wp w : allWps()) if (downloads().contains(w.name)) l.add(w);
                    showList("⬇ Downloads", l);
                } else showList("🗂️ My Resources", allWps());
            });
            r.addView(b);
        }
        page.addView(r);
        menuRow(t, "⚙️ Settings", v -> showSettings());
        menuRow(t, "🌟 সব Feature", v -> showFeatures());
        menuRow(t, "👨‍💻 Developer Info", v -> showDeveloper());
        menuRow(t, "❓ Help & Feedback", v -> showHelp());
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
        Button back = btn("←", t.card, t.text, 17); back.setOnClickListener(v -> onBackPressed());
        top.addView(back); top.addView(tv(title, 19, t.text, true, Gravity.START));
        shell.addView(top);
        ScrollView sv = new ScrollView(this); page = col(Color.TRANSPARENT); sv.addView(page);
        sv.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1)); shell.addView(sv);
        root.removeAllViews(); root.addView(shell);
        return page;
    }
    void toggleRow(Th t, String label, String key, boolean def) {
        LinearLayout c = card(t); LinearLayout r = row();
        TextView l = tv(label, 14, t.text, true, Gravity.START);
        l.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1)); r.addView(l);
        boolean on = p.getBoolean(key, def);
        Button b = btn(on ? "ON" : "OFF", on ? t.accent : t.card, on ? t.accentText : t.sub, 12);
        b.setOnClickListener(v -> { p.edit().putBoolean(key, !on).apply(); showSettings(); });
        r.addView(b); c.addView(r); page.addView(c);
    }
    void showSettings() { inSub=true;
        enter("sub:settings", () -> showSettings());
        Th t = th(); subShell(t, "⚙️ Settings");
        LinearLayout c = card(t);
        c.addView(tv("Appearance", 15, t.text, true, Gravity.START));
        LinearLayout r = row();
        for (String m : new String[]{"Dark","Mid","Light","System"}) {
            Button b = btn(m, p.getString("mode","Dark").equals(m) ? t.accent : t.card,
                p.getString("mode","Dark").equals(m) ? t.accentText : t.text, 12);
            b.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
            b.setOnClickListener(v -> { p.edit().putString("mode", m).apply(); showSettings(); });
            r.addView(b);
        }
        c.addView(r); page.addView(c);
        toggleRow(t, "Auto update app", "autoUpdate", true);
        toggleRow(t, "Message notifications", "notifications", true);
        toggleRow(t, "⚡ Charging effect", "chargingFx", false);
        toggleRow(t, "🔄 Multiple wallpapers", "multiWp", false);
        menuRow(t, "🔄 Refresh Catalog (new wallpapers)", v -> { toast("Checking catalog…"); fetchCatalog(true); });
        menuRow(t, "⬆ Check for Updates  •  v" + VERSION, v -> checkUpdate(true));
        long cache = 0; File[] files = getCacheDir().listFiles();
        if (files != null) for (File f : files) cache += f.length();
        menuRow(t, "🧹 Clear Cache  •  " + (cache / 1024) + " KB", v -> {
            File[] fs = getCacheDir().listFiles();
            if (fs != null) for (File f : fs) f.delete();
            toast("Cache cleared"); showSettings();
        });
        menuRow(t, "🔒 Privacy", v -> dialog("Privacy",
            "My Theme works on your phone. Liked wallpapers, downloads list and profile name stay on this device. Catalog and update checks use the internet only to fetch new wallpapers/themes/fonts and app updates."));
        menuRow(t, "ℹ️ About My Theme", v -> dialog("About My Theme",
            "Version " + VERSION + "\nWallpapers, themes and fonts — mostly dark, easy on the eyes.\nNew items arrive through the online catalog, no app update needed."));
    }
    @Override public void onBackPressed() {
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
        new AlertDialog.Builder(this).setTitle(title).setMessage(msg)
            .setPositiveButton("OK", null).show();
    }
    void showHelp() { inSub=true;
        enter("sub:help", () -> showHelp());
        Th t = th(); subShell(t, "❓ Help & Feedback");
        LinearLayout c = card(t);
        c.addView(tv("How to set a wallpaper", 15, t.text, true, Gravity.START));
        c.addView(tv("Open any wallpaper → Set Home, Set Lock or Set Both.", 13, t.sub, false, Gravity.START));
        c.addView(tv("New wallpapers without update", 15, t.text, true, Gravity.START));
        c.addView(tv("Tap 🔄 at the top. New wallpapers, themes and fonts come from the online catalog.", 13, t.sub, false, Gravity.START));
        Button bug = btn("🐞 Report a Bug", t.accent, t.accentText, 13);
        bug.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:whyitworks.science@gmail.com"));
            i.putExtra(Intent.EXTRA_SUBJECT, "My Theme Bug Report v" + VERSION);
            i.putExtra(Intent.EXTRA_TEXT, "Problem:\nPhone model:\nAndroid version:\n");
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
            "🎨 " + allThemes().size() + " themes, apply in app",
            "🔤 " + allFonts().size() + " fonts with preview, apply in app",
            "🔍 Search wallpaper, theme, font, category",
            "▦ Category: Lockscreen, Content, Style, Effects",
            "✦ Collections: Weekly Picks, Travel, Dark",
            "🔄 Multiple wallpapers rotate from Liked",
            "⚡ Charging effect preview & toggle",
            "🌐 Online catalog — new items without app update",
            "🌙 Dark / Mid / Light / System appearance",
            "☰ Menu bar with every feature",
            "⬆ In-app update popup, download & install",
            "👨‍💻 Developer Info with other apps",
        };
        LinearLayout c = card(t);
        for (String f : feats) c.addView(tv(f, 13, t.text, false, Gravity.START));
        page.addView(c);
    }
    void showMenu() {
        Th t = th();
        String[] names = {"🏠 Home","🖼️ Wallpapers","🎨 Themes","🔤 Fonts","▦ Category",
            "✦ Collections","❤️ Liked","⬇ Downloads","⚡ Charging Effect","🔄 Multiple Wallpapers",
            "🌟 সব Feature","⚙️ Settings","👨‍💻 Developer Info"};
        new AlertDialog.Builder(this).setTitle("☰ Menu")
            .setItems(names, (d, i) -> {
                switch (i) {
                    case 0: show("home"); break;
                    case 1: homeTab = "Wallpapers"; show("home"); break;
                    case 2: homeTab = "Themes"; show("home"); break;
                    case 3: homeTab = "Fonts"; show("home"); break;
                    case 4: show("category"); break;
                    case 5: show("collections"); break;
                    case 6: { List<Wp> l = new ArrayList<>();
                        for (Wp w : allWps()) if (isFav(w.name)) l.add(w); showList("❤️ Liked", l); break; }
                    case 7: { List<Wp> l = new ArrayList<>();
                        for (Wp w : allWps()) if (downloads().contains(w.name)) l.add(w); showList("⬇ Downloads", l); break; }
                    case 8: showEffects("charging"); break;
                    case 9: showEffects("multiple"); break;
                    case 10: showFeatures(); break;
                    case 11: showSettings(); break;
                    default: showDeveloper();
                }
            }).show();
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
        };
        int[] logos = {R.drawable.promo_strength_builder, R.drawable.promo_step_counter,
            R.drawable.promo_expense, R.drawable.promo_social_tracker, R.drawable.promo_gaming_app,
            R.drawable.promo_gk_master, R.drawable.promo_weather_app, R.drawable.promo_calculator_pro};
        for (int i = 0; i < apps.length; i++) {
            String[] a = apps[i];
            LinearLayout ac = card(t); LinearLayout r = row();
            // Actual app logo, prominent; serial is only a small corner badge.
            FrameLayout logoBox = new FrameLayout(this);
            ImageView logo = new ImageView(this);
            logo.setImageResource(logos[i]);
            logo.setScaleType(ImageView.ScaleType.CENTER_CROP);
            logo.setContentDescription(a[1] + " logo");
            roundClip(logo, 14); logo.setElevation(dp(3));
            FrameLayout.LayoutParams logoLp = new FrameLayout.LayoutParams(dp(56), dp(56));
            logoLp.gravity = Gravity.TOP | Gravity.START;
            logoBox.addView(logo, logoLp);
            TextView badge = tv(a[0], 10, t.accentText, true, Gravity.CENTER);
            badge.setBackground(grad(new int[]{mix(t.accent,Color.WHITE,.25f),t.accent},10,1,alpha(Color.WHITE,80)));
            badge.setPadding(0, 0, 0, 0); badge.setElevation(dp(5));
            FrameLayout.LayoutParams badgeLp = new FrameLayout.LayoutParams(dp(20), dp(20));
            badgeLp.gravity = Gravity.BOTTOM | Gravity.END;
            logoBox.addView(badge, badgeLp);
            logoBox.setLayoutParams(new LinearLayout.LayoutParams(dp(62), dp(62)));
            r.addView(logoBox);
            LinearLayout mid = col(t.card);
            LinearLayout.LayoutParams midLp = new LinearLayout.LayoutParams(0, -2, 1);
            midLp.setMarginStart(dp(10)); mid.setLayoutParams(midLp);
            mid.addView(tv(a[1], 14, t.text, true, Gravity.START));
            mid.addView(tv(a[2], 11, t.sub, false, Gravity.START));
            r.addView(mid);
            Button open = btn(a[4], a[4].equals("Play Now") ? t.accent : t.card,
                a[4].equals("Play Now") ? t.accentText : t.text, 12);
            open.setOnClickListener(v -> {
                try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(a[3]))); }
                catch (Exception e) { toast("Could not open link"); }
            });
            r.addView(open); ac.addView(r); page.addView(ac);
        }
    }
    void checkUpdate(boolean manual) {
        UpdateChecker.check(this, (status, message, version, changelog, url) -> {
            if (status.equals("update")) {
                new AlertDialog.Builder(this)
                    .setTitle("⬆ Update Available " + version)
                    .setMessage("What Is New In This Version\n\n" + changelog)
                    .setPositiveButton("Update", (d, w) ->
                        UpdateChecker.downloadAndInstall(this, url, m -> toast(m)))
                    .setNegativeButton("Cancel", null).show();
            } else if (manual) toast(message.isEmpty() ? "You are on the latest version" : message);
        });
    }
}
