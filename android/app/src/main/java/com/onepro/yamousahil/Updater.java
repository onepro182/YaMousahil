package com.onepro.yamousahil;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.DialogInterface;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;

/**
 * Mise a jour depuis l'application : telecharge l'APK, verifie sa signature,
 * puis ouvre le programme d'installation Android (aucun telechargement manuel).
 */
public final class Updater {

    public static final String DEFAULT_URL =
            "https://github.com/onepro182/YaMousahil/releases/latest/download/app-release.apk";
    private static final String APK_NAME = "yamousahil-update.apk";

    private static volatile boolean running = false;
    private static volatile String pendingUrl = null;

    private Updater() {}

    /** Point d'entree : bouton de l'app, lien de la page web, ou verification native. */
    public static void start(final Activity act, String url) {
        final String apkUrl = (url == null || url.trim().isEmpty()) ? DEFAULT_URL : url.trim();
        if (running) return;
        pendingUrl = apkUrl;
        // Le passage par les reglages peut tuer le processus : on garde l'URL de cote
        // pour reprendre le telechargement au prochain demarrage (resumePending).
        savePending(act, apkUrl);
        if (needsInstallPermission(act)) {
            askInstallPermission(act);
            return;
        }
        download(act, apkUrl);
    }

    /** Appele depuis MainActivity.onResume : reprend si l'autorisation vient d'etre accordee. */
    public static void onResume(final Activity act) {
        if (running) return;
        String url = pendingUrl;
        if (url == null) return;
        if (needsInstallPermission(act)) return;
        pendingUrl = null;
        download(act, url);
    }

    private static final String PREFS = "ym_updates";
    private static final String KEY_PENDING = "pending_apk_url";

    private static void savePending(Context ctx, String url) {
        try {
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_PENDING, url).apply();
        } catch (Throwable t) { /* rien */ }
    }

    private static void clearPending(Context ctx) {
        try {
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_PENDING).apply();
        } catch (Throwable t) { /* rien */ }
    }

    private static String loadPending(Context ctx) {
        try {
            return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_PENDING, null);
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * Reprise apres redemarrage : l'utilisateur avait lance la mise a jour, l'application
     * est passee par les reglages Android puis le processus a ete tue. Au demarrage
     * suivant, si l'autorisation est accordee, le telechargement reprend tout seul.
     */
    public static void resumePending(final Activity act) {
        if (running) return;
        String url = loadPending(act);
        if (url == null || url.trim().isEmpty()) return;
        if (needsInstallPermission(act)) return;
        pendingUrl = url;
        download(act, url);
    }

    private static boolean needsInstallPermission(Activity act) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false;
        try {
            return !act.getPackageManager().canRequestPackageInstalls();
        } catch (Throwable t) {
            return false;
        }
    }

    private static void askInstallPermission(final Activity act) {
        try {
            new AlertDialog.Builder(act)
                    .setTitle("صلاحية التثبيت")
                    .setMessage("باش يتثبّت التحديث بوحدو، خاصك تسمح لـ«يا مسهّل» باش يثبّت التطبيقات. "
                            + "دوز للخيار اللي غادي يتحل، فعّل «السماح من هاد المصدر»، ورجع للتطبيق.")
                    .setPositiveButton("فتح الإعدادات", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface d, int w) {
                            try {
                                Intent i = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES);
                                i.setData(Uri.parse("package:" + act.getPackageName()));
                                act.startActivity(i);
                            } catch (Throwable t) {
                                try {
                                    act.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES));
                                } catch (Throwable t2) { /* rien */ }
                            }
                        }
                    })
                    .setNegativeButton("إلغاء", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface d, int w) { pendingUrl = null; clearPending(act); }
                    })
                    .show();
        } catch (Throwable t) { /* rien */ }
    }

    private static void download(final Activity act, final String apkUrl) {
        if (running) return;
        running = true;

        final Handler ui = new Handler(Looper.getMainLooper());
        final File dir = new File(act.getCacheDir(), "apk");
        if (!dir.exists()) {
            try { dir.mkdirs(); } catch (Throwable t) { /* rien */ }
        }
        final File out = new File(dir, APK_NAME);

        final ProgressBar bar = new ProgressBar(act, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgress(0);
        final TextView msg = new TextView(act);
        msg.setText("جارٍ تحميل التحديث…");
        msg.setPadding(48, 36, 48, 8);
        final LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(msg);
        box.addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final AlertDialog dlg;
        try {
            dlg = new AlertDialog.Builder(act)
                    .setTitle("تحديث يا مسهّل")
                    .setView(box)
                    .setCancelable(false)
                    .setNegativeButton("إلغاء", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface d, int w) { /* le thread s'arrete seul */ }
                    })
                    .create();
            dlg.show();
        } catch (Throwable t) {
            running = false;
            return;
        }

        new Thread(new Runnable() {
            @Override
            public void run() {
                HttpURLConnection c = null;
                InputStream in = null;
                FileOutputStream fos = null;
                try {
                    c = (HttpURLConnection) new URL(apkUrl).openConnection();
                    c.setConnectTimeout(20000);
                    c.setReadTimeout(40000);
                    c.setInstanceFollowRedirects(true);
                    c.setRequestProperty("User-Agent", "YaMousahil-Updater");
                    int code = c.getResponseCode();
                    if (code != 200) throw new java.io.IOException("HTTP " + code);
                    final int total = c.getContentLength();
                    in = c.getInputStream();
                    fos = new FileOutputStream(out);
                    byte[] buf = new byte[16384];
                    long done = 0;
                    long lastUnknownMark = 0;
                    int n;
                    int lastPct = -1;
                    while ((n = in.read(buf)) > 0) {
                        fos.write(buf, 0, n);
                        done += n;
                        if (total <= 0 && done - lastUnknownMark >= 262144L) {
                            lastUnknownMark = done;
                            final long kb = done / 1024;
                            ui.post(new Runnable() {
                                @Override public void run() { msg.setText("جارٍ تحميل التحديث… " + kb + " كيلوبايت"); }
                            });
                        }
                        if (total > 0) {
                            int pct = (int) (done * 100 / total);
                            if (pct != lastPct) {
                                lastPct = pct;
                                final int p = pct;
                                ui.post(new Runnable() {
                                    @Override public void run() {
                                        bar.setProgress(p);
                                        msg.setText("جارٍ تحميل التحديث… " + p + "%");
                                    }
                                });
                            }
                        }
                    }
                    fos.flush();
                    fos.close();
                    fos = null;

                    final String err = verify(act, out);
                    if (err != null) throw new IllegalStateException(err);
                    clearPending(act);

                    ui.post(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                msg.setText("تم التحميل — جارٍ التنصيب…");
                                bar.setProgress(100);
                            } catch (Throwable t) { /* rien */ }
                            install(act, out, new Runnable() {
                                @Override public void run() {
                                    try { dlg.dismiss(); } catch (Throwable t) { /* rien */ }
                                }
                            });
                        }
                    });
                } catch (final Throwable t) {
                    ui.post(new Runnable() {
                        @Override
                        public void run() {
                            try { dlg.dismiss(); } catch (Throwable t2) { /* rien */ }
                            String m = t.getMessage();
                            if (m == null || m.trim().isEmpty()) m = t.getClass().getSimpleName();
                            try {
                                new AlertDialog.Builder(act)
                                        .setTitle("تعذر التحديث")
                                        .setMessage(m)
                                        .setPositiveButton("حسناً", null)
                                        .show();
                            } catch (Throwable t3) { /* rien */ }
                        }
                    });
                } finally {
                    running = false;
                    try { if (in != null) in.close(); } catch (Exception e) { /* rien */ }
                    try { if (fos != null) fos.close(); } catch (Exception e) { /* rien */ }
                    if (c != null) c.disconnect();
                }
            }
        }).start();
    }

    /** Verifie que le fichier est bien notre application, signee avec la meme cle, et plus recente. */
    private static String verify(Activity act, File apk) {
        try {
            PackageManager pm = act.getPackageManager();
            PackageInfo info = pm.getPackageArchiveInfo(apk.getAbsolutePath(), PackageManager.GET_SIGNATURES);
            if (info == null) return "الملف اللي تحمّل ماشي تطبيق صالح";
            if (!act.getPackageName().equals(info.packageName)) return "هاد الملف ماشي هو تطبيق يا مسهّل";
            PackageInfo self = pm.getPackageInfo(act.getPackageName(), PackageManager.GET_SIGNATURES);
            String a = signerOf(info);
            String b = signerOf(self);
            if (a == null || b == null || !a.equals(b)) return "توقيع التطبيق ما كايتطابقش مع النسخة المثبتة";
            long newCode = (Build.VERSION.SDK_INT >= 28) ? info.getLongVersionCode() : info.versionCode;
            long curCode = (Build.VERSION.SDK_INT >= 28) ? self.getLongVersionCode() : self.versionCode;
            if (newCode <= curCode) return "ما كاينش إصدار جديد دابا";
            return null;
        } catch (Throwable t) {
            return "تعذر التحقق من الملف: " + t.getMessage();
        }
    }

    private static String signerOf(PackageInfo info) {
        try {
            Signature[] sigs = info.signatures;
            if (sigs == null || sigs.length == 0) return null;
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] h = md.digest(sigs[0].toByteArray());
            StringBuilder sb = new StringBuilder();
            for (byte b : h) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    private static void showError(Activity act, String text) {
        try {
            new AlertDialog.Builder(act)
                    .setTitle("تعذّر التنصيب")
                    .setMessage(text)
                    .setPositiveButton("حسناً", null)
                    .show();
        } catch (Throwable ignored) { }
    }

    /** Session du systeme : l'installateur recoit l'APK sans URI de notre fournisseur. */
    private static void installViaSession(Activity act, File apk) throws Exception {
        PackageInstaller pi = act.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams sp =
                new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        if (Build.VERSION.SDK_INT >= 31) {
            sp.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED);
        }
        int sessionId = pi.createSession(sp);
        PackageInstaller.Session session = null;
        FileInputStream in = null;
        java.io.OutputStream outS = null;
        try {
            session = pi.openSession(sessionId);
            in = new FileInputStream(apk);
            outS = session.openWrite("base.apk", 0, apk.length());
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) outS.write(buf, 0, n);
            session.fsync(outS);
            outS.close();
            outS = null;
            in.close();
            in = null;

            Intent result = new Intent(act, InstallResultReceiver.class);
            result.setPackage(act.getPackageName());
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 31) flags |= PendingIntent.FLAG_MUTABLE;
            PendingIntent pending = PendingIntent.getBroadcast(act, sessionId, result, flags);
            session.commit(pending.getIntentSender());
        } catch (Throwable t) {
            try { if (session != null) session.abandon(); } catch (Throwable ignored) { }
            throw t;
        } finally {
            try { if (outS != null) outS.close(); } catch (Exception ignored) { }
            try { if (in != null) in.close(); } catch (Exception ignored) { }
            try { if (session != null) session.close(); } catch (Exception ignored) { }
        }
    }

    /**
     * Installation. Deux chemins, dans cet ordre :
     * 1) PackageInstaller : le systeme copie l'APK dans sa propre session, aucun content://
     *    n'est partage avec l'installateur. C'est le chemin qui resiste aux ROM (MIUI, ColorOS)
     *    qui refusent silencieusement les URI de fournisseurs tiers.
     * 2) ACTION_VIEW + content:// (ClipData pour la permission), si la session echoue.
     * En dernier recours on ouvre le telechargement dans le navigateur, jamais le silence.
     */
    private static void install(final Activity act, File apk, final Runnable done) {
        String sessionError = null;
        if (Build.VERSION.SDK_INT >= 21) {
            try {
                installViaSession(act, apk);
                if (done != null) done.run();
                return;
            } catch (Throwable t) {
                sessionError = t.getClass().getSimpleName() + ": " + t.getMessage();
            }
        }
        try {
            Uri uri = ApkProvider.uriFor(apk);
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            // Certains ROM (MIUI, ColorOS) ne propagent pas la permission de lecture via
            // setData seul : le ClipData la transporte explicitement.
            try { i.setClipData(ClipData.newRawUri("", uri)); } catch (Throwable ignored) { }
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            act.startActivity(i);
            if (done != null) done.run();
        } catch (Throwable t) {
            if (done != null) done.run();
            if (sessionError != null) {
                // les deux chemins ont echoue : on le dit, avec le detail
                showError(act, "تعذّر فتح مثبّت أندرويد.\n" + sessionError + "\n" + t.getClass().getSimpleName() + ": " + t.getMessage());
                return;
            }
            try {
                new AlertDialog.Builder(act)
                        .setTitle("تعذر فتح المثبّت")
                        .setMessage(String.valueOf(t.getMessage()))
                        .setPositiveButton("حسناً", null)
                        .show();
            } catch (Throwable t2) { /* rien */ }
        }
    }
}
