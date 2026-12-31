package com.duel.forms;

import android.app.PendingIntent;
import android.content.*;
import android.content.pm.PackageInstaller;
import android.os.*;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.Locale;

/** Receives installer callbacks through a private, explicit broadcast. UI state is main-thread only. */
public final class AppUpdate extends BroadcastReceiver {
    private static EditorActivity foreground;
    private static Intent confirmation;
    private static String status;
    private static boolean active;

    static boolean active() { return active; }
    static void attach(EditorActivity activity) { foreground=activity; render(); }
    static void detach(EditorActivity activity) { if(foreground==activity) foreground=null; }
    private static void render() {
        if(foreground==null) return;
        if(status!=null) foreground.updateMessage(status);
        if(confirmation!=null) {
            Intent prompt=confirmation;
            confirmation=null;
            try { foreground.startActivity(prompt); }
            catch(ActivityNotFoundException e) { finish("Android could not open the installer. Try again."); }
        }
    }
    private static void finish(String message) {
        active=false;
        status=message;
        render();
        if(foreground!=null) status=null;
    }
    @Override public void onReceive(Context context,Intent result) {
        int code=result.getIntExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_FAILURE);
        if(code==PackageInstaller.STATUS_PENDING_USER_ACTION) {
            confirmation=result.getParcelableExtra(Intent.EXTRA_INTENT);
            if(confirmation==null) { finish("Android did not return an installation prompt."); return; }
            active=true;
            status="Confirm the update in Android.";
            render();
        } else if(code==PackageInstaller.STATUS_SUCCESS) {
            finish("Update installed.");
        } else if(code==PackageInstaller.STATUS_FAILURE_ABORTED) {
            finish("Update canceled. You can check again any time.");
        } else {
            finish("Android could not install the update. "+result.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
        }
    }
    static void install(Context context,String url,String digest) {
        if(active) return;
        active=true;
        status="Downloading and verifying the update…";
        render();
        Context app=context.getApplicationContext();
        new Thread(() -> {
            try { stage(app,url,digest); }
            catch(Exception e) {
                new Handler(Looper.getMainLooper()).post(() -> finish("Update failed. "+e.getMessage()));
            }
        }).start();
    }
    private static void stage(Context app,String url,String expected) throws Exception {
        PackageInstaller installer=app.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params=new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(app.getPackageName());
        if(Build.VERSION.SDK_INT>=31)
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
        int id=installer.createSession(params);
        boolean committed=false;
        try(PackageInstaller.Session session=installer.openSession(id)) {
            HttpURLConnection connection=(HttpURLConnection)new URL(url).openConnection();
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(30000);
            MessageDigest hasher=MessageDigest.getInstance("SHA-256");
            try(InputStream in=connection.getInputStream(); OutputStream out=session.openWrite("base.apk",0,-1)) {
                byte[] buffer=new byte[16384]; int count; long size=0;
                while((count=in.read(buffer))!=-1) {
                    size+=count;
                    if(size>128L*1024*1024) throw new IOException("Release exceeds the size limit.");
                    hasher.update(buffer,0,count); out.write(buffer,0,count);
                }
                session.fsync(out);
            } finally { connection.disconnect(); }
            StringBuilder actual=new StringBuilder("sha256:");
            for(byte b:hasher.digest()) actual.append(String.format(Locale.ROOT,"%02x",b&255));
            if(!actual.toString().equalsIgnoreCase(expected)) throw new IOException("Release checksum does not match.");
            Intent callback=new Intent(app,AppUpdate.class).setAction("com.duel.forms.UPDATE_RESULT");
            int flags=PendingIntent.FLAG_UPDATE_CURRENT;
            if(Build.VERSION.SDK_INT>=31) flags|=PendingIntent.FLAG_MUTABLE;
            session.commit(PendingIntent.getBroadcast(app,id,callback,flags).getIntentSender());
            committed=true;
        } finally {
            if(!committed) installer.abandonSession(id);
        }
    }
}
