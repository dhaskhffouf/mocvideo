package app.mocvideo;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Nhớ các tập đã gặp của cùng một series (tên giống nhau, khác số tập) để khi chuyển từ tập 1 sang tập 2
 * danh sách vẫn còn tập 3, 4, 5... đã thấy ở lần trước, dù lần tìm hiện tại không trả về chúng.
 * Lớp thuần Java, không phụ thuộc Android: nơi lưu trữ đưa vào qua {@link Storage}.
 */
final class SeriesMemory {

    /** Nơi giữ chuỗi JSON (SharedPreferences ở app, bộ nhớ giả ở test). */
    interface Storage {
        String load();

        void save(String json);
    }

    /** Một tập đã nhớ. */
    static final class Ep {
        final String id, url, title;
        final long durationMs;
        final int part;
        /** Số mùa ghi trong tiêu đề, 0 nếu không ghi. */
        final int season;

        Ep(String id, String url, String title, long durationMs, int part) {
            this(id, url, title, durationMs, part, 0);
        }

        Ep(String id, String url, String title, long durationMs, int part, int season) {
            this.id = id;
            this.url = url;
            this.title = title;
            this.durationMs = durationMs;
            this.part = part;
            this.season = season;
        }

        /** Khóa phân biệt tập: mùa + số tập (mùa không ghi là 0). */
        long key() {
            return season * 100000L + part;
        }
    }

    static final int MAX_SERIES = 24;
    static final int MAX_EPISODES = 40;
    /** Số mục tối đa của danh sách hiển thị sau khi gộp. */
    static final int MAX_LIST = 40;

    private final Storage storage;

    SeriesMemory(Storage storage) {
        this.storage = storage;
    }

    /** Khóa series: nền tảng + tên gốc đã bỏ dấu, chữ thường. Trả null nếu tên gốc quá ngắn. */
    static String keyOf(String platform, String title) {
        String base = FbExtractor.extractBaseSeriesTitle(title);
        String flat = Normalizer.normalize(base.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").replace('đ', 'd').replaceAll("[^a-z0-9]+", " ").trim();
        if (flat.length() < 4) return null;
        // Tiêu đề cùng series có thể lệch vài ký tự (dấu cách, emoji) nên tên gốc bị cắt 45 ký tự ở chỗ hơi khác nhau;
        // chỉ lấy 30 ký tự đầu của chuỗi đã chuẩn hóa để các tập vẫn ra cùng một khóa
        if (flat.length() > 30) flat = flat.substring(0, 30).trim();
        return (platform == null ? "fb" : platform) + "|" + flat;
    }

    /** Ghi nhớ video đang xem nếu nó là một tập có số (tập/phần/part/ep/p N). */
    void remember(String platform, String id, String url, String title, long durationMs) {
        List<Ep> one = new ArrayList<Ep>();
        EpisodeTitle t = EpisodeTitle.parse(title);
        one.add(new Ep(id, url, title, durationMs, t.episode, t.season));
        remember(platform, title, one);
    }

    /** Ghi nhớ các tập thấy trong danh sách tìm được, chỉ lấy tập cùng series với keyTitle. */
    void rememberFound(String platform, String keyTitle, List<FbExtractor.RelatedItem> items) {
        if (items == null) return;
        String base = FbExtractor.extractBaseSeriesTitle(keyTitle);
        List<Ep> eps = new ArrayList<Ep>();
        for (FbExtractor.RelatedItem it : items) {
            if (it == null || it.title == null || !sameSeries(keyTitle, base, it.title)) continue;
            EpisodeTitle t = EpisodeTitle.parse(it.title);
            eps.add(new Ep(it.id, it.url, it.title, it.durationMs, t.episode, t.season));
        }
        remember(platform, keyTitle, eps);
    }

    /** Ghi các tập có số vào series của keyTitle. Cùng id hoặc cùng số tập thì giữ bản mới nhất. */
    synchronized void remember(String platform, String keyTitle, List<Ep> episodes) {
        String key = keyOf(platform, keyTitle);
        if (key == null || episodes == null) return;
        List<Ep> add = new ArrayList<Ep>();
        for (Ep e : episodes) {
            if (e != null && e.id != null && !e.id.isEmpty() && e.url != null && e.title != null && e.part > 0) {
                add.add(e);
            }
        }
        if (add.isEmpty()) return;

        JSONArray all = readAll();
        JSONObject series = null;
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (o != null && key.equals(o.optString("k"))) {
                series = o;
                all = remove(all, i); // đưa series này xuống cuối = mới dùng gần nhất
                break;
            }
        }
        try {
            JSONArray old = series == null ? null : series.optJSONArray("e");
            JSONArray kept = new JSONArray();
            if (old != null) {
                for (int i = 0; i < old.length(); i++) {
                    JSONObject e = old.optJSONObject(i);
                    if (e == null) continue;
                    boolean replaced = false;
                    for (Ep n : add) {
                        if (n.id.equals(e.optString("id"))
                                || (n.part == e.optInt("p") && n.season == e.optInt("s", 0))) {
                            replaced = true;
                            break;
                        }
                    }
                    if (!replaced) kept.put(e);
                }
            }
            Set<Long> parts = new HashSet<Long>();
            for (Ep n : add) {
                if (!parts.add(n.key())) continue; // hai bản cùng số tập: giữ bản đầu danh sách
                JSONObject e = new JSONObject();
                e.put("id", n.id);
                e.put("u", n.url);
                e.put("t", n.title);
                e.put("d", n.durationMs);
                e.put("p", n.part);
                if (n.season > 0) e.put("s", n.season);
                kept.put(e);
            }
            while (kept.length() > MAX_EPISODES) kept = remove(kept, 0);

            JSONObject out = new JSONObject();
            out.put("k", key);
            out.put("e", kept);
            all.put(out);
            while (all.length() > MAX_SERIES) all = remove(all, 0);
            storage.save(all.toString());
        } catch (Exception ignored) {
        }
    }

    /** Các tập đã nhớ của series chứa tiêu đề này, xếp theo số tập tăng dần. */
    synchronized List<Ep> episodes(String platform, String title) {
        List<Ep> out = new ArrayList<Ep>();
        String key = keyOf(platform, title);
        if (key == null) return out;
        JSONArray all = readAll();
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (o == null || !key.equals(o.optString("k"))) continue;
            JSONArray eps = o.optJSONArray("e");
            if (eps == null) break;
            for (int j = 0; j < eps.length(); j++) {
                JSONObject e = eps.optJSONObject(j);
                if (e == null) continue;
                out.add(new Ep(e.optString("id"), e.optString("u"), e.optString("t"),
                        e.optLong("d", 0), e.optInt("p", 0), e.optInt("s", 0)));
            }
            break;
        }
        Collections.sort(out, new Comparator<Ep>() {
            @Override
            public int compare(Ep a, Ep b) {
                return a.key() == b.key() ? 0 : (a.key() < b.key() ? -1 : 1);
            }
        });
        return out;
    }

    private JSONArray readAll() {
        try {
            String raw = storage.load();
            if (raw != null && !raw.isEmpty()) return new JSONArray(raw);
        } catch (Exception ignored) {
        }
        return new JSONArray();
    }

    private static JSONArray remove(JSONArray src, int index) {
        JSONArray out = new JSONArray();
        for (int i = 0; i < src.length(); i++) {
            if (i != index) out.put(src.opt(i));
        }
        return out;
    }

    // ==================== GỘP VÀ SẮP XẾP DANH SÁCH ====================

    /** Cùng bộ phim với tiêu đề đang xem: khớp theo tên gốc (cách cũ) hoặc khớp chắc theo từ khóa tên phim. */
    static boolean sameSeries(String currentTitle, String base, String candidateTitle) {
        return FbExtractor.isSameSeries(base, candidateTitle)
                || SeriesMatch.level(currentTitle, candidateTitle) == SeriesMatch.STRONG;
    }

    /**
     * Gộp kết quả tìm được với các tập đã nhớ rồi sắp xếp:
     * "Phần tiếp" (số tập lớn hơn tập đang xem, từ gần nhất đến xa), "Tập trước" (số nhỏ hơn),
     * rồi các video liên quan khác theo thứ tự cũ. Mỗi số tập chỉ giữ một mục, ưu tiên bản vừa tìm được.
     * Mục có số tập và giống tên phim nhưng chưa chắc cùng bộ (khớp yếu, xem {@link SeriesMatch}) vẫn được xếp
     * lẫn vào các tập theo số tập, nhưng giữ nhãn "Liên quan" và không bao giờ được {@link #pickNext} chọn.
     */
    static List<FbExtractor.RelatedItem> arrange(List<FbExtractor.RelatedItem> found, List<Ep> remembered,
                                                 String currentId, String currentTitle) {
        return arrange(found, remembered, currentId, currentTitle, 0);
    }

    /** Như trên; {@code currentDurationMs} (0 là chưa biết) dùng để bỏ gợi ý lạc đề quá ngắn, xem {@link RelatedFilter}. */
    static List<FbExtractor.RelatedItem> arrange(List<FbExtractor.RelatedItem> found, List<Ep> remembered,
                                                 String currentId, String currentTitle, long currentDurationMs) {
        EpisodeTitle curT = EpisodeTitle.parse(currentTitle);
        String base = curT.base;
        int cur = curT.episode;
        final int defSeason = curT.season;

        Set<String> seenIds = new HashSet<String>();
        if (currentId != null) seenIds.add(currentId);
        Set<Long> seenParts = new HashSet<Long>();
        if (cur > 0) seenParts.add(curT.orderKey(defSeason));

        List<FbExtractor.RelatedItem> next = new ArrayList<FbExtractor.RelatedItem>();
        List<FbExtractor.RelatedItem> prev = new ArrayList<FbExtractor.RelatedItem>();
        List<FbExtractor.RelatedItem> others = new ArrayList<FbExtractor.RelatedItem>();
        List<FbExtractor.RelatedItem> weak = new ArrayList<FbExtractor.RelatedItem>();

        if (found != null) {
            for (FbExtractor.RelatedItem it : found) {
                if (it == null || it.id == null || !seenIds.add(it.id)) continue;
                EpisodeTitle et = EpisodeTitle.parse(it.title);
                int p = et.episode;
                boolean series = it.title != null && sameSeries(currentTitle, base, it.title);
                if (series && p > 0) {
                    if (!seenParts.add(et.orderKey(defSeason))) continue; // đã có một bản của tập này
                    if (cur > 0 && !et.isLaterThan(curT)) prev.add(copy(it, false, true));
                    else next.add(copy(it, true, false));
                } else if (it.isNextPart) {
                    next.add(copy(it, true, false)); // không có số tập (full, cuối...)
                } else if (p > 0 && it.title != null && SeriesMatch.level(currentTitle, it.title) == SeriesMatch.WEAK) {
                    weak.add(it); // xét sau khi các tập chắc chắn đã chiếm số tập của chúng
                } else if (RelatedFilter.keep(currentTitle, currentDurationMs, it.title, it.durationMs)) {
                    others.add(copy(it, false, false));
                }
            }
        }
        if (remembered != null && cur > 0) {
            for (Ep e : remembered) {
                if (e.id == null || e.id.isEmpty() || e.part <= 0 || seenIds.contains(e.id)) continue;
                if (!sameSeries(currentTitle, base, e.title)) continue; // khóa rút gọn có thể trùng với series khác
                EpisodeTitle et = EpisodeTitle.parse(e.title);
                if (!seenParts.add(et.orderKey(defSeason))) continue;
                seenIds.add(e.id);
                boolean later = et.isLaterThan(curT);
                FbExtractor.RelatedItem item = new FbExtractor.RelatedItem(
                        e.id, e.url, e.title, null, e.durationMs, later, !later);
                if (later) next.add(item);
                else prev.add(item);
            }
        }
        for (FbExtractor.RelatedItem it : weak) {
            EpisodeTitle et = EpisodeTitle.parse(it.title);
            // trùng số với tập đã có (kể cả tập đang xem): nhiều khả năng là phim khác hoặc bản đăng lại
            if (!seenParts.add(et.orderKey(defSeason))) {
                others.add(copy(it, false, false));
                continue;
            }
            FbExtractor.RelatedItem item = new FbExtractor.RelatedItem(
                    it.id, it.url, it.title, it.thumbnail, it.durationMs, false, false, true);
            item.channel = it.channel;
            if (cur > 0 && !et.isLaterThan(curT)) prev.add(item);
            else next.add(item);
        }

        Comparator<FbExtractor.RelatedItem> byPart = new Comparator<FbExtractor.RelatedItem>() {
            @Override
            public int compare(FbExtractor.RelatedItem a, FbExtractor.RelatedItem b) {
                // mục không có số tập (full, cuối...) đứng sau các tập có số
                long ka = EpisodeTitle.parse(a.title).orderKey(defSeason);
                long kb = EpisodeTitle.parse(b.title).orderKey(defSeason);
                return ka == kb ? 0 : (ka < kb ? -1 : 1);
            }
        };
        Collections.sort(next, byPart); // sort ổn định, giữ thứ tự cũ khi bằng nhau
        Collections.sort(prev, byPart);

        List<FbExtractor.RelatedItem> out = new ArrayList<FbExtractor.RelatedItem>();
        out.addAll(next);
        out.addAll(prev);
        for (FbExtractor.RelatedItem it : others) {
            if (out.size() >= MAX_LIST) break;
            out.add(it);
        }
        return out.size() > MAX_LIST ? new ArrayList<FbExtractor.RelatedItem>(out.subList(0, MAX_LIST)) : out;
    }

    private static FbExtractor.RelatedItem copy(FbExtractor.RelatedItem it, boolean next, boolean prev) {
        FbExtractor.RelatedItem c = new FbExtractor.RelatedItem(it.id, it.url, it.title, it.thumbnail, it.durationMs,
                next, prev);
        c.channel = it.channel;
        return c;
    }

    /**
     * Video sẽ phát khi bấm "Tiếp": phần tiếp gần nhất; không có thì video liên quan đầu tiên (không phải tập trước,
     * không phải mục khớp yếu).
     */
    static FbExtractor.RelatedItem pickNext(List<FbExtractor.RelatedItem> items, String currentId) {
        FbExtractor.RelatedItem first = null;
        if (items == null) return null;
        for (FbExtractor.RelatedItem it : items) {
            if (it == null || it.url == null) continue;
            if (currentId != null && currentId.equals(it.id)) continue;
            if (it.weakSeries) continue; // chưa chắc cùng bộ: không tự phát
            if (it.isNextPart) return it;
            if (first == null && !it.isPrevPart) first = it;
        }
        return first;
    }

    /** Kết quả chọn video phát tiếp: video, có phải tập cuối không, và các tập bị bỏ qua nếu có. */
    static final class NextPlan {
        /** Video sẽ phát; null nếu không có gì để phát. */
        final FbExtractor.RelatedItem item;
        /** Tập đang xem là tập cuối của phim (và không còn tập nào sau nó). */
        final boolean finalEpisode;
        /** Tập đầu tiên bị bỏ qua (tập đang xem + 1), 0 nếu không thiếu tập nào. */
        final int missingFrom;
        /** Số tập bị bỏ qua giữa tập đang xem và video sẽ phát. */
        final int missingCount;
        /** Số tập của video sẽ phát, 0 nếu không rõ. */
        final int playingEpisode;

        NextPlan(FbExtractor.RelatedItem item, boolean finalEpisode, int missingFrom, int missingCount,
                 int playingEpisode) {
            this.item = item;
            this.finalEpisode = finalEpisode;
            this.missingFrom = missingFrom;
            this.missingCount = missingCount;
            this.playingEpisode = playingEpisode;
        }

        boolean hasGap() {
            return item != null && missingCount > 0;
        }

        /** "tập 6" hoặc "tập 6–8"; chuỗi rỗng khi không thiếu. */
        String missingLabel() {
            if (missingCount <= 0) return "";
            if (missingCount == 1) return "tập " + missingFrom;
            return "tập " + missingFrom + "–" + (missingFrom + missingCount - 1);
        }
    }

    /**
     * Chọn video phát khi hết tập hoặc bấm "Tiếp", kèm thông tin thiếu tập/tập cuối.
     * Ưu tiên tập đúng kế tiếp (danh sách đã xếp tập nhỏ trước nên tập N+1 luôn đứng đầu nếu có). Không có thì phát
     * tập sau gần nhất và báo thiếu tập. Tập đang xem là tập cuối mà không còn phần tiếp thì không phát gì.
     */
    static NextPlan planNext(List<FbExtractor.RelatedItem> items, String currentId, String currentTitle) {
        EpisodeTitle cur = EpisodeTitle.parse(currentTitle);
        FbExtractor.RelatedItem item = pickNext(items, currentId);
        boolean isPart = item != null && item.isNextPart;
        if (!isPart && cur.finalEp) return new NextPlan(null, true, 0, 0, 0);
        if (!isPart) return new NextPlan(item, false, 0, 0, 0);
        EpisodeTitle et = EpisodeTitle.parse(item.title);
        int missing = et.missingAfter(cur);
        return new NextPlan(item, false, missing > 0 ? cur.episodeEnd + 1 : 0, missing, Math.max(et.episode, 0));
    }
}
