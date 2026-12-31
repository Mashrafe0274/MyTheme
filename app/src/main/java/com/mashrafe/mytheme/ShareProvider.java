package com.mashrafe.mytheme;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.List;

/** Read-only provider serving cache/files files (update APK). */
public class ShareProvider extends ContentProvider {
    @Override public boolean onCreate(){return true;}
    private File resolve(Uri uri){
        if(getContext()==null||uri==null)return null;
        List<String> seg=uri.getPathSegments();
        if(seg==null||seg.size()!=2)return null;
        String name=seg.get(1);
        if(name.isEmpty()||name.contains("/")||name.contains("\\")||name.equals(".."))return null;
        File root=seg.get(0).equals("cache")?getContext().getCacheDir()
            :seg.get(0).equals("files")?getContext().getFilesDir():null;
        if(root==null)return null;
        try{
            File f=new File(root,name);
            if(!f.isFile())return null;
            return f.getCanonicalPath().startsWith(root.getCanonicalPath()+File.separator)?f:null;
        }catch(Exception e){return null;}
    }
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        if(mode!=null&&!mode.equals("r")&&!mode.equals("rt"))
            throw new FileNotFoundException("read-only");
        File f=resolve(uri);
        if(f==null)throw new FileNotFoundException(String.valueOf(uri));
        return ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public String getType(Uri uri){
        String n=uri==null?"":String.valueOf(uri.getLastPathSegment());
        return n.endsWith(".apk")?"application/vnd.android.package-archive":n.endsWith(".jpg")?"image/jpeg":"application/octet-stream";
    }
    @Override public Cursor query(Uri u,String[] projection,String s,String[] a,String o){
        File f=resolve(u);if(f==null)return null;
        String[] cols=projection!=null&&projection.length>0?projection
            :new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
        MatrixCursor c=new MatrixCursor(cols);
        Object[] row=new Object[cols.length];
        for(int i=0;i<cols.length;i++){
            if(OpenableColumns.DISPLAY_NAME.equals(cols[i]))row[i]=f.getName();
            else if(OpenableColumns.SIZE.equals(cols[i]))row[i]=f.length();
        }
        c.addRow(row);return c;
    }
    @Override public Uri insert(Uri u,ContentValues v){return null;}
    @Override public int delete(Uri u,String s,String[] a){return 0;}
    @Override public int update(Uri u,ContentValues v,String s,String[] a){return 0;}
}
