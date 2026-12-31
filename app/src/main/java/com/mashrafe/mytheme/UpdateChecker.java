package com.mashrafe.mytheme;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** GitHub Releases update check. Release body holds only an encoded
 *  MSC1 changelog; readable text appears only in the update popup. */
public class UpdateChecker {
    public interface Callback{void onResult(String status,String message,String version,String changelog,String url);}
    public interface Msg{void show(String m);}
    static final String API="https://api.github.com/repos/Mashrafe0274/MyTheme/releases/latest";

    public static void check(Activity act,Callback cb){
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
                    String line;while((line=r.readLine())!=null)sb.append(line);
                }
                JSONObject o=new JSONObject(sb.toString());
                String tag=o.optString("tag_name","").replace("v","");
                String current=act.getPackageManager().getPackageInfo(act.getPackageName(),0).versionName;
                if(cmp(tag,current)<=0){
                    h.post(()->cb.onResult("latest","You have the latest version ("+current+").","","",""));
                    return;
                }
                String body=o.optString("body","");
                String changelog=decode(body);
                String url="";
                JSONArray assets=o.optJSONArray("assets");
                if(assets!=null)for(int i=0;i<assets.length();i++){
                    JSONObject a=assets.getJSONObject(i);
                    if(a.optString("name").equals("MyTheme.apk"))
                        url=a.optString("browser_download_url");
                }
                if(url.isEmpty()&&assets!=null)for(int i=0;i<assets.length();i++){
                    JSONObject a=assets.getJSONObject(i);
                    if(a.optString("name").toLowerCase().endsWith(".apk"))
                        url=a.optString("browser_download_url");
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
    /** Fallback when the GitHub API is rate-limited/unreachable: follow the
     *  releases/latest redirect to learn the newest tag. */
    static void fallback(Activity act,Handler h,Callback cb){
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
            String url="https://github.com/Mashrafe0274/MyTheme/releases/download/v"+tag+"/MyTheme.apk";
            h.post(()->cb.onResult("update","",tag,"New version is ready.",url));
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
    public static void downloadAndInstall(Activity act,String url,Msg msg){
        if(url==null||url.isEmpty()){msg.show("Download link not found");return;}
        msg.show("Downloading update…");
        Handler h=new Handler(Looper.getMainLooper());
        new Thread(()->{
            try{
                File out=new File(act.getCacheDir(),"MyTheme.apk");
                HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
                c.setConnectTimeout(15000);c.setReadTimeout(60000);
                try(InputStream in=c.getInputStream();FileOutputStream fos=new FileOutputStream(out)){
                    byte[] buf=new byte[16384];int n;
                    while((n=in.read(buf))!=-1)fos.write(buf,0,n);
                }
                PackageInfo pi=act.getPackageManager().getPackageArchiveInfo(out.getAbsolutePath(),0);
                if(pi==null||!pi.packageName.equals(act.getPackageName())){
                    h.post(()->msg.show("Downloaded file is not valid. Try again."));return;
                }
                Uri uri=new Uri.Builder().scheme("content")
                    .authority(act.getPackageName()+".fileprovider")
                    .appendPath("cache").appendPath(out.getName()).build();
                Intent i=new Intent(Intent.ACTION_VIEW);
                i.setDataAndType(uri,"application/vnd.android.package-archive");
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_ACTIVITY_NEW_TASK);
                h.post(()->act.startActivity(i));
            }catch(Exception e){
                h.post(()->{
                    msg.show("Direct download failed — opening browser download");
                    try{act.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}
                    catch(Exception ignored){msg.show("Download failed. Check internet and try again.");}
                });
            }
        }).start();
    }
}
