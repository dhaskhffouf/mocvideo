package app.mocvideo;

import org.json.JSONException;
import org.json.JSONObject;

/** Nội dung file version.json trên GitHub. */
final class UpdateInfo {
    /** Chỉ chấp nhận APK nằm trong mục Releases của chính kho này. */
    static final String APK_PREFIX = "https://github.com/dhaskhffouf/mocvideo/releases/download/";

    final int versionCode;
    final String versionName, apkUrl, notes;

    private UpdateInfo(int versionCode, String versionName, String apkUrl, String notes) {
        this.versionCode = versionCode;
        this.versionName = versionName;
        this.apkUrl = apkUrl;
        this.notes = notes;
    }

    static UpdateInfo parse(String json) throws JSONException {
        JSONObject o = new JSONObject(json.replace("﻿", ""));   // Notepad có thể thêm BOM
        String url = o.getString("apkUrl").trim();
        if (!url.regionMatches(true, 0, APK_PREFIX, 0, APK_PREFIX.length())) {
            throw new JSONException("apkUrl phải bắt đầu bằng " + APK_PREFIX);
        }
        return new UpdateInfo(o.getInt("versionCode"), o.getString("versionName"), url, o.optString("notes"));
    }

    boolean newerThan(int installedCode) {
        return versionCode > installedCode;
    }
}
