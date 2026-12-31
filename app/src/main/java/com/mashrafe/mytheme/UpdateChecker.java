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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** GitHub Releases update check. Release body holds only an encoded
 *  MSC1 changelog; readable text appears only in the update popup. */
public class UpdateChecker {
    public interface Callback{void onResult(String status,String message,String version,String changelog,String url);}
    public interface Msg{void show(String m);}
    static final String API="https://api.github.com/repos/Mashrafe0274/MyTheme/releases/latest";
    static volatile String lastDigest=""; static volatile long lastSize=0;
    static volatile boolean downloading=false; static volatile boolean cancelDownload=false;

    public static void check(Activity act,Callback cb){
        lastDigest=""; lastSize=0; // never verify against a stale release
        Handler h=new Handler(Looper.getMainLooper());
        new Thread(()->{
            try{
                HttpURLConnection c=(HttpURLConnection)new URL(API).openConnection();
                c.setConnectTimeout(8000);c.setReadTimeout(8000);
                c.setRequestProperty("Accept","application/vnd.github+json");
                int code=c.getResponseCode();
                if(code!=200){fallback(act,h,cb);return;}
                StringBuilder sb=new StringBuilder();
                try(BufferedReader r=new BufferedReader(new InputStreamReader(c.getInputStream(),StandardCharsets.UTF_8))){
                    String line;while((line=r.readLine())!=null){sb.append(line);
                        if(sb.length()>2_000_000)throw new Exception("too large");}
                }
                JSONObject o=new JSONObject(sb.toString());
                String tag=o.optString("tag_name","").replace("v","");
                String current=act.getPackageManager().getPackageInfo(act.getPackageName(),0).versionName;
                if(cmp(tag,current)<=0){
                    h.post(()->cb.onResult("latest","You have the latest version ("+current+").","","",""));
                    return;
                }
                String changelog=decode(o.optString("body",""));
                String url=""; lastDigest=""; lastSize=0;
                JSONArray assets=o.optJSONArray("assets");
                if(assets!=null)for(int i=0;i<assets.length();i++){
                    JSONObject a=assets.getJSONObject(i);
                    if(a.optString("name").equals("MyTheme.apk")){
                        url=a.optString("browser_download_url");
                        lastDigest=a.optString("digest","").replace("sha256:","");
                        lastSize=a.optLong("size",0);
                    }
                }
                if(url.isEmpty())
                    url="https://github.com/Mashrafe0274/MyTheme/releases/download/v"+tag+"/MyTheme.apk";
                final String u=url;
                h.post(()->cb.onResult("update","",tag,changelog,u));
            }catch(Exception e){
                fallback(act,h,cb);
            }
        }).start();
    }
    /** Background check (alarm/boot): notify once per new version. */
    public static void checkBackground(Context ctx){
        new Thread(()->{
            try{
                HttpURLConnection c=(HttpURLConnection)new URL(API).openConnection();
                c.setConnectTimeout(8000);c.setReadTimeout(8000);
                c.setRequestProperty("Accept","application/vnd.github+json");
                if(c.getResponseCode()!=200)return;
                StringBuilder sb=new StringBuilder();
                try(BufferedReader r=new BufferedReader(new InputStreamReader(c.getInputStream(),StandardCharsets.UTF_8))){
                    String line;while((line=r.readLine())!=null){sb.append(line);
                        if(sb.length()>2_000_000)return;}
                }
                JSONObject o=new JSONObject(sb.toString());
                String tag=o.optString("tag_name","").replace("v","");
                String current=ctx.getPackageManager().getPackageInfo(ctx.getPackageName(),0).versionName;
                if(cmp(tag,current)<=0)return;
                SharedPreferences p=ctx.getSharedPreferences("mytheme",Context.MODE_PRIVATE);
                if(tag.equals(p.getString("updateNotified","")))return;
                p.edit().putString("updateNotified",tag).apply();
                NotificationManager nm=(NotificationManager)ctx.getSystemService(Context.NOTIFICATION_SERVICE);
                if(Build.VERSION.SDK_INT>=26)
                    nm.createNotificationChannel(new NotificationChannel("updates","App updates",NotificationManager.IMPORTANCE_DEFAULT));
                PendingIntent pi=PendingIntent.getActivity(ctx,11,
                    new Intent(ctx,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
                Notification.Builder nb=Build.VERSION.SDK_INT>=26
                    ?new Notification.Builder(ctx,"updates"):new Notification.Builder(ctx);
                nb.setSmallIcon(android.R.drawable.stat_sys_download_done)
                  .setContentTitle("⬆ My Theme v"+tag+" update available")
                  .setContentText("Open My Theme to update")
                  .setContentIntent(pi).setAutoCancel(true);
                try{nm.notify(7002,nb.build());}catch(Exception ignored){}
            }catch(Exception ignored){}
        }).start();
    }
    /** Fallback when the GitHub API is rate-limited: follow the
     *  releases/latest redirect, then read the release page for the
     *  encoded MSC1 changelog so the popup still shows the serial list. */
    static void fallback(Activity act,Handler h,Callback cb){
        lastDigest=""; lastSize=0;
        try{
            HttpURLConnection c=(HttpURLConnection)new URL(
                "https://github.com/Mashrafe0274/MyTheme/releases/latest").openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(8000);c.setReadTimeout(8000);
            String loc=c.getHeaderField("Location");
            if(loc==null)throw new Exception("no redirect");
            Matcher m=Pattern.compile("/tag/v?([0-9][0-9.]*)").matcher(loc);
            if(!m.find())throw new Exception("no tag");
            String tag=m.group(1);
            String current=act.getPackageManager().getPackageInfo(act.getPackageName(),0).versionName;
            if(cmp(tag,current)<=0){
                h.post(()->cb.onResult("latest","You have the latest version ("+current+").","","",""));
                return;
            }
            String changelog="New version is ready.";
            try{
                HttpURLConnection page=(HttpURLConnection)new URL(
                    "https://github.com/Mashrafe0274/MyTheme/releases/tag/v"+tag).openConnection();
                page.setConnectTimeout(8000);page.setReadTimeout(8000);
                page.setRequestProperty("User-Agent","MyTheme");
                StringBuilder sb=new StringBuilder();
                try(BufferedReader r=new BufferedReader(new InputStreamReader(page.getInputStream(),StandardCharsets.UTF_8))){
                    char[] buf=new char[8192];int n;
                    while((n=r.read(buf))!=-1){sb.append(buf,0,n);if(sb.length()>3_000_000)break;}
                }
                String decoded=decode(sb.toString());
                if(!decoded.equals("New version is ready."))changelog=decoded;
            }catch(Exception ignored){}
            String url="https://github.com/Mashrafe0274/MyTheme/releases/download/v"+tag+"/MyTheme.apk";
            final String cl=changelog;
            h.post(()->cb.onResult("update","",tag,cl,url));
        }catch(Exception e){
            h.post(()->cb.onResult("error","Could not check update (no internet?).","","",""));
        }
    }
    static int cmp(String a,String b){
        String[] x=a.split("\\."),y=b.split("\\.");
        for(int i=0;i<Math.max(x.length,y.length);i++){
            int xi=i<x.length?parseInt(x[i]):0, yi=i<y.length?parseInt(y[i]):0;
            if(xi!=yi)return xi-yi;
        }
        return 0;
    }
    static int parseInt(String s){try{return Integer.parseInt(s.replaceAll("[^0-9]",""));}catch(Exception e){return 0;}}
    static String decode(String body){
        Matcher m=Pattern.compile("MSC1:([A-Za-z0-9+/=]+)").matcher(body==null?"":body);
        if(!m.find())return "New version is ready.";
        try{return new String(Base64.decode(m.group(1),Base64.DEFAULT),StandardCharsets.UTF_8);}
        catch(Exception e){return "New version is ready.";}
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
                ?android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES
                :android.content.pm.PackageManager.GET_SIGNATURES;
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
        if(url==null||url.isEmpty()){msg.show("Download link not found");return;}
        if(downloading){msg.show("Update download is already running");return;}
        if(Build.VERSION.SDK_INT>=26&&!act.getPackageManager().canRequestPackageInstalls()){
            msg.show("Please allow Install, then tap Update again");
            try{act.startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:"+act.getPackageName())));}catch(Exception ignored){}
            return;
        }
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
                if(lastSize>0&&out.length()!=lastSize)throw new Exception("size mismatch");
                if(lastDigest!=null&&!lastDigest.isEmpty()
                        &&!sha256(out).equalsIgnoreCase(lastDigest))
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
                h.post(()->{dlg.dismiss();
                    if(cancelled)msg.show("Update download cancelled");
                    else{
                        msg.show("Direct download failed — opening browser download");
                        try{act.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}
                        catch(Exception ignored){msg.show("Download failed. Check internet and try again.");}
                    }});
            }finally{downloading=false;}
        }).start();
    }
}
