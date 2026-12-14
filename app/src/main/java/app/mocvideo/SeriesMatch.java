package app.mocvideo;

import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Nhận ra hai video có cùng một bộ phim hay không dựa vào các từ khóa của tên phim, không phụ thuộc số tập nằm ở
 * đâu trong tiêu đề ("Hài hước P6: Cuộc sống…", "…Em Bé P6", "P6 Cuộc sống…" đều như nhau).
 * Lớp thuần Java.
 *
 * <p>Cách làm: bỏ hashtag, số tập (ở bất cứ vị trí nào), dấu, emoji và các từ chung chung ("phim", "mới", "full"…),
 * còn lại là các từ đặc trưng. Đếm số từ đặc trưng hai tiêu đề có chung:
 * <ul>
 * <li>{@link #STRONG}: chung từ 3 từ trở lên và từ 70% số từ của tiêu đề ngắn hơn;</li>
 * <li>{@link #WEAK}: chung từ 3 từ trở lên nhưng ít hơn 70%;</li>
 * <li>{@link #NONE}: còn lại.</li>
 * </ul>
 */
final class SeriesMatch {
    static final int NONE = 0;
    static final int WEAK = 1;
    static final int STRONG = 2;

    static final int MIN_SHARED = 3;
    static final double STRONG_RATIO = 0.7;

    private static final Pattern PART = Pattern.compile("(?i)\\b(?:" + FbExtractor.PART_WORDS + ")\\s*\\d+");

    /** Từ quá chung, không giúp phân biệt phim này với phim khác (đã bỏ dấu, chữ thường). */
    private static final Set<String> GENERIC = new HashSet<String>(Arrays.asList(
            "phim", "moi", "full", "hd", "fhd", "vietsub", "thuyet", "minh", "long", "tieng", "tap", "phan", "part",
            "episode", "ep", "hay", "nhat", "xem", "review", "tom", "tat", "tong", "hop", "sieu", "hai", "huoc",
            "hoat", "hinh", "vui", "cuoi", "hot", "viet", "trung", "quoc", "han", "tron", "bo", "va", "cua", "la",
            "co", "cho", "duoc", "mot", "nhung", "cac", "nay", "da", "khi", "voi", "trong", "den", "tu", "ra", "vao",
            "the", "ma", "thi", "nhu", "roi", "luon", "like", "follow", "share", "sub", "and", "of", "in", "to",
            "is"));

    private SeriesMatch() {
    }

    /** Từ (đã bỏ dấu, chữ thường) quá chung chung để dùng làm từ khóa tìm phim. */
    static boolean isGeneric(String flatWord) {
        return flatWord == null || flatWord.length() < 2 || GENERIC.contains(flatWord) || flatWord.matches("\\d+");
    }

    /** Các từ đặc trưng của tiêu đề, không trùng lặp, giữ thứ tự xuất hiện. */
    static Set<String> keywords(String title) {
        Set<String> out = new LinkedHashSet<String>();
        if (title == null) return out;
        // bỏ số tập/mùa/khoảng tập ở bất cứ kiểu ghi nào (xem EpisodeTitle), rồi hashtag
        String s = EpisodeTitle.removeMarkers(title);
        s = s.replaceAll("#\\S+", " ");
        s = PART.matcher(s).replaceAll(" ");
        for (String w : MediaKind.flat(s).trim().split("\\s+")) {
            if (w.length() < 2 || GENERIC.contains(w) || w.matches("\\d+")) continue;
            out.add(w);
        }
        return out;
    }

    /** Mức giống nhau của hai tiêu đề: {@link #NONE}, {@link #WEAK} hoặc {@link #STRONG}. */
    static int level(String currentTitle, String candidateTitle) {
        return levelOfKeywords(keywords(currentTitle), keywords(candidateTitle));
    }

    /** Như {@link #level(String, String)} nhưng đã có sẵn từ khóa, dùng khi so nhiều cặp (không phải tách lại tiêu đề). */
    static int levelOfKeywords(Set<String> a, Set<String> b) {
        int shared = 0;
        for (String w : a) {
            if (b.contains(w)) shared++;
        }
        if (shared < MIN_SHARED) return NONE;
        int shorter = Math.min(a.size(), b.size());
        return shared >= STRONG_RATIO * shorter ? STRONG : WEAK;
    }
}
