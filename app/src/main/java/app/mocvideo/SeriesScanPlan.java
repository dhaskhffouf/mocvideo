package app.mocvideo;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Phần tính toán của việc tìm các phần còn lại của phim, không dùng Android nên kiểm thử được:
 * câu tìm bổ sung (tập trước, kèm tên kênh), nhận ra tập trước đã thấy chưa, danh sách tập còn thiếu,
 * bộ lọc hiển thị (cùng kênh, ẩn video quá ngắn) và chọn danh sách phát (playlist) đúng của phim.
 */
final class SeriesScanPlan {
    private SeriesScanPlan() {
    }

    /** Lượt gọi mạng tối đa của quét tập trên YouTube: quét thường, quét sâu (nút "Quét lại"). */
    static final int YT_NORMAL_CALLS = 6;
    static final int YT_DEEP_CALLS = 18;
    /** Số trang kết quả đọc cho mỗi câu tìm: quét thường, quét sâu. */
    static final int YT_NORMAL_PAGES = 1;
    static final int YT_DEEP_PAGES = 3;
    /** Số trang tối đa đọc từ một danh sách phát (mỗi trang tối đa khoảng 100 video). */
    static final int PLAYLIST_MAX_PAGES = 3;
    /** Số tập thiếu tối đa liệt kê trong dòng báo. */
    static final int MISSING_CAP = 8;
    /** Video ngắn hơn chừng này so với video đang xem (khi biết thời lượng) bị coi là quá ngắn (trailer, tóm tắt). */
    static final float SHORT_RATIO = 0.35f;
    /** Không biết thời lượng video đang xem thì video dưới ngần này mili giây bị coi là quá ngắn. */
    static final long SHORT_FALLBACK_MS = 3 * 60 * 1000L;

    // ==================== CÂU TÌM BỔ SUNG ====================

    /**
     * Câu tìm thêm cho quét rộng, bổ sung cho {@link SeriesQueries#build}: tên phim kèm tên kênh (phim thường do một kênh
     * đăng), và khi quét sâu thì tìm cả tập trước và tập đầu. Rỗng nếu tên phim quá ngắn để tìm.
     */
    static List<String> extraQueries(String currentTitle, String channel, boolean deep) {
        List<String> out = new ArrayList<String>();
        EpisodeTitle cur = EpisodeTitle.parse(currentTitle);
        String base = cur.queryBase;
        if (MediaKind.flat(base).trim().length() < 4) return out;
        Map<String, String> unique = new LinkedHashMap<String, String>();
        String ch = channel == null ? "" : channel.trim();
        if (!ch.isEmpty()) {
            put(unique, base + " " + ch);
            if (cur.episode > 0 && !cur.finalEp) put(unique, base + " tập " + (cur.episodeEnd + 1) + " " + ch);
        }
        if (deep && cur.episode > 1) {
            put(unique, base + " tập " + (cur.episode - 1));
            if (cur.episode > 2) put(unique, base + " tập 1");
        }
        out.addAll(unique.values());
        return out;
    }

    /**
     * Các câu tìm cho quét rộng theo thứ tự thử: hai câu đầu của {@link SeriesQueries#build}, các câu kèm tên kênh, rồi
     * phần còn lại. Không trùng nhau.
     */
    static List<String> scanQueries(String currentTitle, String channel, boolean deep) {
        List<String> built = SeriesQueries.build(currentTitle, deep);
        List<String> extra = extraQueries(currentTitle, channel, deep);
        Map<String, String> unique = new LinkedHashMap<String, String>();
        for (int i = 0; i < built.size() && i < 2; i++) put(unique, built.get(i));
        for (String q : extra) put(unique, q);
        for (int i = 2; i < built.size(); i++) put(unique, built.get(i));
        return new ArrayList<String>(unique.values());
    }

    /** Câu tìm riêng cho đúng tập {@code episode} của phim (nút "Tìm tập N"), không trùng nhau. */
    static List<String> episodeQueries(String currentTitle, String channel, int episode) {
        List<String> out = new ArrayList<String>();
        if (episode <= 0) return out;
        EpisodeTitle cur = EpisodeTitle.parse(currentTitle);
        String base = cur.queryBase;
        if (MediaKind.flat(base).trim().length() < 4) return out;
        Map<String, String> unique = new LinkedHashMap<String, String>();
        put(unique, base + " tập " + episode);
        String ch = channel == null ? "" : channel.trim();
        if (!ch.isEmpty()) put(unique, base + " tập " + episode + " " + ch);
        String keywords = SeriesQueries.keywordQuery(base);
        if (keywords != null) put(unique, keywords + " tập " + episode);
        put(unique, SeriesQueries.noAccents(base) + " tap " + episode);
        put(unique, base + " phần " + episode);
        put(unique, base + " ep " + episode);
        out.addAll(unique.values());
        return out;
    }

    private static void put(Map<String, String> unique, String query) {
        String q = query.replaceAll("[,;:!?|\"“”]+", " ").replaceAll("\\s+", " ").trim();
        if (q.length() < 4) return;
        String key = q.toLowerCase(Locale.ROOT);
        if (!unique.containsKey(key)) unique.put(key, q);
    }

    // ==================== CÒN CẦN TÌM THÊM KHÔNG ====================

    private static boolean sameSeries(String currentTitle, EpisodeTitle cur, String candidateTitle) {
        return candidateTitle != null && (FbExtractor.isSameSeries(cur.base, candidateTitle)
                || SeriesMatch.level(currentTitle, candidateTitle) == SeriesMatch.STRONG);
    }

    /** Trong kết quả đã có tập ngay trước tập đang xem (cùng phim, cùng mùa) chưa. */
    static boolean hasExactPrev(List<FbExtractor.RelatedItem> results, String currentTitle) {
        EpisodeTitle cur = EpisodeTitle.parse(currentTitle);
        if (results == null || cur.episode <= 1) return false;
        int want = cur.episode - 1;
        for (FbExtractor.RelatedItem item : results) {
            if (item == null || !sameSeries(currentTitle, cur, item.title)) continue;
            EpisodeTitle et = EpisodeTitle.parse(item.title);
            if (et.episode <= 0 || !et.sameSeasonAs(cur)) continue;
            if (et.episode <= want && want <= et.episodeEnd) return true;
        }
        return false;
    }

    /**
     * Còn cần tìm thêm không. Như {@link FbExtractor#needMore} (chưa đủ phần tiếp, hoặc chưa thấy tập kế tiếp), và khi
     * quét sâu thì còn cần tập ngay trước nếu tập đang xem không phải tập đầu.
     */
    static boolean needMoreWide(List<FbExtractor.RelatedItem> results, EpisodeTitle cur, String currentTitle,
                                int enough, boolean deep) {
        if (FbExtractor.needMore(results, cur, enough)) return true;
        return deep && cur != null && cur.episode > 1 && !hasExactPrev(results, currentTitle);
    }

    // ==================== CÙNG KÊNH ====================

    /** Hai tên kênh giống nhau (bỏ dấu, hoa thường, ký tự lạ). Một bên rỗng thì không biết nên trả false. */
    static boolean sameChannel(String a, String b) {
        String fa = MediaKind.flat(a == null ? "" : a).trim();
        String fb = MediaKind.flat(b == null ? "" : b).trim();
        return !fa.isEmpty() && fa.equals(fb);
    }

    /** Đưa các mục cùng kênh lên trước, giữ nguyên thứ tự cũ trong mỗi nhóm. Không biết kênh thì giữ nguyên. */
    static List<FbExtractor.RelatedItem> channelFirst(List<FbExtractor.RelatedItem> items, String channel) {
        if (items == null || channel == null || channel.trim().isEmpty()) return items;
        List<FbExtractor.RelatedItem> same = new ArrayList<FbExtractor.RelatedItem>();
        List<FbExtractor.RelatedItem> rest = new ArrayList<FbExtractor.RelatedItem>();
        for (FbExtractor.RelatedItem it : items) {
            if (sameChannel(it.channel, channel)) same.add(it);
            else rest.add(it);
        }
        same.addAll(rest);
        return same;
    }

    // ==================== BỘ LỌC HIỂN THỊ ====================

    /** Có mục nào biết tên kênh không (khi đó nút "Chỉ cùng kênh" mới có nghĩa). */
    static boolean anyChannelKnown(List<FbExtractor.RelatedItem> items) {
        if (items == null) return false;
        for (FbExtractor.RelatedItem it : items) {
            if (it.channel != null && !it.channel.trim().isEmpty()) return true;
        }
        return false;
    }

    /** Video này quá ngắn so với video đang xem (thường là trailer, tóm tắt). Chưa biết thời lượng thì không coi là ngắn. */
    static boolean isTooShort(long itemMs, long currentMs) {
        if (itemMs <= 0) return false;
        if (currentMs > 0) return itemMs < (long) (currentMs * SHORT_RATIO);
        return itemMs < SHORT_FALLBACK_MS;
    }

    /**
     * Lọc danh sách để hiển thị. {@code onlySameChannel}: bỏ mục biết là khác kênh (mục không biết kênh được giữ, vì
     * không có gì để kết luận). {@code hideShort}: bỏ mục quá ngắn, trừ mục là tập kế tiếp hoặc tập trước của phim.
     */
    static List<FbExtractor.RelatedItem> filter(List<FbExtractor.RelatedItem> items, String currentChannel,
                                                long currentDurationMs, boolean onlySameChannel, boolean hideShort) {
        List<FbExtractor.RelatedItem> out = new ArrayList<FbExtractor.RelatedItem>();
        if (items == null) return out;
        for (FbExtractor.RelatedItem it : items) {
            if (onlySameChannel && it.channel != null && !it.channel.trim().isEmpty()
                    && currentChannel != null && !currentChannel.trim().isEmpty()
                    && !sameChannel(it.channel, currentChannel)) continue;
            boolean isEpisode = it.isNextPart || it.isPrevPart;
            if (hideShort && !isEpisode && isTooShort(it.durationMs, currentDurationMs)) continue;
            out.add(it);
        }
        return out;
    }

    // ==================== TẬP CÒN THIẾU ====================

    /**
     * Các tập còn thiếu nằm giữa tập nhỏ nhất và lớn nhất đã biết (tính cả tập đang xem), cùng mùa với tập đang xem.
     * Tăng dần, tối đa {@code cap} tập. Không biết số tập của tập đang xem thì không báo.
     */
    static List<Integer> missingEpisodes(List<FbExtractor.RelatedItem> items, String currentTitle, int cap) {
        List<Integer> out = new ArrayList<Integer>();
        EpisodeTitle cur = EpisodeTitle.parse(currentTitle);
        if (cur.episode <= 0 || items == null) return out;
        Set<Integer> known = new TreeSet<Integer>();
        addRange(known, cur);
        for (FbExtractor.RelatedItem it : items) {
            if (it == null || it.weakSeries || !sameSeries(currentTitle, cur, it.title)) continue;
            EpisodeTitle et = EpisodeTitle.parse(it.title);
            if (et.episode <= 0 || !et.sameSeasonAs(cur)) continue;
            addRange(known, et);
        }
        int min = ((TreeSet<Integer>) known).first();
        int max = ((TreeSet<Integer>) known).last();
        for (int n = min; n <= max && out.size() < cap; n++) {
            if (!known.contains(n)) out.add(n);
        }
        return out;
    }

    private static void addRange(Set<Integer> known, EpisodeTitle et) {
        int end = Math.min(Math.max(et.episodeEnd, et.episode), et.episode + 500); // phòng khoảng tập ghi bậy
        for (int n = et.episode; n <= end; n++) known.add(n);
    }

    /** "tập 5", "tập 5, 6" hoặc "tập 5–8" (các tập liền nhau). */
    static String missingLabel(List<Integer> missing) {
        if (missing == null || missing.isEmpty()) return "";
        if (missing.size() == 1) return "tập " + missing.get(0);
        boolean consecutive = true;
        for (int i = 1; i < missing.size(); i++) {
            if (missing.get(i) != missing.get(i - 1) + 1) {
                consecutive = false;
                break;
            }
        }
        if (consecutive && missing.size() > 2) return "tập " + missing.get(0) + "–" + missing.get(missing.size() - 1);
        StringBuilder sb = new StringBuilder("tập ");
        for (int i = 0; i < missing.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(missing.get(i));
        }
        return sb.toString();
    }

    /** Tiêu đề {@code candidateTitle} là tập {@code episode} của đúng phim đang xem (cùng mùa; khoảng tập tính cả hai đầu). */
    static boolean coversEpisode(String currentTitle, String candidateTitle, int episode) {
        if (candidateTitle == null || episode <= 0) return false;
        EpisodeTitle cur = EpisodeTitle.parse(currentTitle);
        if (!sameSeries(currentTitle, cur, candidateTitle)) return false;
        EpisodeTitle et = EpisodeTitle.parse(candidateTitle);
        return et.episode > 0 && et.sameSeasonAs(cur) && et.episode <= episode && episode <= et.episodeEnd;
    }

    /** Tập {@code episode} đã có trong danh sách chưa (cùng phim, cùng mùa; khoảng tập tính cả hai đầu). */
    static boolean hasEpisode(List<FbExtractor.RelatedItem> items, String currentTitle, int episode) {
        EpisodeTitle cur = EpisodeTitle.parse(currentTitle);
        if (items == null || episode <= 0) return false;
        if (cur.episode <= episode && episode <= cur.episodeEnd) return true;
        for (FbExtractor.RelatedItem it : items) {
            if (it == null || !sameSeries(currentTitle, cur, it.title)) continue;
            EpisodeTitle et = EpisodeTitle.parse(it.title);
            if (et.episode > 0 && et.sameSeasonAs(cur) && et.episode <= episode && episode <= et.episodeEnd) return true;
        }
        return false;
    }

    // ==================== DANH SÁCH PHÁT (PLAYLIST) ====================

    /** Một danh sách phát tìm thấy: mã, tên, kênh, số video (-1 là không rõ). */
    static final class PlaylistRef {
        final String id;
        final String title;
        final String channel;
        final int count;

        PlaylistRef(String id, String title, String channel, int count) {
            this.id = id;
            this.title = title == null ? "" : title;
            this.channel = channel == null ? "" : channel;
            this.count = count;
        }
    }

    /** Tên danh sách phát nói về đúng phim đang xem: khớp chắc theo từ khóa, hoặc mọi từ khóa của tên danh sách đều nằm trong tiêu đề. */
    static boolean playlistTitleMatches(String currentTitle, String playlistTitle) {
        if (playlistTitle == null || playlistTitle.trim().isEmpty()) return false;
        if (SeriesMatch.level(currentTitle, playlistTitle) == SeriesMatch.STRONG) return true;
        Set<String> a = SeriesMatch.keywords(currentTitle);
        Set<String> b = SeriesMatch.keywords(playlistTitle);
        return b.size() >= 2 && a.containsAll(b);
    }

    /**
     * Chọn danh sách phát đúng của phim từ kết quả tìm: tên phải khớp; cùng kênh được ưu tiên mạnh nhất, rồi đến
     * danh sách có nhiều video. Null nếu không có cái nào khớp.
     */
    static PlaylistRef pickPlaylist(List<PlaylistRef> refs, String currentTitle, String currentChannel) {
        PlaylistRef best = null;
        int bestScore = -1;
        if (refs == null) return null;
        for (PlaylistRef r : refs) {
            if (r == null || r.id == null || r.id.isEmpty() || !playlistTitleMatches(currentTitle, r.title)) continue;
            int score = 10;
            if (sameChannel(r.channel, currentChannel)) score += 100;
            if (r.count > 0) score += Math.min(r.count, 90);
            if (SeriesMatch.level(currentTitle, r.title) == SeriesMatch.STRONG) score += 20;
            if (score > bestScore) {
                bestScore = score;
                best = r;
            }
        }
        return best;
    }

    /**
     * Nội dung một danh sách phát có đúng là của phim đang xem không: có chính video đang xem, hoặc ít nhất hai video
     * (và nửa số video) thuộc cùng phim theo tên.
     */
    static boolean playlistLooksRight(String currentId, String currentTitle, List<FbExtractor.RelatedItem> items) {
        if (items == null || items.isEmpty()) return false;
        EpisodeTitle cur = EpisodeTitle.parse(currentTitle);
        int same = 0;
        for (FbExtractor.RelatedItem it : items) {
            if (currentId != null && currentId.equals(it.id)) return true;
            if (sameSeries(currentTitle, cur, it.title)) same++;
        }
        return same >= 2 && same * 2 >= items.size();
    }

    /** Mã danh sách phát lấy được từ link ({@code list=PL...}); bỏ danh sách tự tạo của YouTube (Mix, tải lên...). */
    static String playlistIdFromUrl(String url) {
        if (url == null) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("[?&]list=([A-Za-z0-9_-]+)").matcher(url);
        if (!m.find()) return null;
        String id = m.group(1);
        return (id.startsWith("PL") || id.startsWith("OL")) && id.length() >= 10 ? id : null;
    }
}
