package app.mocvideo;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Các câu tìm kiếm dùng để tìm tập kế tiếp của một series trên Facebook/YouTube, theo thứ tự thử:
 * <ol>
 * <li>tên phim (tên gốc, đã bỏ số tập);</li>
 * <li>3–4 từ khóa đầu của tên (bỏ các từ chung như "phim", "full", số);</li>
 * <li>"tên + tập N+1" (chỉ khi tiêu đề có số tập);</li>
 * <li>tên không dấu.</li>
 * </ol>
 * Quét sâu (nút "Quét lại") thêm các cách ghi khác ("phần N+1", "ep N+1", bỏ qua một tập, kèm mùa, tiêu đề đầy đủ).
 * Lớp thuần Java.
 */
final class SeriesQueries {
    /** Số lần gọi mạng tối đa của một lần quét thường. */
    static final int NORMAL_CALLS = 4;
    /** Số lần gọi mạng tối đa của quét sâu. */
    static final int DEEP_CALLS = 8;

    private static final int MAX_KEYWORDS = 4;
    private static final int MAX_FULL = 80;

    private SeriesQueries() {
    }

    /** Danh sách câu tìm theo thứ tự thử, không trùng nhau; rỗng nếu tên phim quá ngắn để tìm. */
    static List<String> build(String currentTitle, boolean deep) {
        List<String> out = new ArrayList<String>();
        EpisodeTitle cur = EpisodeTitle.parse(currentTitle);
        String base = cur.queryBase;
        if (MediaKind.flat(base).trim().length() < 4) return out;

        Map<String, String> unique = new LinkedHashMap<String, String>();
        add(unique, base);
        String keywords = keywordQuery(base);
        add(unique, keywords);

        boolean hasNext = cur.episode > 0 && !cur.finalEp;
        int next = cur.episodeEnd + 1;
        if (hasNext) add(unique, base + " tập " + next);
        String plain = noAccents(base);
        add(unique, plain);

        if (deep) {
            if (hasNext) {
                add(unique, base + " phần " + next);
                add(unique, base + " ep " + next);
                if (keywords != null) add(unique, keywords + " tập " + next);
                add(unique, plain + " tap " + next);
                add(unique, base + " tập " + (next + 1)); // phòng tập kế tiếp chưa được đăng
                if (cur.season > 0) add(unique, base + " mùa " + cur.season + " tập " + next);
            }
            add(unique, fullTitle(currentTitle));
        }
        out.addAll(unique.values());
        return out;
    }

    /** Câu tìm "tập kế tiếp" riêng cho tiêu đề này, null nếu không có số tập hoặc đã là tập cuối. */
    static String nextEpisodeQuery(String currentTitle) {
        EpisodeTitle cur = EpisodeTitle.parse(currentTitle);
        if (cur.episode <= 0 || cur.finalEp || MediaKind.flat(cur.queryBase).trim().length() < 4) return null;
        return cur.queryBase + " tập " + (cur.episodeEnd + 1);
    }

    /**
     * 3–4 từ đặc trưng nhất của tên (bỏ từ chung chung như "phim", "full", số), giữ thứ tự gốc và giữ dấu.
     * Null khi tên có ít hơn 3 từ đặc trưng (khi đó chính tên đã là câu tìm ngắn gọn rồi).
     */
    static String keywordQuery(String base) {
        if (base == null) return null;
        List<String> words = new ArrayList<String>();
        java.util.Set<String> seen = new java.util.HashSet<String>();
        for (String raw : base.split("\\s+")) {
            String w = raw.replaceAll("^[^\\p{L}\\p{N}]+|[^\\p{L}\\p{N}]+$", "");
            if (w.length() == 0) continue;
            String flat = MediaKind.flat(w).trim();
            if (SeriesMatch.isGeneric(flat) || !seen.add(flat)) continue;
            words.add(w);
        }
        if (words.size() < 3) return null;
        // các từ đầu tiêu đề thường là tên phim; lấy tối đa MAX_KEYWORDS từ đặc trưng đầu tiên
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < words.size() && i < MAX_KEYWORDS; i++) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(words.get(i));
        }
        return sb.toString();
    }

    /** Bỏ dấu tiếng Việt ("Tập" thành "Tap", "Đế" thành "De"). */
    static String noAccents(String s) {
        if (s == null) return "";
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "")
                .replace('đ', 'd').replace('Đ', 'D');
    }

    private static String fullTitle(String title) {
        if (title == null) return null;
        String s = EpisodeTitle.removeMarkers(title).replaceAll("#\\S+", " ")
                .replaceAll("[\\p{So}\\p{Sk}]+", " ").replaceAll("\\s+", " ").trim();
        return s.length() > MAX_FULL ? s.substring(0, MAX_FULL).trim() : s;
    }

    private static void add(Map<String, String> unique, String query) {
        if (query == null) return;
        String q = query.replaceAll("[,;:!?|\"“”]+", " ").replaceAll("\\s+", " ").trim();
        if (q.length() < 4) return;
        String key = q.toLowerCase(Locale.ROOT);
        if (!unique.containsKey(key)) unique.put(key, q);
    }
}
