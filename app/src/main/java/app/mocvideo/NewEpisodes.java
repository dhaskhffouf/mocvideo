package app.mocvideo;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Báo tập mới của các bộ phim đang xem dở: chọn những bộ đã xem gần đây từ thư viện, so kết quả tìm với tập đã xem để
 * biết có tập mới không, và nhớ các thẻ báo (kể cả bộ nào đã bị ẩn). Lớp thuần Java, không phụ thuộc Android: nơi lưu
 * đưa vào qua {@link SeriesMemory.Storage}.
 */
final class NewEpisodes {
    private NewEpisodes() {
    }

    /** Số bộ phim kiểm tra mỗi lần. */
    static final int MAX_SERIES = 5;
    /** Khoảng cách tối thiểu giữa hai lần kiểm tra tự động. */
    static final long INTERVAL_MS = 6L * 60 * 60 * 1000;
    /** Bộ phim lâu không xem hơn mức này thì không còn coi là đang xem dở. */
    static final long RECENT_MS = 30L * 24 * 60 * 60 * 1000;
    /** Số thẻ báo tối đa giữ lại. */
    static final int MAX_ALERTS = 8;

    /** Một video trong lịch sử xem (thư viện). */
    static final class Watched {
        final String platform, id, url, title;
        final long updated;

        Watched(String platform, String id, String url, String title, long updated) {
            this.platform = platform == null ? "fb" : platform;
            this.id = id;
            this.url = url;
            this.title = title == null ? "" : title;
            this.updated = updated;
        }
    }

    /** Một bộ phim đang xem dở: tập xem tới xa nhất và lần xem gần nhất. */
    static final class Followed {
        final String key, platform, id, url, title;
        final long lastWatched;
        final EpisodeTitle ep;

        Followed(String key, Watched latest, long lastWatched) {
            this.key = key;
            this.platform = latest.platform;
            this.id = latest.id;
            this.url = latest.url;
            this.title = latest.title;
            this.lastWatched = lastWatched;
            this.ep = EpisodeTitle.parse(latest.title);
        }

        /** Khóa thứ tự (mùa, tập) của tập đã xem tới. */
        long watchedKey() {
            return ep.orderKey(0);
        }
    }

    /** Một thẻ báo: bộ phim này có tập mới. */
    static final class Alert {
        final String key, platform, seriesName, nextId, nextUrl, nextTitle;
        final int nextEpisode, latestEpisode, count;
        final long nextKey, foundAt;

        Alert(String key, String platform, String seriesName, String nextId, String nextUrl, String nextTitle,
              int nextEpisode, int latestEpisode, int count, long nextKey, long foundAt) {
            this.key = key;
            this.platform = platform;
            this.seriesName = seriesName;
            this.nextId = nextId;
            this.nextUrl = nextUrl;
            this.nextTitle = nextTitle;
            this.nextEpisode = nextEpisode;
            this.latestEpisode = latestEpisode;
            this.count = count;
            this.nextKey = nextKey;
            this.foundAt = foundAt;
        }

        /** Dòng báo: "Tên phim có tập 12 mới" hoặc "có 3 tập mới (tập 12–14)". */
        String message() {
            if (count <= 1) return seriesName + " có tập " + nextEpisode + " mới";
            return seriesName + " có " + count + " tập mới (tập " + nextEpisode + "–" + latestEpisode + ")";
        }
    }

    // ==================== CHỌN BỘ PHIM ĐANG XEM DỞ ====================

    /** Đã tới lúc kiểm tra tự động chưa (chưa kiểm tra lần nào, đủ khoảng cách, hoặc đồng hồ bị lùi). */
    static boolean due(long lastCheckMs, long nowMs) {
        return lastCheckMs <= 0 || nowMs < lastCheckMs || nowMs - lastCheckMs >= INTERVAL_MS;
    }

    /**
     * Các bộ phim đang xem dở: có tập đánh số trong lịch sử xem gần đây, chưa tới tập cuối, xếp theo lần xem gần nhất,
     * tối đa {@code cap} bộ. Với mỗi bộ lấy tập xem tới xa nhất.
     */
    static List<Followed> followed(List<Watched> history, long now, int cap) {
        Map<String, Watched> latest = new LinkedHashMap<String, Watched>();
        Map<String, Long> lastTime = new LinkedHashMap<String, Long>();
        if (history != null) {
            for (Watched w : history) {
                if (w == null || w.title.isEmpty() || w.updated <= 0 || now - w.updated > RECENT_MS) continue;
                EpisodeTitle ep = EpisodeTitle.parse(w.title);
                if (ep.episode <= 0) continue;
                String key = SeriesMemory.keyOf(w.platform, w.title);
                if (key == null) continue;
                Watched cur = latest.get(key);
                if (cur == null) {
                    latest.put(key, w);
                } else {
                    long a = ep.orderKey(0);
                    long b = EpisodeTitle.parse(cur.title).orderKey(0);
                    if (a > b || (a == b && w.updated > cur.updated)) latest.put(key, w);
                }
                Long t = lastTime.get(key);
                if (t == null || w.updated > t) lastTime.put(key, w.updated);
            }
        }
        List<Followed> out = new ArrayList<Followed>();
        for (Map.Entry<String, Watched> e : latest.entrySet()) {
            Followed f = new Followed(e.getKey(), e.getValue(), lastTime.get(e.getKey()));
            if (!f.ep.finalEp) out.add(f);
        }
        Collections.sort(out, new Comparator<Followed>() {
            @Override
            public int compare(Followed a, Followed b) {
                return a.lastWatched == b.lastWatched ? 0 : (a.lastWatched < b.lastWatched ? 1 : -1);
            }
        });
        return out.size() > cap ? new ArrayList<Followed>(out.subList(0, cap)) : out;
    }

    // ==================== SO KẾT QUẢ TÌM VỚI TẬP ĐÃ XEM ====================

    /**
     * Trong kết quả tìm có tập nào sau tập đã xem không. Trả thẻ báo cho tập cần xem tiếp (tập gần nhất sau tập đã xem),
     * kèm số tập mới tìm được và tập mới nhất; null nếu không có.
     */
    static Alert evaluate(Followed f, List<FbExtractor.RelatedItem> found, long now) {
        if (f == null || found == null) return null;
        String base = FbExtractor.extractBaseSeriesTitle(f.title);
        FbExtractor.RelatedItem best = null;
        long bestKey = Long.MAX_VALUE;
        Set<Long> keys = new HashSet<Long>();
        int latest = 0;
        for (FbExtractor.RelatedItem it : found) {
            if (it == null || it.title == null || it.id == null || it.id.equals(f.id)) continue;
            if (!SeriesMemory.sameSeries(f.title, base, it.title)) continue;
            EpisodeTitle et = EpisodeTitle.parse(it.title);
            if (!et.isLaterThan(f.ep)) continue;
            long key = et.orderKey(f.ep.season);
            keys.add(key);
            if (et.season == f.ep.season || et.season <= 0) latest = Math.max(latest, et.episodeEnd);
            if (key < bestKey) {
                bestKey = key;
                best = it;
            }
        }
        if (best == null) return null;
        EpisodeTitle bt = EpisodeTitle.parse(best.title);
        int nextEp = bt.episode;
        if (latest < nextEp) latest = nextEp;
        String name = FbExtractor.cleanTitle(base);
        if (name == null || name.trim().isEmpty()) name = base;
        return new Alert(f.key, f.platform, name, best.id, best.url, best.title, nextEp, latest, keys.size(), bestKey, now);
    }

    // ==================== NHỚ THẺ BÁO ====================

    /** Các thẻ báo đã tìm thấy và bộ nào đã bị ẩn (ẩn tới tập mới nhất đang biết, có tập mới hơn thì báo lại). */
    static final class AlertStore {
        private final SeriesMemory.Storage storage;
        private final List<Alert> alerts = new ArrayList<Alert>();
        private final Map<String, Integer> dismissed = new LinkedHashMap<String, Integer>();
        private boolean loaded;

        AlertStore(SeriesMemory.Storage storage) {
            this.storage = storage;
        }

        private void load() {
            if (loaded) return;
            loaded = true;
            try {
                String raw = storage.load();
                if (raw == null || raw.isEmpty()) return;
                JSONObject root = new JSONObject(raw);
                JSONArray arr = root.optJSONArray("alerts");
                for (int i = 0; arr != null && i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    alerts.add(new Alert(o.getString("key"), o.optString("platform", "fb"), o.optString("name", ""),
                            o.optString("id", ""), o.optString("url", ""), o.optString("title", ""),
                            o.optInt("next", 0), o.optInt("latest", 0), o.optInt("count", 1),
                            o.optLong("nextKey", 0), o.optLong("at", 0)));
                }
                JSONObject d = root.optJSONObject("dismissed");
                if (d != null) {
                    Iterator<?> keys = d.keys();
                    while (keys.hasNext()) {
                        String k = (String) keys.next();
                        dismissed.put(k, d.optInt(k, 0));
                    }
                }
            } catch (Exception ignored) {
                alerts.clear();
                dismissed.clear();
            }
        }

        private void save() {
            try {
                JSONObject root = new JSONObject();
                JSONArray arr = new JSONArray();
                for (Alert a : alerts) {
                    arr.put(new JSONObject().put("key", a.key).put("platform", a.platform).put("name", a.seriesName)
                            .put("id", a.nextId).put("url", a.nextUrl).put("title", a.nextTitle)
                            .put("next", a.nextEpisode).put("latest", a.latestEpisode).put("count", a.count)
                            .put("nextKey", a.nextKey).put("at", a.foundAt));
                }
                JSONObject d = new JSONObject();
                for (Map.Entry<String, Integer> e : dismissed.entrySet()) d.put(e.getKey(), e.getValue());
                root.put("alerts", arr).put("dismissed", d);
                storage.save(root.toString());
            } catch (Exception ignored) {
            }
        }

        /** Ghi nhận kết quả kiểm tra một bộ: có tập mới thì lưu thẻ (thay thẻ cũ của bộ đó), không có thì xóa thẻ cũ. */
        synchronized void record(String key, Alert alert) {
            load();
            for (int i = alerts.size() - 1; i >= 0; i--) if (alerts.get(i).key.equals(key)) alerts.remove(i);
            if (alert != null) {
                alerts.add(0, alert);
                while (alerts.size() > MAX_ALERTS) alerts.remove(alerts.size() - 1);
            }
            save();
        }

        /** Ẩn thẻ của bộ này cho tới khi có tập mới hơn tập mới nhất hiện biết. */
        synchronized void dismiss(String key) {
            load();
            for (int i = alerts.size() - 1; i >= 0; i--) {
                Alert a = alerts.get(i);
                if (a.key.equals(key)) {
                    dismissed.put(key, a.latestEpisode);
                    alerts.remove(i);
                }
            }
            save();
        }

        /**
         * Thẻ báo đang hợp lệ: bỏ thẻ của bộ không còn đang xem dở, thẻ đã ẩn (chưa có tập mới hơn), và thẻ mà người
         * dùng đã xem tới hoặc qua tập đó. Thẻ bị bỏ vì đã xem thì xóa luôn khỏi bộ nhớ.
         */
        synchronized List<Alert> visible(List<Followed> followedNow) {
            load();
            Map<String, Followed> byKey = new LinkedHashMap<String, Followed>();
            if (followedNow != null) for (Followed f : followedNow) byKey.put(f.key, f);
            List<Alert> out = new ArrayList<Alert>();
            boolean changed = false;
            for (int i = alerts.size() - 1; i >= 0; i--) {
                Alert a = alerts.get(i);
                Followed f = byKey.get(a.key);
                if (f == null || f.watchedKey() >= a.nextKey) {
                    alerts.remove(i);
                    changed = true;
                }
            }
            for (Alert a : alerts) {
                Integer d = dismissed.get(a.key);
                if (d != null && a.latestEpisode <= d) continue;
                out.add(a);
            }
            if (changed) save();
            return out;
        }
    }
}
