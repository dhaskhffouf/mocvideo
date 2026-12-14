package app.mocvideo;

/** Quy tắc thuần Java cho việc báo bản cập nhật: so phiên bản, khi nào kiểm tra lại, khi nào báo thông báo. */
final class UpdatePolicy {
    /** Quay lại app sau ít nhất ngần này thì kiểm tra lại bản mới. */
    static final long RECHECK_INTERVAL_MS = 3L * 60 * 60 * 1000;

    private UpdatePolicy() {
    }

    /** Thẻ phát hành (v4.6) có mới hơn phiên bản đang cài (4.5 hoặc v4.5) không. */
    static boolean isNewerVersion(String remoteTag, String localVersion) {
        if (remoteTag == null || remoteTag.isEmpty()) return false;
        String r = remoteTag.replaceFirst("^[vV]", "").trim();
        String l = localVersion == null ? "0" : localVersion.replaceFirst("^[vV]", "").trim();
        if (r.equalsIgnoreCase(l)) return false;

        String[] rParts = r.split("[^0-9]+");
        String[] lParts = l.split("[^0-9]+");
        int max = Math.max(rParts.length, lParts.length);
        for (int i = 0; i < max; i++) {
            int rv = number(rParts, i);
            int lv = number(lParts, i);
            if (rv > lv) return true;
            if (rv < lv) return false;
        }
        return false;
    }

    private static int number(String[] parts, int i) {
        if (i >= parts.length || parts[i].isEmpty()) return 0;
        try {
            return Integer.parseInt(parts[i]);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Chưa kiểm tra lần nào, đủ giờ, hoặc đồng hồ máy bị lùi thì kiểm tra lại. */
    static boolean shouldRecheck(long nowMs, long lastCheckMs, long intervalMs) {
        if (lastCheckMs <= 0 || nowMs < lastCheckMs) return true;
        return nowMs - lastCheckMs >= intervalMs;
    }

    /** Mỗi phiên bản chỉ báo thông báo hệ thống một lần. */
    static boolean shouldNotify(String tag, String lastNotifiedTag) {
        return tag != null && !tag.isEmpty() && !tag.equals(lastNotifiedTag);
    }
}
