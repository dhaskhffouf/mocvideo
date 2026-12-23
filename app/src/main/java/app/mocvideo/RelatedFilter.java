package app.mocvideo;

/**
 * Lọc video gợi ý lạc đề: Facebook và YouTube hay gợi ý đủ thứ (clip bán hàng tiếng Ả Rập, vài giây...) bên cạnh các
 * tập của phim. Chỉ bỏ những cái lạc đề rõ ràng: khác loại chữ với tên video đang xem, hoặc quá ngắn so với video dài.
 * Không dùng Android nên kiểm thử được.
 */
final class RelatedFilter {
    private RelatedFilter() {
    }

    /** Video đang xem dài từ mức này trở lên thì mới lọc theo độ dài. */
    static final long LONG_VIDEO_MS = 20L * 60 * 1000;
    /** Với video dài, gợi ý ngắn hơn mức này là lạc đề. */
    static final long MIN_RELATED_MS = 5L * 60 * 1000;

    static final int UNKNOWN = 0;
    static final int LATIN = 1;
    static final int ARABIC = 2;
    static final int CYRILLIC = 3;
    static final int CJK = 4;
    static final int HANGUL = 5;
    static final int THAI = 6;
    static final int OTHER = 7;

    /** Loại chữ chiếm nhiều nhất trong các chữ cái của tiêu đề; không có chữ cái nào thì {@link #UNKNOWN}. */
    static int script(String title) {
        if (title == null) return UNKNOWN;
        int[] count = new int[OTHER + 1];
        for (int i = 0; i < title.length(); ) {
            int cp = title.codePointAt(i);
            i += Character.charCount(cp);
            if (!Character.isLetter(cp)) continue;
            count[kind(cp)]++;
        }
        int best = UNKNOWN;
        int bestCount = 0;
        for (int k = 1; k < count.length; k++) {
            if (count[k] > bestCount) {
                bestCount = count[k];
                best = k;
            }
        }
        return best;
    }

    private static int kind(int cp) {
        Character.UnicodeScript s;
        try {
            s = Character.UnicodeScript.of(cp);
        } catch (IllegalArgumentException e) {
            return OTHER;
        }
        switch (s) {
            case LATIN:
                return LATIN;
            case ARABIC:
                return ARABIC;
            case CYRILLIC:
                return CYRILLIC;
            case HAN:
            case HIRAGANA:
            case KATAKANA:
                return CJK;
            case HANGUL:
                return HANGUL;
            case THAI:
                return THAI;
            default:
                return OTHER;
        }
    }

    /**
     * Giữ video gợi ý này không? Bỏ khi khác loại chữ với tên video đang xem, hoặc (video đang xem dài từ 20 phút)
     * gợi ý biết độ dài mà ngắn dưới 5 phút. Không rõ loại chữ hay độ dài thì giữ.
     */
    static boolean keep(String currentTitle, long currentDurationMs, String title, long durationMs) {
        int a = script(currentTitle);
        int b = script(title);
        if (a != UNKNOWN && b != UNKNOWN && a != b) return false;
        if (currentDurationMs >= LONG_VIDEO_MS && durationMs > 0 && durationMs < MIN_RELATED_MS) return false;
        return true;
    }
}
