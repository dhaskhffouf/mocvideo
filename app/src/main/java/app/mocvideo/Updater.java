package app.mocvideo;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.os.Build;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Kiểm tra bản mới trên GitHub, tải APK và giao cho trình cài đặt của Android. */
final class Updater {
    static final String VERSION_URL = "https://raw.githubusercontent.com/dhaskhffouf/mocvideo/main/version.json";

    private static boolean busy;   // chỉ đọc/ghi trên luồng giao diện

    static String installedName(Context context) {
        try {
            return context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "?";
        }
    }

    private static int installedCode(Context context) {
        try {
            return context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionCode;
        } catch (PackageManager.NameNotFoundException e) {
            return Integer.MAX_VALUE;
        }
    }

    /** askedByUser = false: kiểm tra ngầm, chỉ lên tiếng khi có bản mới. */
    static void check(final Activity activity, final boolean askedByUser) {
        if (busy) return;
        busy = true;
        if (askedByUser) Toast.makeText(activity, "Đang kiểm tra bản mới…", Toast.LENGTH_SHORT).show();
        new Thread() {
            @Override
            public void run() {
                UpdateInfo result = null;
                String error = null;
                try {
                    result = UpdateInfo.parse(read(VERSION_URL));
                } catch (Exception e) {
                    error = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
                }
                final UpdateInfo info = result;
                final String problem = error;
                activity.runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        busy = false;
                        if (activity.isFinishing() || activity.isDestroyed()) return;
                        if (info == null) {
                            if (askedByUser) message(activity, "Không kiểm tra được", problem);
                        } else if (info.newerThan(installedCode(activity))) {
                            offer(activity, info);
                        } else if (askedByUser) {
                            Toast.makeText(activity, "Bạn đang dùng bản mới nhất (" + installedName(activity) + ")",
                                    Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }
        }.start();
    }

    private static String read(String address) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        try {
            c.setConnectTimeout(15000);
            c.setReadTimeout(15000);
            c.setUseCaches(false);
            int code = c.getResponseCode();
            if (code == 404) throw new IOException("Không thấy version.json (hoặc kho GitHub đang riêng tư).");
            if (code != 200) throw new IOException("GitHub trả về mã lỗi " + code);
            InputStream in = c.getInputStream();
            try {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) > 0 && out.size() < 65536) out.write(buf, 0, n);
                return out.toString("UTF-8");
            } finally {
                in.close();
            }
        } finally {
            c.disconnect();
        }
    }

    private static void offer(final Activity activity, final UpdateInfo info) {
        new AlertDialog.Builder(activity)
                .setTitle("Có bản mới " + info.versionName)
                .setMessage("Bạn đang dùng bản " + installedName(activity) + "."
                        + (info.notes.length() > 0 ? "\n\n" + info.notes : ""))
                .setNegativeButton("Để sau", null)
                .setPositiveButton("Cập nhật", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        download(activity, info);
                    }
                })
                .show();
    }

    private static void download(final Activity activity, final UpdateInfo info) {
        busy = true;
        final AlertDialog progress = new AlertDialog.Builder(activity)
                .setTitle("Đang tải bản " + info.versionName)
                .setMessage("0%")
                .setCancelable(false)
                .show();
        new Thread() {
            @Override
            public void run() {
                String error = null;
                File apk = new File(activity.getCacheDir(), "update.apk");
                try {
                    Http.download(info.apkUrl, apk, new Http.Progress() {
                        private long shown = -1;

                        @Override
                        public void update(long done, long total) {
                            final long percent = total > 0 ? done * 100 / total : 0;
                            if (percent == shown) return;
                            shown = percent;
                            activity.runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    progress.setMessage(percent + "%");
                                }
                            });
                        }
                    });
                    install(activity.getApplicationContext(), apk);
                } catch (Exception e) {
                    error = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
                } finally {
                    apk.delete();   // trình cài đặt đã có bản sao riêng
                }
                final String problem = error;
                activity.runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        busy = false;
                        if (activity.isDestroyed()) return;
                        progress.dismiss();
                        if (problem != null) message(activity, "Cập nhật lỗi", problem);
                    }
                });
            }
        }.start();
    }

    private static void install(Context context, File apk) throws IOException {
        PackageInstaller installer = context.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params =
                new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(context.getPackageName());   // không cho cài nhầm app khác
        int id = installer.createSession(params);
        PackageInstaller.Session session = installer.openSession(id);
        boolean committed = false;
        try {
            OutputStream out = session.openWrite("base.apk", 0, apk.length());
            InputStream in = new FileInputStream(apk);
            try {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                session.fsync(out);
            } finally {
                in.close();
                out.close();
            }
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            // FLAG_MUTABLE (Android 12+): trình cài đặt cần ghi kết quả vào intent
            if (Build.VERSION.SDK_INT >= 31) flags |= 0x02000000;
            PendingIntent status = PendingIntent.getBroadcast(context, id,
                    new Intent(context, UpdateReceiver.class), flags);
            session.commit(status.getIntentSender());
            committed = true;
        } finally {
            if (!committed) session.abandon();
            session.close();
        }
    }

    private static void message(Activity activity, String title, String text) {
        new AlertDialog.Builder(activity).setTitle(title).setMessage(text).setPositiveButton("Đóng", null).show();
    }
}
