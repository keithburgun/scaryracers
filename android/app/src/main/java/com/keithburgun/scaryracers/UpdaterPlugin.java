package com.keithburgun.scaryracers;

import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import androidx.core.content.FileProvider;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Downloads a new APK from GitHub Releases and hands it to the Android installer. */
@CapacitorPlugin(name = "ScaryUpdater")
public class UpdaterPlugin extends Plugin {
    private volatile boolean busy = false;

    @PluginMethod
    public void getInfo(PluginCall call) {
        JSObject r = new JSObject();
        try {
            PackageInfo pi = getContext().getPackageManager().getPackageInfo(getContext().getPackageName(), 0);
            r.put("version", pi.versionName);
            r.put("build", Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode);
        } catch (Exception e) {
            r.put("version", "0");
        }
        call.resolve(r);
    }

    @PluginMethod
    public void download(final PluginCall call) {
        final String url = call.getString("url");
        if (url == null) { call.reject("No url"); return; }
        if (busy) { call.reject("Already downloading"); return; }
        busy = true;
        new Thread(() -> {
            try {
                File out = new File(getContext().getCacheDir(), "scary-racers-update.apk");
                URL u = new URL(url);
                HttpURLConnection con = null;
                for (int hops = 0; hops < 6; hops++) {
                    con = (HttpURLConnection) u.openConnection();
                    con.setInstanceFollowRedirects(false);
                    con.setRequestProperty("Accept", "application/octet-stream");
                    con.setConnectTimeout(20000);
                    con.setReadTimeout(30000);
                    int code = con.getResponseCode();
                    if (code >= 300 && code < 400) { u = new URL(u, con.getHeaderField("Location")); con.disconnect(); continue; }
                    if (code != 200) throw new Exception("HTTP " + code);
                    break;
                }
                long total = con.getContentLengthLong(), got = 0;
                int lastPct = -1;
                try (InputStream in = con.getInputStream(); FileOutputStream fo = new FileOutputStream(out)) {
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        fo.write(buf, 0, n);
                        got += n;
                        int pct = total > 0 ? (int) (got * 100 / total) : -1;
                        if (pct != lastPct) {
                            lastPct = pct;
                            JSObject p = new JSObject();
                            p.put("percent", pct);
                            notifyListeners("progress", p);
                        }
                    }
                }
                JSObject r = new JSObject();
                r.put("path", out.getAbsolutePath());
                call.resolve(r);
            } catch (Exception e) {
                call.reject("Download failed: " + e.getMessage());
            } finally {
                busy = false;
            }
        }).start();
    }

    @PluginMethod
    public void flipScreen(PluginCall call) {
        if (getActivity() instanceof MainActivity) {
            final MainActivity m = (MainActivity) getActivity();
            m.runOnUiThread(m::flipScreen);
        }
        call.resolve();
    }

    @PluginMethod
    public void swapScreens(PluginCall call) {
        if (getActivity() instanceof MainActivity) {
            final MainActivity m = (MainActivity) getActivity();
            m.runOnUiThread(m::swapScreens);
        }
        call.resolve();
    }

    @PluginMethod
    public void setDual(PluginCall call) {
        boolean on = Boolean.TRUE.equals(call.getBoolean("on", true));
        MainActivity.dualEnabled = on;
        if (getActivity() instanceof MainActivity) ((MainActivity) getActivity()).setDual(on);
        call.resolve();
    }

    @PluginMethod
    public void exit(PluginCall call) {
        call.resolve();
        if (getActivity() != null) getActivity().finishAndRemoveTask();
    }

    @PluginMethod
    public void canInstall(PluginCall call) {
        JSObject r = new JSObject();
        r.put("allowed", Build.VERSION.SDK_INT < 26 || getContext().getPackageManager().canRequestPackageInstalls());
        call.resolve(r);
    }

    @PluginMethod
    public void openInstallSettings(PluginCall call) {
        if (Build.VERSION.SDK_INT >= 26) {
            Intent i = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getContext().getPackageName()));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(i);
        }
        call.resolve();
    }

    @PluginMethod
    public void install(PluginCall call) {
        File f = new File(getContext().getCacheDir(), "scary-racers-update.apk");
        if (!f.exists()) { call.reject("Nothing downloaded"); return; }
        if (Build.VERSION.SDK_INT >= 26 && !getContext().getPackageManager().canRequestPackageInstalls()) {
            call.reject("NEEDS_PERMISSION");
            return;
        }
        Uri uri = FileProvider.getUriForFile(getContext(), getContext().getPackageName() + ".fileprovider", f);
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(uri, "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        getContext().startActivity(i);
        call.resolve();
    }
}
