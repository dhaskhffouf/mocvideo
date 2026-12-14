package app.mocvideo;

/** Phân loại video trong thư viện theo mức đã xem. Lớp thuần Java. */
final class LibraryFilter {
    static final int ALL = 0, UNFINISHED = 1, FINISHED = 2;
    /** Xem từ mức này của thời lượng trở lên thì coi là đã xem xong. */
    static final double DONE_RATIO = 0.95;

    private LibraryFilter() {
    }

    /** Đã xem xong: biết thời lượng và vị trí đã tới 95% trở lên. Không biết thời lượng thì chưa xong. */
    static boolean isFinished(int positionMs, int durationMs) {
        return durationMs > 0 && positionMs >= DONE_RATIO * durationMs;
    }

    static boolean matches(int mode, int positionMs, int durationMs) {
        if (mode == FINISHED) return isFinished(positionMs, durationMs);
        if (mode == UNFINISHED) return !isFinished(positionMs, durationMs);
        return true;
    }
}
