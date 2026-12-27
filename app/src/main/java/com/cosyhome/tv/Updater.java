package com.cosyhome.tv;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Updates without a computer: the repository's GitHub Actions build every change and publish each
 * version of main as a release with its APK (home-famiglia-&lt;version&gt;.apk, tag v&lt;version&gt;).
 * The TV looks at the latest release twice a day; when it is newer than itself it offers it, and
 * Android's own installer asks for the go-ahead on screen. Only an APK signed with the same key as
 * the installed one can replace it, so nobody else can push a version onto the TV.
 */
final class Updater {

    private static final String TAG = "FamigliaUpdate";
    private static final String PREFS = "update";
    private static final long CHECK_EVERY_MS = 12 * 3600_000L;
    private static final int MAX_APK = 30 * 1024 * 1024;

    /** A release newer than this TV's version. */
    static final class Release {
        final int version;
        final String apkUrl;

        Release(int version, String apkUrl) {
            this.version = version;
            this.apkUrl = apkUrl;
        }
    }

    private Updater() {
    }

    static int installedVersion(Context ctx) {
        try {
            PackageInfo info = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28 ? (int) info.getLongVersionCode() : info.versionCode;
        } catch (PackageManager.NameNotFoundException e) {
            return 0;
        }
    }

    static String installedName(Context ctx) {
        try {
            return ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "?";
        }
    }

    /** Whether it is time to look again: twice a day, and never without a repository to look in. */
    static boolean due(Context ctx) {
        if (repo(ctx).isEmpty()) return false;
        return System.currentTimeMillis() - prefs(ctx).getLong("checked", 0) > CHECK_EVERY_MS;
    }

    /**
     * Whether Android will take an update without an OK on screen: from Android 12, when the Home itself installed
     * the version it is running (not adb). Then the twice-a-day check installs a new version on its own.
     */
    static boolean daSola(Context ctx) {
        if (Build.VERSION.SDK_INT < 31) return false;
        try {
            return ctx.getPackageName().equals(ctx.getPackageManager()
                    .getInstallSourceInfo(ctx.getPackageName()).getInstallingPackageName());
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** Whether this version was already offered and put off, so it isn't offered at every return home. */
    static boolean dismissed(Context ctx, int version) {
        return prefs(ctx).getInt("dismissed", 0) >= version;
    }

    static void dismiss(Context ctx, int version) {
        prefs(ctx).edit().putInt("dismissed", version).apply();
    }

    private static String repo(Context ctx) {
        return ctx.getString(R.string.update_repo).trim();
    }

    /** The latest release if it is newer than this TV's version, else null. Off the main thread. */
    static Release check(Context ctx) throws Exception {
        String repo = repo(ctx);
        if (repo.isEmpty()) return null;
        prefs(ctx).edit().putLong("checked", System.currentTimeMillis()).apply();
        HttpURLConnection conn = (HttpURLConnection) new URL("https://api.github.com/repos/" + repo
                + "/releases/latest").openConnection();
        try {
            conn.setConnectTimeout(10_000);
            conn.setReadTimeout(10_000);
            conn.setRequestProperty("Accept", "application/vnd.github+json");
            int code = conn.getResponseCode();
            if (code == 404) return null;                    // no release yet
            if (code != 200) throw new java.io.IOException("HTTP " + code);
            JSONObject release = new JSONObject(read(conn.getInputStream()));
            String digits = release.optString("tag_name", "").replaceAll("[^0-9]", "");
            if (digits.isEmpty()) return null;
            int version = Integer.parseInt(digits);
            if (version <= installedVersion(ctx)) return null;
            JSONArray assets = release.optJSONArray("assets");
            if (assets == null) return null;
            for (int i = 0; i < assets.length(); i++) {
                JSONObject a = assets.getJSONObject(i);
                if (a.optString("name", "").endsWith(".apk")) {
                    return new Release(version, a.getString("browser_download_url"));
                }
            }
            return null;
        } finally {
            conn.disconnect();
        }
    }

    /**
     * Downloads the APK and hands it to Android's installer, which asks on screen. Off the main
     * thread; the outcome arrives at {@link Result}.
     */
    static void install(Context ctx, Release release) throws Exception {
        PackageInstaller installer = ctx.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(ctx.getPackageName());
        // Da Android 12 la Home si aggiorna senza chiedere OK, se è stata lei a installarsi l'ultima volta;
        // se no Android chiede comunque la conferma sullo schermo (STATUS_PENDING_USER_ACTION, sotto).
        if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
        int id = installer.createSession(params);
        try (PackageInstaller.Session session = installer.openSession(id)) {
            HttpURLConnection conn = (HttpURLConnection) new URL(release.apkUrl).openConnection();
            conn.setConnectTimeout(15_000);
            conn.setReadTimeout(30_000);
            conn.setInstanceFollowRedirects(true);
            try (InputStream in = conn.getInputStream(); OutputStream out = session.openWrite("base.apk", 0, -1)) {
                if (conn.getResponseCode() != 200) throw new java.io.IOException("HTTP " + conn.getResponseCode());
                byte[] buf = new byte[64 * 1024];
                long total = 0;
                for (int n; (n = in.read(buf)) > 0; ) {
                    total += n;
                    if (total > MAX_APK) throw new java.io.IOException("APK too large");
                    out.write(buf, 0, n);
                }
                session.fsync(out);
            } finally {
                conn.disconnect();
            }
            Intent done = new Intent(ctx, Result.class);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            PendingIntent pi = PendingIntent.getBroadcast(ctx, id, done, flags);
            session.commit(pi.getIntentSender());
        } catch (Exception e) {
            installer.abandonSession(id);
            throw e;
        }
    }

    /** Where the installer reports: it needs the user's go-ahead, it worked, or why it didn't. */
    public static class Result extends BroadcastReceiver {
        @Override
        public void onReceive(Context ctx, Intent intent) {
            int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
                if (confirm != null) {
                    confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    ctx.startActivity(confirm);
                }
                return;
            }
            if (status == PackageInstaller.STATUS_SUCCESS) return;   // the new version restarts the Home
            String why = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            Log.w(TAG, "update failed: " + status + " " + why);
            int message = status == PackageInstaller.STATUS_FAILURE_CONFLICT
                    || status == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE
                    ? R.string.update_failed_signature : R.string.update_failed;
            Toast.makeText(ctx, message, Toast.LENGTH_LONG).show();
        }
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static String read(InputStream in) throws java.io.IOException {
        try (InputStream is = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            for (int n; (n = is.read(buf)) > 0; ) out.write(buf, 0, n);
            return out.toString("UTF-8");
        }
    }
}
