package com.mashrafe.mytheme;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** GitHub Releases update check. Release body holds only an encoded
 *  MSC1 changelog; readable text appears only in the update popup.
 *  When the GitHub API is rate-limited the redirect fallback reads
 *  the same encoded MSC1 block from update.json in the repo (the
 *  release page HTML strips the comment that hides it there). */
public class UpdateChecker {
    public interface Callback{void onResult(String status,String message,String version,String changelog,String url);}
    public interface Msg{void show(String m);}
    static final String API="https://api.github.com/repos/Mashrafe0274/MyTheme/releases/latest";
    static final String LATEST_PAGE="https://github.com/Mashrafe0274/MyTheme/releases/latest";
    static final String UPDATE_JSON="https://raw.githubusercontent.com/Mashrafe0274/MyTheme/main/update.json";
    static final String DEFAULT_LOG="১. নতুন version এসেছে — Update চাপলেই app-এর ভিতরেই download ও install হবে।";
    // Digest/size are bound to the version they came with, so a stale
    // or concurrent check can never verify the wrong file.
    static volatile String lastDigest=""; static volatile long lastSize=0;
    static volatile String lastDigestVersion="";
    static volatile boolean downloading=false; static volatile boolean cancelDownload=false;
    private static final List<Callback> pendingCallbacks=new ArrayList<>();
    private static boolean checkInFlight=false;

    static SharedPreferences prefs(Context ctx){
        return ctx.getSharedPreferences("mytheme",Context.MODE_PRIVATE);
    }
    static String current(Context ctx){
        try{return ctx.getPackageManager().getPackageInfo(ctx.getPackageName(),0).versionName;}
        catch(Exception e){return "0";}
    }
    static String norm(String v){return v==null?"":v.trim().replaceFirst("^[vV]","");}
    /** Only our own GitHub release downloads are ever trusted. */
    static boolean validUrl(String u){
        return u!=null&&u.startsWith("https://github.com/Mashrafe0274/MyTheme/releases/download/")
            &&u.endsWith("/MyTheme.apk");
    }
    static String downloadUrl(String tag){
        return "https://github.com/Mashrafe0274/MyTheme/releases/download/v"+tag+"/MyTheme.apk";
    }

    public static void check(Activity act,Callback cb){
        synchronized(pendingCallbacks){
            pendingCallbacks.add(cb);
            if(checkInFlight)return; // coalesce resume/manual double checks
            checkInFlight=true;
        }
        Handler h=new Handler(Looper.getMainLooper());
        new Thread(()->{
            try{
                String[] r=fetchLatest(act);
                String tag=r[0],cur=current(act);
                if(cmp(tag,cur)<=0){
                    lastDigest="";lastSize=0;lastDigestVersion="";
                    deliver(h,"latest","You have the latest version ("+cur+").","","","");
                }else{
                    deliver(h,"update","",tag,r[1],r[2]);
                }
            }catch(Exception e){
                deliver(h,"error","Could not check update (no internet?).","","","");
            }
        }).start();
    }
    private static void deliver(Handler h,String status,String msg,String ver,String log,String url){
        List<Callback> cbs;
        synchronized(pendingCallbacks){
            cbs=new ArrayList<>(pendingCallbacks);
            pendingCallbacks.clear(); checkInFlight=false;
        }
        h.post(()->{for(Callback cb:cbs)cb.onResult(status,msg,ver,log,url);});
    }

    /** Returns {tag, changelog, apkUrl}. API first; on any API failure
     *  (rate limit, offline API) the releases/latest redirect + the
     *  repo update.json give the same tag and serial MSC1 changelog.
     *  Throws only when both paths fail (offline): callers stay silent
     *  for auto checks. */
    static String[] fetchLatest(Context ctx)throws Exception{
        try{
            HttpURLConnection c=(HttpURLConnection)new URL(API).openConnection();
            c.setConnectTimeout(8000);c.setReadTimeout(8000);
            c.setRequestProperty("Accept","application/vnd.github+json");
            c.setRequestProperty("User-Agent","MyTheme");
            if(c.getResponseCode()==200){
                JSONObject o=new JSONObject(readCapped(c,2_000_000));
                String tag=norm(o.optString("tag_name",""));
                if(tag.matches("[0-9]+(\\.[0-9]+)*")){
                    String url="",digest="";long size=0;
                    JSONArray assets=o.optJSONArray("assets");
                    if(assets!=null)for(int i=0;i<assets.length();i++){
                        JSONObject a=assets.getJSONObject(i);
                        if(a.optString("name").equals("MyTheme.apk")
                                &&validUrl(a.optString("browser_download_url"))){
                            url=a.optString("browser_download_url");
                            digest=a.optString("digest","").replace("sha256:","");
                            size=a.optLong("size",0);
                        }
                    }
                    lastDigest=digest;lastSize=size;lastDigestVersion=tag;
                    return new String[]{tag,decode(o.optString("body","")),
                        url.isEmpty()?downloadUrl(tag):url};
                }
            }else c.disconnect();
        }catch(Exception ignored){}
        // Rate-limit fallback.
        String tag=fallbackTag();
        String changelog=DEFAULT_LOG;
        lastDigest="";lastSize=0;lastDigestVersion="";
        try{
            HttpURLConnection c=(HttpURLConnection)new URL(UPDATE_JSON).openConnection();
            c.setConnectTimeout(8000);c.setReadTimeout(8000);
            c.setRequestProperty("User-Agent","MyTheme");
            if(c.getResponseCode()==200){
                JSONObject o=new JSONObject(readCapped(c,200_000));
                // Only trust the file when it describes THIS release;
                // a newer file pushed before its release exists (or an
                // older one) must never label another version.
                if(tag.equals(norm(o.optString("version","")))){
                    String decoded=decode(o.optString("msc1",""));
                    if(!decoded.equals(DEFAULT_LOG))changelog=decoded;
                    lastDigest=o.optString("sha256","").replace("sha256:","");
                    lastSize=o.optLong("size",0);
                    lastDigestVersion=tag;
                }
            }else c.disconnect();
        }catch(Exception ignored){}
        return new String[]{tag,changelog,downloadUrl(tag)};
    }
    static String fallbackTag()throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL(LATEST_PAGE).openConnection();
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(8000);c.setReadTimeout(8000);
        c.setRequestProperty("User-Agent","MyTheme");
        String loc=c.getHeaderField("Location");c.disconnect();
        if(loc==null||!loc.startsWith("https://github.com/Mashrafe0274/MyTheme/releases/tag/"))
            throw new Exception("no redirect");
        Matcher m=Pattern.compile("/releases/tag/v?([0-9]+(?:\\.[0-9]+)*)").matcher(loc);
        if(!m.find())throw new Exception("no tag");
        return m.group(1);
    }
    static String readCapped(HttpURLConnection c,int cap)throws Exception{
        StringBuilder sb=new StringBuilder();
        try(BufferedReader r=new BufferedReader(
                new InputStreamReader(c.getInputStream(),StandardCharsets.UTF_8))){
            char[] buf=new char[8192];int n;
            while((n=r.read(buf))!=-1){
                sb.append(buf,0,n);
                if(sb.length()>cap)throw new Exception("too large");
            }
        }finally{c.disconnect();}
        return sb.toString();
    }

    /** Background check (15-min alarm / boot / app update): notify
     *  once per new version. Runs synchronously; receivers wrap it in
     *  goAsync so the process is not killed mid-check. Silent offline
     *  and silent when auto-update is OFF. */
    public static void checkBackgroundSync(Context ctx){
        try{
            if(!prefs(ctx).getBoolean("autoUpdate",true))return;
            String[] r=fetchLatest(ctx);
            if(cmp(r[0],current(ctx))>0)notifyOnce(ctx,r[0]);
        }catch(Exception ignored){}
    }
    static boolean notificationsEnabled(Context ctx){
        NotificationManager nm=(NotificationManager)
            ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if(nm==null||!nm.areNotificationsEnabled())return false;
        return Build.VERSION.SDK_INT<33
            ||ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                ==PackageManager.PERMISSION_GRANTED;
    }
    static void notifyOnce(Context ctx,String tag){
        SharedPreferences p=prefs(ctx);
        if(tag.equals(p.getString("updateNotified","")))return;
        // Permission denied: do NOT mark this version notified, so a
        // later check (after the user allows notifications) can still
        // deliver it. The in-app popup works regardless.
        if(!notificationsEnabled(ctx))return;
        NotificationManager nm=(NotificationManager)
            ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if(nm==null)return;
        if(Build.VERSION.SDK_INT>=26){
            nm.createNotificationChannel(new NotificationChannel(
                "updates","App updates",NotificationManager.IMPORTANCE_DEFAULT));
            NotificationChannel ch=nm.getNotificationChannel("updates");
            // Channel blocked by user: do not mark notified either.
            if(ch!=null&&ch.getImportance()==NotificationManager.IMPORTANCE_NONE)return;
        }
        Intent open=new Intent(ctx,MainActivity.class);
        open.putExtra("open_update",true);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
            |Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi=PendingIntent.getActivity(ctx,11,open,
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder nb=Build.VERSION.SDK_INT>=26
            ?new Notification.Builder(ctx,"updates"):new Notification.Builder(ctx);
        nb.setSmallIcon(android.R.drawable.stat_sys_download_done)
          .setContentTitle("⬆ My Theme v"+tag+" update এসেছে")
          .setContentText("Tap করে নতুন কী আছে দেখুন ও update করুন")
          .setContentIntent(pi).setAutoCancel(true);
        try{
            nm.notify(7002,nb.build());
            p.edit().putString("updateNotified",tag).apply();
        }catch(Exception ignored){}
    }

    // ---------- pending install (install-permission round trip) ----------
    static final long PENDING_MAX_AGE_MS=24L*60*60*1000;
    public static void savePendingInstall(Context ctx,String url,String version){
        if(!validUrl(url))return;
        prefs(ctx).edit().putString("pendingInstallUrl",url)
            .putString("pendingInstallVersion",norm(version))
            .putLong("pendingInstallAt",System.currentTimeMillis()).apply();
    }
    public static void clearPendingInstall(Context ctx){
        prefs(ctx).edit().remove("pendingInstallUrl")
            .remove("pendingInstallVersion").remove("pendingInstallAt").apply();
    }
    /** Pending URL only if fresh, valid and still newer than the
     *  installed app; anything stale is cleared and "" returned (the
     *  normal update check re-offers a real update). */
    public static String peekPendingInstall(Context ctx){
        SharedPreferences p=prefs(ctx);
        String url=p.getString("pendingInstallUrl","");
        if(url==null||url.isEmpty())return "";
        long at=p.getLong("pendingInstallAt",0);
        long now=System.currentTimeMillis();
        String ver=p.getString("pendingInstallVersion","");
        boolean fresh=validUrl(url)&&at>0&&at<=now+5*60*1000
            &&now-at<=PENDING_MAX_AGE_MS
            &&ver!=null&&!ver.isEmpty()&&cmp(ver,current(ctx))>0;
        if(!fresh){clearPendingInstall(ctx);return "";}
        return url;
    }
    public static String pendingInstallVersion(Context ctx){
        return prefs(ctx).getString("pendingInstallVersion","");
    }

    static int cmp(String a,String b){
        String[] x=norm(a).split("[^0-9]+"),y=norm(b).split("[^0-9]+");
        for(int i=0;i<Math.max(x.length,y.length);i++){
            int xi=i<x.length?parseInt(x[i]):0, yi=i<y.length?parseInt(y[i]):0;
            if(xi!=yi)return xi-yi;
        }
        return 0;
    }
    static int parseInt(String s){
        try{return Integer.parseInt(s.replaceAll("[^0-9].*",""));}
        catch(Exception e){return 0;}
    }
    static String decode(String body){
        Matcher m=Pattern.compile("MSC1:([A-Za-z0-9+/=]+)").matcher(body==null?"":body);
        if(!m.find())return DEFAULT_LOG;
        try{return new String(Base64.decode(m.group(1),Base64.DEFAULT),StandardCharsets.UTF_8);}
        catch(Exception e){return DEFAULT_LOG;}
    }
    static String sha256(File f)throws Exception{
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new FileInputStream(f)){
            byte[] buf=new byte[16384];int n;
            while((n=in.read(buf))!=-1)md.update(buf,0,n);
        }
        StringBuilder sb=new StringBuilder();
        for(byte b:md.digest())sb.append(String.format("%02x",b));
        return sb.toString();
    }
    static boolean sameSignature(Activity act,File apk){
        try{
            int flags=Build.VERSION.SDK_INT>=28
                ?PackageManager.GET_SIGNING_CERTIFICATES
                :PackageManager.GET_SIGNATURES;
            PackageInfo cur=act.getPackageManager().getPackageInfo(act.getPackageName(),flags);
            PackageInfo neo=act.getPackageManager().getPackageArchiveInfo(apk.getAbsolutePath(),flags);
            if(cur==null||neo==null)return false;
            Signature[] a,b;
            if(Build.VERSION.SDK_INT>=28){
                if(cur.signingInfo==null||neo.signingInfo==null)return false;
                a=cur.signingInfo.getApkContentsSigners(); b=neo.signingInfo.getApkContentsSigners();
            }else{ a=cur.signatures; b=neo.signatures; }
            if(a==null||b==null||a.length==0||b.length==0)return false;
            return MessageDigest.isEqual(a[0].toByteArray(),b[0].toByteArray());
        }catch(Exception e){return false;}
    }
    public static void downloadAndInstall(Activity act,String url,Msg msg){
        downloadAndInstall(act,url,"",msg);
    }
    public static void downloadAndInstall(Activity act,String url,String version,Msg msg){
        if(!validUrl(url)){msg.show("Download link not found");return;}
        if(downloading){msg.show("Update download is already running");return;}
        if(Build.VERSION.SDK_INT>=26&&!act.getPackageManager().canRequestPackageInstalls()){
            // Remember exactly what the user asked for; returning from
            // Settings with the permission granted resumes the download
            // by itself (MainActivity.onResume / finishSplash).
            savePendingInstall(act,url,version);
            msg.show("Please allow Install, then come back — download will start by itself");
            try{act.startActivity(new Intent(
                android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:"+act.getPackageName())));}catch(Exception ignored){}
            return;
        }
        clearPendingInstall(act);
        // Capture the digest bound to THIS version before downloading.
        final String expectDigest=norm(version).equals(lastDigestVersion)?lastDigest:"";
        final long expectSize=norm(version).equals(lastDigestVersion)?lastSize:0;
        downloading=true; cancelDownload=false;
        Handler h=new Handler(Looper.getMainLooper());
        LinearLayout box=new LinearLayout(act);box.setOrientation(LinearLayout.VERTICAL);
        int pad=(int)(20*act.getResources().getDisplayMetrics().density);box.setPadding(pad,pad,pad,pad);
        android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
            new int[]{0xFF0B3D2E,0xFF04231A});
        bg.setCornerRadius(pad);bg.setStroke(2,0x66D4AF37);box.setBackground(bg);
        TextView title=new TextView(act);title.setText("⬆ Updating My Theme");
        title.setTextColor(0xFFFFFFFF);title.setTextSize(18);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);box.addView(title);
        TextView label=new TextView(act);label.setText("Downloading update… 0%");
        label.setTextColor(0xFFB9D6C8);box.addView(label);
        ProgressBar bar=new ProgressBar(act,null,android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);box.addView(bar);
        AlertDialog dlg=new AlertDialog.Builder(act).setView(box)
            .setNegativeButton("Cancel",(d,w)->cancelDownload=true).setCancelable(false).create();
        if(dlg.getWindow()!=null)dlg.getWindow().setBackgroundDrawable(
            new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        dlg.show();
        new Thread(()->{
            File out=new File(act.getCacheDir(),"MyTheme.apk");
            try{
                HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
                c.setConnectTimeout(15000);c.setReadTimeout(60000);
                c.setRequestProperty("User-Agent","MyTheme");
                if(c.getResponseCode()!=200)throw new Exception("server error "+c.getResponseCode());
                long total=c.getContentLengthLong();
                if(total>60L*1024*1024)throw new Exception("file too large");
                long done=0;
                try(InputStream in=c.getInputStream();FileOutputStream fos=new FileOutputStream(out)){
                    byte[] buf=new byte[16384];int n;
                    while((n=in.read(buf))!=-1){
                        if(cancelDownload)throw new Exception("cancelled");
                        fos.write(buf,0,n);done+=n;
                        if(done>60L*1024*1024)throw new Exception("file too large");
                        final int pct=total>0?(int)(done*100/total):0;
                        final long d=done;
                        h.post(()->{bar.setProgress(pct);
                            label.setText("Downloading update… "+pct+"% ("+(d/1024)+" KB)");});
                    }
                }
                if(expectSize>0&&out.length()!=expectSize)throw new Exception("size mismatch");
                if(expectDigest!=null&&!expectDigest.isEmpty()
                        &&!sha256(out).equalsIgnoreCase(expectDigest))
                    throw new Exception("file check failed");
                PackageInfo pi=act.getPackageManager().getPackageArchiveInfo(out.getAbsolutePath(),0);
                PackageInfo cur=act.getPackageManager().getPackageInfo(act.getPackageName(),0);
                if(pi==null)throw new Exception("downloaded file is not a valid app");
                long newCode=Build.VERSION.SDK_INT>=28?pi.getLongVersionCode():pi.versionCode;
                long curCode=Build.VERSION.SDK_INT>=28?cur.getLongVersionCode():cur.versionCode;
                if(!pi.packageName.equals(act.getPackageName())||newCode<=curCode)
                    throw new Exception("downloaded file is not a newer My Theme");
                if(!sameSignature(act,out))throw new Exception("signature mismatch");
                Uri uri=new Uri.Builder().scheme("content")
                    .authority(act.getPackageName()+".fileprovider")
                    .appendPath("cache").appendPath(out.getName()).build();
                Intent i=new Intent(Intent.ACTION_VIEW);
                i.setDataAndType(uri,"application/vnd.android.package-archive");
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_ACTIVITY_NEW_TASK);
                h.post(()->{dlg.dismiss();act.startActivity(i);});
            }catch(Exception e){
                boolean cancelled="cancelled".equals(e.getMessage());
                if(cancelled||out.length()==0)out.delete();
                // Stay in-app: never hand a failed/unverified file to
                // the browser. The popup returns on next open/resume
                // (and manual check always re-offers it).
                h.post(()->{dlg.dismiss();
                    if(cancelled)msg.show("Update download cancelled");
                    else msg.show("Update download failed ("+e.getMessage()
                        +") — check internet and tap Update again");});
            }finally{downloading=false;}
        }).start();
    }
}
