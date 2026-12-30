package app.mocvideo;

/** Đếm ngược trước khi tự sang tập tiếp theo: có đếm không, và chữ hiện trên thanh đếm. Không dùng Android. */
final class AutoNextCountdown {
    private AutoNextCountdown() {
    }

    /** Số giây đếm ngược. */
    static final int SECONDS = 5;

    /**
     * Có đếm ngược không. Chỉ khi người dùng bật, app đang hiện trên màn hình và đang ở khung xem đầy đủ hoặc toàn màn
     * hình. Chạy nền, tắt màn hình hay khung nhỏ thì không ai nhìn để bấm Hủy nên chuyển luôn.
     */
    static boolean shouldCount(boolean enabled, boolean appVisible, boolean background, boolean mini) {
        return enabled && appVisible && !background && !mini;
    }

    /** Dòng chữ trên thanh đếm ngược; tên tập rỗng thì chỉ nói "tập tiếp theo". */
    static String label(String nextTitle, int secondsLeft) {
        String t = nextTitle == null ? "" : nextTitle.trim();
        if (t.length() > 40) t = t.substring(0, 39).trim() + "…";
        String what = t.isEmpty() ? "tập tiếp theo" : t;
        return "Tự phát " + what + " sau " + Math.max(0, secondsLeft) + "s";
    }
}
