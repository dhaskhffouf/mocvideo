package app.mocvideo;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Kiểm tra và cài đặt bản cập nhật mới từ GitHub Releases (dhaskhffouf/mocvideo). */
public final class Updater {

    private static final String LATEST_RELEASE_API =
            "https://api.github.com/repos/dhaskhffouf/mocvideo/releases/latest";

    public static String currentVersionName(Activity activity) {
        try {
            PackageInfo info = activity.getPackageManager()
                    .getPackageInfo(activity.getPackageName(), 0);
            return info.versionName != null ? info.versionName : "1.0";
        } catch (Exception e) {
            return "1.0";
        }
    }

    public static void check(final Activity activity, final boolean manual) {
        final Handler handler = new Handler(Looper.getMainLooper());
        if (manual) {
            Toast.makeText(activity, "Đang kiểm tra bản cập nhật…", Toast.LENGTH_SHORT).show();
        }
        new Thread() {
            @Override
            public void run() {
                try {
                    HttpURLConnection conn = (HttpURLConnection) new URL(LATEST_RELEASE_API).openConnection();
                    conn.setConnectTimeout(10000);
                    conn.setReadTimeout(15000);
                    conn.setRequestProperty("Accept", "application/vnd.github+json");
                    conn.setRequestProperty("User-Agent", "MocVideo-Android");

                    if (conn.getResponseCode() != 200) {
                        if (manual) {
                            handler.post(new Runnable() {
                                @Override
                                public void run() {
                                    if (!activity.isFinishing()) {
                                        Toast.makeText(activity, "Không kiểm tra được cập nhật lúc này.", Toast.LENGTH_SHORT).show();
                                    }
                                }
                            });
                        }
                        return;
                    }

                    InputStream in = conn.getInputStream();
                    ByteArrayOutputStream buf = new ByteArrayOutputStream();
                    byte[] tmp = new byte[4096];
                    int n;
                    while ((n = in.read(tmp)) != -1) buf.write(tmp, 0, n);
                    in.close();

                    JSONObject json = new JSONObject(buf.toString("UTF-8"));
                    final String tagName = json.optString("tag_name", "").trim();
                    final String notes = json.optString("body", "").trim();
                    JSONArray assets = json.optJSONArray("assets");
                    String foundApkUrl = null;
                    if (assets != null) {
                        for (int i = 0; i < assets.length(); i++) {
                            JSONObject asset = assets.optJSONObject(i);
                            if (asset == null) continue;
                            String name = asset.optString("name", "");
                            if (name.endsWith(".apk")) {
                                foundApkUrl = asset.optString("browser_download_url", null);
                                break;
                            }
                        }
                    }

                    final String apkUrl = foundApkUrl;
                    final String currentVer = currentVersionName(activity);

                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (activity.isFinishing()) return;
                            if (apkUrl == null || !isNewerVersion(tagName, currentVer)) {
                                if (manual) {
                                    Toast.makeText(activity,
                                            "Đang dùng bản mới nhất (" + currentVer + ")",
                                            Toast.LENGTH_SHORT).show();
                                }
                                return;
                            }
                            showUpdateDialog(activity, tagName, currentVer, notes, apkUrl);
                        }
                    });
                } catch (Exception e) {
                    if (manual) {
                        handler.post(new Runnable() {
                            @Override
                            public void run() {
                                if (!activity.isFinishing()) {
                                    Toast.makeText(activity, "Lỗi mạng khi kiểm tra cập nhật.", Toast.LENGTH_SHORT).show();
                                }
                            }
                        });
                    }
                }
            }
        }.start();
    }

    private static boolean isNewerVersion(String remoteTag, String localVersion) {
        if (remoteTag == null || remoteTag.isEmpty()) return false;
        String r = remoteTag.replaceFirst("^[vV]", "").trim();
        String l = localVersion == null ? "0" : localVersion.replaceFirst("^[vV]", "").trim();
        if (r.equalsIgnoreCase(l)) return false;

        String[] rParts = r.split("[^0-9]+");
        String[] lParts = l.split("[^0-9]+");
        int max = Math.max(rParts.length, lParts.length);
        for (int i = 0; i < max; i++) {
            int rv = i < rParts.length && !rParts[i].isEmpty() ? Integer.parseInt(rParts[i]) : 0;
            int lv = i < lParts.length && !lParts[i].isEmpty() ? Integer.parseInt(lParts[i]) : 0;
            if (rv > lv) return true;
            if (rv < lv) return false;
        }
        return false;
    }

    private static void showUpdateDialog(final Activity activity, final String newVersion,
                                         String currentVersion, String notes, final String apkUrl) {
        String msg = "Phiên bản hiện tại: " + currentVersion
                + "\nPhiên bản mới: " + newVersion;
        if (notes != null && !notes.isEmpty()) {
            msg += "\n\nNội dung mới:\n" + notes;
        }
        new AlertDialog.Builder(activity)
                .setTitle("Có bản cập nhật mới (" + newVersion + ")")
                .setMessage(msg)
                .setNegativeButton("Để sau", null)
                .setPositiveButton("Cập nhật ngay", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        downloadAndInstall(activity, newVersion, apkUrl);
                    }
                })
                .show();
    }

    private static void downloadAndInstall(final Activity activity, String version, final String apkUrl) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && !activity.getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(activity, "Hãy cấp quyền cài đặt ứng dụng không rõ nguồn gốc rồi bấm cập nhật lại.", Toast.LENGTH_LONG).show();
            Intent permIntent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + activity.getPackageName()));
            activity.startActivity(permIntent);
            return;
        }

        final ProgressDialog progress = new ProgressDialog(activity);
        progress.setTitle("Đang tải bản cập nhật " + version);
        progress.setMessage("Vui lòng chờ…");
        progress.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        progress.setMax(100);
        progress.setCancelable(false);
        progress.show();

        final Handler handler = new Handler(Looper.getMainLooper());
        new Thread() {
            @Override
            public void run() {
                File updateDir = new File(activity.getCacheDir(), "updates");
                if (!updateDir.exists()) updateDir.mkdirs();
                final File apkFile = new File(updateDir, "mocvideo-update.apk");
                if (apkFile.exists()) apkFile.delete();

                try {
                    HttpURLConnection conn = (HttpURLConnection) new URL(apkUrl).openConnection();
                    conn.setInstanceFollowRedirects(true);
                    conn.setConnectTimeout(15000);
                    conn.setReadTimeout(30000);
                    conn.setRequestProperty("User-Agent", "MocVideo-Android");

                    final int total = conn.getContentLength();
                    InputStream in = conn.getInputStream();
                    FileOutputStream out = new FileOutputStream(apkFile);
                    byte[] buf = new byte[8192];
                    int downloaded = 0;
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        out.write(buf, 0, n);
                        downloaded += n;
                        if (total > 0) {
                            final int pct = (int) (downloaded * 100L / total);
                            handler.post(new Runnable() {
                                @Override
                                public void run() {
                                    if (progress.isShowing()) progress.setProgress(pct);
                                }
                            });
                        }
                    }
                    out.flush();
                    out.close();
                    in.close();

                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (progress.isShowing()) progress.dismiss();
                            if (!activity.isFinishing()) {
                                installApk(activity, apkFile);
                            }
                        }
                    });
                } catch (final Exception e) {
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (progress.isShowing()) progress.dismiss();
                            if (!activity.isFinishing()) {
                                Toast.makeText(activity, "Tải bản cập nhật thất bại: " + e.getMessage(), Toast.LENGTH_LONG).show();
                            }
                        }
                    });
                }
            }
        }.start();
    }

    private static void installApk(Activity activity, File apkFile) {
        try {
            Uri uri;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                String authority = findFileProviderAuthority(activity);
                uri = buildCacheContentUri(authority, apkFile, activity.getCacheDir());
            } else {
                uri = Uri.fromFile(apkFile);
            }
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, "application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            activity.startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(activity, "Không mở được bộ cài đặt: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private static Uri buildCacheContentUri(String authority, File file, File cacheDir) {
        String cachePath = cacheDir.getAbsolutePath();
        String filePath = file.getAbsolutePath();
        String relPath = filePath.startsWith(cachePath)
                ? filePath.substring(cachePath.length())
                : "/" + file.getName();
        if (!relPath.startsWith("/")) relPath = "/" + relPath;
        return new Uri.Builder()
                .scheme("content")
                .authority(authority)
                .encodedPath("/cache" + relPath)
                .build();
    }

    private static String findFileProviderAuthority(Activity activity) {
        try {
            PackageInfo info = activity.getPackageManager()
                    .getPackageInfo(activity.getPackageName(), PackageManager.GET_PROVIDERS);
            if (info.providers != null) {
                for (ProviderInfo p : info.providers) {
                    if (p.authority != null && !p.authority.isEmpty()) {
                        return p.authority.split(";")[0];
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return activity.getPackageName() + ".fileprovider";
    }
}