package app.mocvideo;

import android.webkit.CookieManager;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Xử lý metadata, danh sách liên quan, cookie đăng nhập và lọc quảng cáo cho YouTube. */
public final class YtExtractor {

    private static final String WEB_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

    private static final Pattern LINK = Pattern.compile(
            "(?:https?://)?(?:[\\w-]+\\.)*(?:youtube\\.com|youtu\\.be)/[^\\s\"'<>]*",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern VIDEO_ID = Pattern.compile(
            "(?:v=|/shorts/|/embed/|/live/|youtu\\.be/)([a-zA-Z0-9_-]{11})");

    public static boolean isYouTubeUrl(String url) {
        if (url == null) return false;
        try {
            URI u = new URI(url.split("[?#]", 2)[0]);
            String host = u.getHost() == null ? "" : u.getHost().toLowerCase(Locale.ROOT);
            for (String d : new String[]{"youtube.com", "youtu.be"}) {
                if (host.equals(d) || host.endsWith("." + d)) return true;
            }
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    public static String findLink(String text) {
        if (text == null) return null;
        Matcher m = LINK.matcher(text);
        while (m.find()) {
            String url = m.group();
            if (!url.toLowerCase(Locale.ROOT).startsWith("http")) url = "https://" + url;
            if (isYouTubeUrl(url) && videoIdFromUrl(url) != null) return url;
        }
        return null;
    }

    /** Ảnh bìa cỡ vừa (320x180) dựng từ mã video 11 ký tự; mã lạ hoặc rỗng thì trả null. */
    public static String thumbUrlForId(String id) {
        if (id == null || !id.matches("[A-Za-z0-9_-]{11}")) return null;
        return "https://i.ytimg.com/vi/" + id + "/mqdefault.jpg";
    }

    /** Ảnh bìa cỡ lớn hơn (480x360), dùng dự phòng khi ảnh cỡ vừa không tải được. */
    public static String hqThumbUrlForId(String id) {
        if (id == null || !id.matches("[A-Za-z0-9_-]{11}")) return null;
        return "https://i.ytimg.com/vi/" + id + "/hqdefault.jpg";
    }

    public static String videoIdFromUrl(String url) {
        if (url == null) return null;
        Matcher m = VIDEO_ID.matcher(url);
        return m.find() ? m.group(1) : null;
    }

    public static boolean isLoggedIn() {
        try {
            String c = CookieManager.getInstance().getCookie("https://www.youtube.com");
            if (c == null) return false;
            return c.contains("SID=") || c.contains("SAPISID=") || c.contains("__Secure-3PSID=");
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean isAdRequest(String url) {
        if (url == null) return false;
        String u = url.toLowerCase(Locale.ROOT);
        return u.contains("doubleclick.net")
                || u.contains("googlesyndication.com")
                || u.contains("googleadservices.com")
                || u.contains("/pagead/")
                || u.contains("/api/stats/ads")
                || u.contains("/ptracking")
                || u.contains("&oad=")
                || u.contains("?oad=")
                || u.contains("ctier=l");
    }

    /** Lấy thông tin tiêu đề, thời lượng, thumbnail để lưu vào thư viện Mốc Video. */
    public static FbExtractor.Video extract(String link) throws IOException {
        String videoId = videoIdFromUrl(link);
        if (videoId == null) {
            throw new FbExtractor.ExtractException("Link YouTube không hợp lệ hoặc thiếu mã video.");
        }

        FbExtractor.Video video = new FbExtractor.Video();
        video.platform = "yt";
        video.id = videoId;
        video.sourceUrl = "https://www.youtube.com/watch?v=" + videoId;
        video.thumbnail = "https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg";
        video.title = "YouTube " + videoId;

        // 1. Thử lấy metadata nhanh qua oEmbed
        try {
            String oembedUrl = "https://www.youtube.com/oembed?url=https://www.youtube.com/watch?v=" + videoId + "&format=json";
            String rawOembed = getText(oembedUrl);
            if (rawOembed != null && !rawOembed.isEmpty()) {
                JSONObject o = new JSONObject(rawOembed);
                String t = o.optString("title", "");
                if (!t.isEmpty()) video.title = t;
            }
        } catch (Exception ignored) {
        }

        String category = null, channel = null;

        // 2. Lấy thêm thời lượng & tiêu đề chuẩn qua youtubei/v1/player (không cần lấy stream URL)
        try {
            String payload = "{"
                    + "\"videoId\":\"" + videoId + "\","
                    + "\"context\":{\"client\":{"
                    + "\"clientName\":\"WEB\","
                    + "\"clientVersion\":\"2.20261201.00.00\","
                    + "\"hl\":\"vi\",\"gl\":\"VN\""
                    + "}}}";
            String raw = postJson(
                    "https://www.youtube.com/youtubei/v1/player?prettyPrint=false",
                    payload, WEB_UA, "1", "2.20261201.00.00");
            if (raw != null && !raw.isEmpty()) {
                JSONObject root = new JSONObject(raw);
                JSONObject details = root.optJSONObject("videoDetails");
                if (details != null) {
                    String t = details.optString("title", "");
                    if (!t.isEmpty()) video.title = t;
                    long sec = details.optLong("lengthSeconds", 0);
                    if (sec > 0) video.durationMs = sec * 1000L;
                    channel = details.optString("author", null);
                }
                JSONObject micro = root.optJSONObject("microformat");
                micro = micro == null ? null : micro.optJSONObject("playerMicroformatRenderer");
                if (micro != null) category = micro.optString("category", null);
            }
        } catch (Exception ignored) {
        }

        video.isMusic = MediaKind.isMusic(video.title, category, channel);
        video.channel = channel;
        video.playlistId = SeriesScanPlan.playlistIdFromUrl(link);
        return video;
    }

    /** Tìm danh sách video tiếp theo và video liên quan trên YouTube (quét thường). */
    public static List<FbExtractor.RelatedItem> findRelatedVideos(FbExtractor.Video current) {
        return findRelatedVideos(current, false);
    }

    /**
     * Như {@link #findRelatedVideos(FbExtractor.Video)}; {@code deep} = quét sâu (nút "Quét lại") với nhiều câu tìm
     * hơn. Lượt gọi mạng tối đa tính cả lần gọi lấy danh sách gợi ý của YouTube.
     */
    public static List<FbExtractor.RelatedItem> findRelatedVideos(FbExtractor.Video current, boolean deep) {
        List<FbExtractor.RelatedItem> results = new ArrayList<FbExtractor.RelatedItem>();
        if (current == null || current.id == null) return results;

        String payload;
        try {
            JSONObject client = new JSONObject().put("clientName", "WEB")
                    .put("clientVersion", CLIENT_VERSION).put("hl", "vi").put("gl", "VN");
            JSONObject body = new JSONObject().put("videoId", current.id)
                    .put("context", new JSONObject().put("client", client));
            // Link có kèm danh sách phát thì YouTube trả luôn các video trong danh sách đó
            if (current.playlistId != null && !current.playlistId.isEmpty()) body.put("playlistId", current.playlistId);
            payload = body.toString();
        } catch (JSONException e) {
            return results;
        }

        try {
            String raw = postJson(
                    "https://www.youtube.com/youtubei/v1/next?prettyPrint=false",
                    payload, WEB_UA, "1", CLIENT_VERSION);
            JSONObject root = new JSONObject(raw);

            Set<String> seenIds = new HashSet<String>();
            seenIds.add(current.id);
            String title = current.title;
            String channel = current.channel == null ? "" : current.channel;
            EpisodeTitle cur = EpisodeTitle.parse(title);

            walkRelated(root, title, seenIds, results, 0);

            // Tìm bù: YouTube hay chỉ gợi ý vài tập. Quét thường chỉ chạy khi tiêu đề có số tập; quét sâu (nút "Quét lại")
            // chạy cả khi không có số tập. Thứ tự: danh sách phát của phim (nhanh và đủ nhất), rồi các câu tìm, mỗi câu
            // đọc nhiều trang kết quả; cho tới khi đủ hoặc hết lượt gọi mạng.
            if (!cur.finalEp && (cur.episode > 0 || deep)) {
                int budget = (deep ? SeriesScanPlan.YT_DEEP_CALLS : SeriesScanPlan.YT_NORMAL_CALLS) - 1; // 1 lần đã gọi ở trên
                int enough = deep ? 6 : 3;
                if (SeriesScanPlan.needMoreWide(results, cur, title, enough, deep)) {
                    budget = scanPlaylist(current, title, channel, cur, results, seenIds, budget, deep);
                }
                int pages = deep ? SeriesScanPlan.YT_DEEP_PAGES : SeriesScanPlan.YT_NORMAL_PAGES;
                for (String query : SeriesScanPlan.scanQueries(title, channel, deep)) {
                    if (budget <= 0 || !SeriesScanPlan.needMoreWide(results, cur, title, enough, deep)) break;
                    String token = null;
                    for (int p = 0; p < pages && budget > 0; p++) {
                        budget--;
                        try {
                            SearchPage page = search(query, token);
                            addSeriesMatches(page.items, title, cur, seenIds, results);
                            token = page.continuation;
                        } catch (Exception e) {
                            break;
                        }
                        if (token == null || !SeriesScanPlan.needMoreWide(results, cur, title, enough, deep)) break;
                    }
                }
            }

            return FbExtractor.sortScanResults(SeriesScanPlan.channelFirst(results, channel), cur, SCAN_CAP);
        } catch (Exception ignored) {
            return results;
        }
    }

    /**
     * Báo tập mới: tìm trên YouTube "tên phim + tập kế tiếp" của tiêu đề đã xem, một lần gọi. Trả null khi lỗi mạng (để
     * không nhầm là không có tập mới), danh sách rỗng khi tìm được mà không có gì.
     */
    public static List<FbExtractor.RelatedItem> findNewer(String watchedTitle) {
        List<FbExtractor.RelatedItem> out = new ArrayList<FbExtractor.RelatedItem>();
        String query = SeriesQueries.nextEpisodeQuery(watchedTitle);
        if (query == null) return out;
        try {
            SearchPage page = search(query, null);
            addSeriesMatches(page.items, watchedTitle, EpisodeTitle.parse(watchedTitle), new HashSet<String>(), out);
            return out;
        } catch (Exception e) {
            return null;
        }
    }

    /** Số mục tối đa giữ lại sau khi quét (phim dài có thể cả chục tập trước và sau). */
    static final int SCAN_CAP = 60;

    /** Thêm các kết quả tìm kiếm thuộc cùng phim vào danh sách quét (bỏ mục đã có). */
    private static void addSeriesMatches(List<SearchItem> items, String title, EpisodeTitle cur,
                                         Set<String> seenIds, List<FbExtractor.RelatedItem> results) {
        for (SearchItem si : items) {
            if (si.id == null || seenIds.contains(si.id)) continue;
            if (!FbExtractor.isSameSeries(cur.base, si.title)
                    && SeriesMatch.level(title, si.title) != SeriesMatch.STRONG) continue;
            seenIds.add(si.id);
            FbExtractor.RelatedItem item = new FbExtractor.RelatedItem(si.id, si.url(), si.title, null,
                    si.durationMs, FbExtractor.isNextOf(title, si.title));
            item.channel = si.channel == null ? "" : si.channel;
            results.add(item);
        }
    }

    /**
     * Tìm danh sách phát (playlist) của phim và đọc các video trong đó. Lỗi mạng hay không tìm thấy thì bỏ qua.
     * Trả về số lượt gọi mạng còn lại.
     */
    private static int scanPlaylist(FbExtractor.Video current, String title, String channel, EpisodeTitle cur,
                                    List<FbExtractor.RelatedItem> results, Set<String> seenIds, int budget,
                                    boolean deep) {
        if (budget < 2) return budget;
        try {
            String base = cur.queryBase;
            if (MediaKind.flat(base).trim().length() < 4) return budget;
            budget--;
            List<SeriesScanPlan.PlaylistRef> refs = parsePlaylistRefs(searchRaw(base, null, PLAYLIST_FILTER));
            SeriesScanPlan.PlaylistRef pick = SeriesScanPlan.pickPlaylist(refs, title, channel);
            if (pick == null && !channel.isEmpty() && budget >= 2) { // thêm tên kênh cho bớt lẫn phim khác
                budget--;
                refs = parsePlaylistRefs(searchRaw(base + " " + channel, null, PLAYLIST_FILTER));
                pick = SeriesScanPlan.pickPlaylist(refs, title, channel);
            }
            if (pick == null || budget <= 0) return budget;

            List<SearchItem> videos = new ArrayList<SearchItem>();
            String token = null;
            int pages = deep ? SeriesScanPlan.PLAYLIST_MAX_PAGES : 1;
            for (int p = 0; p < pages && budget > 0; p++) {
                budget--;
                SearchPage page = parsePlaylistVideos(browseRaw(token == null ? "VL" + pick.id : null, token));
                videos.addAll(page.items);
                token = page.continuation;
                if (token == null) break;
            }
            List<FbExtractor.RelatedItem> asItems = new ArrayList<FbExtractor.RelatedItem>();
            for (SearchItem si : videos) {
                FbExtractor.RelatedItem it = new FbExtractor.RelatedItem(si.id, si.url(), si.title, null, si.durationMs, false);
                it.channel = si.channel == null ? "" : si.channel;
                asItems.add(it);
            }
            // Chỉ nhận khi đúng là danh sách của phim này, để một danh sách lạc đề không làm bẩn kết quả
            if (SeriesScanPlan.playlistLooksRight(current.id, title, asItems)) {
                addSeriesMatches(videos, title, cur, seenIds, results);
            }
        } catch (Exception ignored) {
        }
        return budget;
    }

    /** Giá trị {@code params} của YouTube để chỉ tìm danh sách phát (bộ lọc "Danh sách phát"). */
    static final String PLAYLIST_FILTER = "EgIQAw==";

    private static String searchRaw(String query, String continuation, String params) throws IOException {
        String q = query == null ? "" : query.trim();
        if (q.length() > 200) q = q.substring(0, 200);
        String payload;
        try {
            JSONObject client = new JSONObject().put("clientName", "WEB")
                    .put("clientVersion", CLIENT_VERSION).put("hl", "vi").put("gl", "VN");
            JSONObject body = new JSONObject().put("context", new JSONObject().put("client", client));
            if (continuation != null) body.put("continuation", continuation);
            else {
                body.put("query", q);
                if (params != null) body.put("params", params);
            }
            payload = body.toString();
        } catch (JSONException e) {
            throw new IOException("Không tạo được yêu cầu tìm kiếm");
        }
        String raw = postJson("https://www.youtube.com/youtubei/v1/search?prettyPrint=false",
                payload, WEB_UA, "1", CLIENT_VERSION);
        if (raw == null || raw.trim().isEmpty()) throw new IOException("YouTube không trả kết quả, kiểm tra kết nối mạng");
        return raw;
    }

    private static String browseRaw(String browseId, String continuation) throws IOException {
        String payload;
        try {
            JSONObject client = new JSONObject().put("clientName", "WEB")
                    .put("clientVersion", CLIENT_VERSION).put("hl", "vi").put("gl", "VN");
            JSONObject body = new JSONObject().put("context", new JSONObject().put("client", client));
            if (continuation != null) body.put("continuation", continuation);
            else body.put("browseId", browseId);
            payload = body.toString();
        } catch (JSONException e) {
            throw new IOException("Không tạo được yêu cầu");
        }
        String raw = postJson("https://www.youtube.com/youtubei/v1/browse?prettyPrint=false",
                payload, WEB_UA, "1", CLIENT_VERSION);
        if (raw == null || raw.trim().isEmpty()) throw new IOException("YouTube không trả kết quả");
        return raw;
    }

    /**
     * Tìm đúng tập {@code episode} của phim đang xem (nút "Tìm tập N"): thử vài câu tìm, mỗi câu đọc hai trang kết quả,
     * dừng khi thấy. Trả về các video có số tập đó thuộc cùng phim (cùng kênh lên trước); rỗng nếu không thấy.
     */
    public static List<FbExtractor.RelatedItem> findEpisode(FbExtractor.Video current, int episode) {
        List<FbExtractor.RelatedItem> found = new ArrayList<FbExtractor.RelatedItem>();
        if (current == null || current.title == null || episode <= 0) return found;
        String title = current.title;
        String channel = current.channel == null ? "" : current.channel;
        EpisodeTitle cur = EpisodeTitle.parse(title);
        Set<String> seen = new HashSet<String>();
        if (current.id != null) seen.add(current.id);
        int budget = 6;
        for (String query : SeriesScanPlan.episodeQueries(title, channel, episode)) {
            String token = null;
            for (int p = 0; p < 2 && budget > 0; p++) {
                budget--;
                try {
                    SearchPage page = search(query, token);
                    List<FbExtractor.RelatedItem> batch = new ArrayList<FbExtractor.RelatedItem>();
                    addSeriesMatches(page.items, title, cur, seen, batch);
                    for (FbExtractor.RelatedItem it : batch) {
                        if (SeriesScanPlan.coversEpisode(title, it.title, episode)) found.add(it);
                    }
                    token = page.continuation;
                } catch (Exception e) {
                    break;
                }
                if (!found.isEmpty() || token == null) break;
            }
            if (!found.isEmpty() || budget <= 0) break;
        }
        return SeriesScanPlan.channelFirst(found, channel);
    }

    // ==================== DANH SÁCH PHÁT ====================

    /** Đọc kết quả tìm kiếm có lọc "Danh sách phát": mã, tên, kênh, số video. */
    static List<SeriesScanPlan.PlaylistRef> parsePlaylistRefs(String raw) {
        List<SeriesScanPlan.PlaylistRef> out = new ArrayList<SeriesScanPlan.PlaylistRef>();
        try {
            walkPlaylistRefs(new JSONObject(raw), out, new HashSet<String>(), 0);
        } catch (Exception ignored) {
        }
        return out;
    }

    private static void walkPlaylistRefs(Object node, List<SeriesScanPlan.PlaylistRef> out, Set<String> seen, int depth) {
        if (depth > 40 || out.size() >= 20) return;
        if (node instanceof JSONArray) {
            JSONArray arr = (JSONArray) node;
            for (int i = 0; i < arr.length(); i++) walkPlaylistRefs(arr.opt(i), out, seen, depth + 1);
            return;
        }
        if (!(node instanceof JSONObject)) return;
        JSONObject o = (JSONObject) node;
        Iterator<?> keys = o.keys();
        while (keys.hasNext()) {
            String key = (String) keys.next();
            Object child = o.opt(key);
            if (key.equals("playlistRenderer") && child instanceof JSONObject) {
                JSONObject r = (JSONObject) child;
                String id = r.optString("playlistId", "");
                String title = readText(r.optJSONObject("title"));
                String channel = readText(r.optJSONObject("longBylineText"));
                if (channel.isEmpty()) channel = readText(r.optJSONObject("shortBylineText"));
                int count = digits(r.optString("videoCount", ""));
                if (count < 0) count = digits(readText(r.optJSONObject("videoCountText")));
                if (!id.isEmpty() && seen.add(id)) out.add(new SeriesScanPlan.PlaylistRef(id, title, channel, count));
            } else if (key.equals("lockupViewModel") && child instanceof JSONObject) {
                JSONObject lvm = (JSONObject) child;
                if ("LOCKUP_CONTENT_TYPE_PLAYLIST".equals(lvm.optString("contentType", ""))) {
                    String id = lvm.optString("contentId", "");
                    String title = findFirstText(lvm);
                    List<String> texts = new ArrayList<String>();
                    collectContent(lvm.optJSONObject("metadata"), texts, 0);
                    String channel = texts.size() > 1 ? texts.get(1) : "";
                    int count = -1;
                    for (String t : texts) {
                        if (t.toLowerCase(Locale.ROOT).contains("video")) {
                            count = digits(t);
                            if (count >= 0) break;
                        }
                    }
                    if (!id.isEmpty() && seen.add(id)) out.add(new SeriesScanPlan.PlaylistRef(id, title, channel, count));
                }
            } else if (child instanceof JSONObject || child instanceof JSONArray) {
                walkPlaylistRefs(child, out, seen, depth + 1);
            }
        }
    }

    /** Lấy dãy chữ số đầu tiên trong chuỗi ("1.234 video" -> 1234); -1 nếu không có. */
    private static int digits(String s) {
        if (s == null) return -1;
        StringBuilder sb = new StringBuilder();
        boolean started = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '0' && c <= '9') {
                sb.append(c);
                started = true;
            } else if (started && (c == '.' || c == ',')) {
                continue; // dấu ngăn cách hàng nghìn
            } else if (started) {
                break;
            }
            if (sb.length() > 6) break;
        }
        if (sb.length() == 0) return -1;
        try {
            return Integer.parseInt(sb.toString());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** Đọc các video trong trang danh sách phát (browse) hoặc trang tiếp theo của nó; continuation khác null là còn trang sau. */
    static SearchPage parsePlaylistVideos(String raw) {
        List<SearchItem> items = new ArrayList<SearchItem>();
        String[] token = new String[1];
        try {
            walkPlaylistVideos(new JSONObject(raw), items, new HashSet<String>(), token, 0);
        } catch (Exception ignored) {
        }
        return new SearchPage(items, token[0]);
    }

    private static void walkPlaylistVideos(Object node, List<SearchItem> out, Set<String> seen, String[] token, int depth) {
        if (depth > 40 || out.size() >= 250) return;
        if (node instanceof JSONArray) {
            JSONArray arr = (JSONArray) node;
            for (int i = 0; i < arr.length(); i++) walkPlaylistVideos(arr.opt(i), out, seen, token, depth + 1);
            return;
        }
        if (!(node instanceof JSONObject)) return;
        JSONObject o = (JSONObject) node;
        Iterator<?> keys = o.keys();
        while (keys.hasNext()) {
            String key = (String) keys.next();
            Object child = o.opt(key);
            if ((key.equals("playlistVideoRenderer") || key.equals("playlistPanelVideoRenderer"))
                    && child instanceof JSONObject) {
                JSONObject r = (JSONObject) child;
                String vid = r.optString("videoId", "");
                String title = readText(r.optJSONObject("title"));
                if (vid.length() == 11 && !title.isEmpty() && seen.add(vid)) {
                    long dur = parseDurationText(readText(r.optJSONObject("lengthText")));
                    out.add(new SearchItem(vid, title, channelOf(r), "", dur));
                }
            } else if (key.equals("continuationItemRenderer") && child instanceof JSONObject) {
                JSONObject cmd = ((JSONObject) child).optJSONObject("continuationEndpoint");
                cmd = cmd == null ? null : cmd.optJSONObject("continuationCommand");
                String t = cmd == null ? "" : cmd.optString("token", "");
                if (!t.isEmpty() && token[0] == null) token[0] = t;
            } else if (child instanceof JSONObject || child instanceof JSONArray) {
                walkPlaylistVideos(child, out, seen, token, depth + 1);
            }
        }
    }

    /** Tên kênh trong một renderer video (ownerText, longBylineText hoặc shortBylineText). */
    private static String channelOf(JSONObject r) {
        String c = readText(r.optJSONObject("ownerText"));
        if (c.isEmpty()) c = readText(r.optJSONObject("longBylineText"));
        if (c.isEmpty()) c = readText(r.optJSONObject("shortBylineText"));
        return c;
    }

    private static void walkRelated(Object node, String currentTitle,
                                    Set<String> seenIds, List<FbExtractor.RelatedItem> out, int depth) {
        if (depth > 40 || out.size() >= 90) return;
        if (node instanceof JSONArray) {
            JSONArray arr = (JSONArray) node;
            for (int i = 0; i < arr.length(); i++) {
                walkRelated(arr.opt(i), currentTitle, seenIds, out, depth + 1);
            }
            return;
        }
        if (!(node instanceof JSONObject)) return;
        JSONObject o = (JSONObject) node;

        for (String rendererKey : new String[]{"compactVideoRenderer", "playlistPanelVideoRenderer"}) {
            if (!o.has(rendererKey)) continue;
            JSONObject r = o.optJSONObject(rendererKey);
            if (r != null) {
                String vid = r.optString("videoId", null);
                String title = readText(r.optJSONObject("title"));
                long durMs = parseDurationText(readText(r.optJSONObject("lengthText")));
                if (vid != null && vid.length() == 11 && !seenIds.contains(vid) && title.length() >= 3) {
                    seenIds.add(vid);
                    boolean isNext = FbExtractor.isNextOf(currentTitle, title);
                    FbExtractor.RelatedItem item = new FbExtractor.RelatedItem(
                            vid,
                            "https://www.youtube.com/watch?v=" + vid,
                            title,
                            null,
                            durMs,
                            isNext
                    );
                    item.channel = channelOf(r);
                    out.add(item);
                }
            }
        }

        if (o.has("lockupViewModel")) {
            JSONObject lvm = o.optJSONObject("lockupViewModel");
            if (lvm != null) {
                String vid = lvm.optString("contentId", null);
                String title = findFirstText(lvm);
                if (vid != null && vid.length() == 11 && !seenIds.contains(vid) && title.length() >= 3) {
                    seenIds.add(vid);
                    boolean isNext = FbExtractor.isNextOf(currentTitle, title);
                    FbExtractor.RelatedItem item = new FbExtractor.RelatedItem(
                            vid,
                            "https://www.youtube.com/watch?v=" + vid,
                            title,
                            null,
                            0,
                            isNext
                    );
                    List<String> texts = new ArrayList<String>();
                    collectContent(lvm.optJSONObject("metadata"), texts, 0);
                    item.channel = texts.size() > 1 ? texts.get(1) : "";
                    out.add(item);
                }
            }
        }

        Iterator<?> keys = o.keys();
        while (keys.hasNext()) {
            Object child = o.opt((String) keys.next());
            if (child instanceof JSONObject || child instanceof JSONArray) {
                walkRelated(child, currentTitle, seenIds, out, depth + 1);
            }
        }
    }

    private static String findFirstText(JSONObject o) {
        JSONObject meta = o.optJSONObject("metadata");
        if (meta != null) {
            JSONObject lockupMeta = meta.optJSONObject("lockupMetadataViewModel");
            if (lockupMeta != null) {
                JSONObject titleObj = lockupMeta.optJSONObject("title");
                if (titleObj != null) {
                    String content = titleObj.optString("content", "");
                    if (!content.isEmpty()) return content;
                }
            }
        }
        return "";
    }

    private static String readText(JSONObject obj) {
        if (obj == null) return "";
        if (obj.has("simpleText")) return obj.optString("simpleText", "");
        JSONArray runs = obj.optJSONArray("runs");
        if (runs != null) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < runs.length(); i++) {
                JSONObject r = runs.optJSONObject(i);
                if (r != null) sb.append(r.optString("text", ""));
            }
            return sb.toString();
        }
        return "";
    }

    private static long parseDurationText(String text) {
        if (text == null || !text.contains(":")) return 0;
        String[] parts = text.trim().split(":");
        try {
            long totalSec = 0;
            for (String p : parts) {
                totalSec = totalSec * 60 + Integer.parseInt(p.trim());
            }
            return totalSec * 1000L;
        } catch (Exception e) {
            return 0;
        }
    }

    // ==================== TÌM KIẾM ====================

    /** Một kết quả tìm kiếm: video thường (đã bỏ quảng cáo, Shorts, kênh, danh sách phát). */
    public static final class SearchItem {
        public final String id, title, channel, info;
        public final long durationMs;

        public SearchItem(String id, String title, String channel, String info, long durationMs) {
            this.id = id;
            this.title = title;
            this.channel = channel;
            this.info = info;
            this.durationMs = durationMs;
        }

        public String url() {
            return "https://www.youtube.com/watch?v=" + id;
        }

        /** Ảnh bìa cỡ vừa (320x180), YouTube nào cũng có. */
        public String thumbUrl() {
            return "https://i.ytimg.com/vi/" + id + "/mqdefault.jpg";
        }
    }

    /** Một trang kết quả; continuation khác null nghĩa là còn trang sau ("Xem thêm"). */
    public static final class SearchPage {
        public final List<SearchItem> items;
        public final String continuation;

        public SearchPage(List<SearchItem> items, String continuation) {
            this.items = items;
            this.continuation = continuation;
        }
    }

    private static final String CLIENT_VERSION = "2.20261201.00.00";

    private static final Pattern URL_LIKE = Pattern.compile(
            "^(?:https?://|www\\.|m\\.)\\S+$|^\\S*(?:youtube\\.com|youtu\\.be)/\\S*$",
            Pattern.CASE_INSENSITIVE);

    /** Chuỗi trông như một đường link (dù không dùng được), để không đem đi tìm kiếm nhầm. */
    public static boolean looksLikeUrl(String text) {
        return text != null && URL_LIKE.matcher(text.trim()).matches();
    }

    /** Tìm video trên YouTube. continuation null là trang đầu, khác null là trang kế tiếp của lần tìm trước. */
    public static SearchPage search(String query, String continuation) throws IOException {
        String q = query == null ? "" : query.trim();
        if (q.length() > 200) q = q.substring(0, 200);
        if (continuation == null && q.isEmpty()) return new SearchPage(new ArrayList<SearchItem>(), null);
        String payload;
        try {
            JSONObject client = new JSONObject().put("clientName", "WEB")
                    .put("clientVersion", CLIENT_VERSION).put("hl", "vi").put("gl", "VN");
            JSONObject body = new JSONObject().put("context", new JSONObject().put("client", client));
            if (continuation != null) body.put("continuation", continuation);
            else body.put("query", q);
            payload = body.toString();
        } catch (JSONException e) {
            throw new IOException("Không tạo được yêu cầu tìm kiếm");
        }
        String raw = postJson("https://www.youtube.com/youtubei/v1/search?prettyPrint=false",
                payload, WEB_UA, "1", CLIENT_VERSION);
        if (raw == null || raw.trim().isEmpty()) throw new IOException("YouTube không trả kết quả, kiểm tra kết nối mạng");
        return parseSearch(raw);
    }

    // ==================== LỊCH SỬ XEM CỦA TÀI KHOẢN ====================

    /** Chuỗi cookie YouTube của WebView (phiên đăng nhập), hoặc rỗng nếu không có. Chỉ dùng để gọi youtube.com, không ghi ra đâu. */
    static String loginCookie() {
        try {
            String c = CookieManager.getInstance().getCookie("https://www.youtube.com");
            return c == null ? "" : c;
        } catch (Exception e) {
            return "";
        }
    }

    /** Một trang lịch sử xem: danh sách video cùng vài số liệu để bản thử ghi nhật ký (không chứa cookie). */
    public static final class HistoryResult {
        public final SearchPage page;
        public final int httpCode;
        public final int bytes;
        /** Trang trả về có vẻ là trang yêu cầu đăng nhập (phiên đã hết hạn). */
        public final boolean signedOut;
        /** Dòng tóm tắt cho nhật ký chẩn đoán. */
        public final String hint;

        HistoryResult(SearchPage page, int httpCode, int bytes, boolean signedOut, String hint) {
            this.page = page;
            this.httpCode = httpCode;
            this.bytes = bytes;
            this.signedOut = signedOut;
            this.hint = hint;
        }
    }

    /**
     * Đọc một trang lịch sử xem của tài khoản đang đăng nhập (continuation null là trang đầu). Gửi cookie và chữ ký
     * SAPISIDHASH tới youtube.com qua HTTPS như trang YouTube vẫn làm. Lỗi mạng, chưa đăng nhập hay phiên hết hạn
     * thì ném IOException có câu báo lỗi tiếng Việt để hiện cho người dùng.
     */
    public static HistoryResult history(String continuation) throws IOException {
        String cookie = loginCookie();
        String auth = YtAuth.authorization(cookie, System.currentTimeMillis() / 1000L);
        if (auth == null) throw new IOException("Chưa đăng nhập YouTube. Hãy đăng nhập ở Cài đặt, mục Tài khoản YouTube");
        String payload;
        try {
            JSONObject client = new JSONObject().put("clientName", "WEB")
                    .put("clientVersion", CLIENT_VERSION).put("hl", "vi").put("gl", "VN");
            JSONObject context = new JSONObject().put("client", client)
                    .put("user", new JSONObject().put("lockedSafetyMode", false))
                    .put("request", new JSONObject().put("useSsl", true));
            JSONObject body = new JSONObject().put("context", context);
            if (continuation != null) body.put("continuation", continuation);
            else body.put("browseId", "FEhistory");
            payload = body.toString();
        } catch (JSONException e) {
            throw new IOException("Không tạo được yêu cầu lịch sử");
        }
        int[] code = new int[1];
        String raw = postJsonAuth("https://www.youtube.com/youtubei/v1/browse?prettyPrint=false", payload, auth, cookie, code);
        if (code[0] == 401 || code[0] == 403) {
            throw new IOException("Phiên đăng nhập YouTube đã hết hạn (mã " + code[0] + "). Hãy đăng nhập lại ở Cài đặt");
        }
        if (code[0] >= 400) throw new IOException("YouTube trả lỗi mã " + code[0] + ", thử lại sau");
        if (raw == null || raw.trim().isEmpty()) throw new IOException("YouTube không trả kết quả, kiểm tra kết nối mạng");
        SearchPage page = parseSearch(raw);
        return new HistoryResult(page, code[0], raw.length(), looksSignedOut(raw), historyHint(raw, page, code[0]));
    }

    /** Phản hồi trông như trang bắt đăng nhập (chỉ có ý nghĩa khi không đọc được video nào). */
    static boolean looksSignedOut(String raw) {
        return raw != null && (raw.contains("signInEndpoint") || raw.contains("ServiceLogin"));
    }

    /** Tóm tắt một phản hồi lịch sử cho nhật ký chẩn đoán: mã HTTP, kích thước, số mục, có trang sau, loại thẻ video thấy được. */
    static String historyHint(String raw, SearchPage page, int httpCode) {
        return "HTTP " + httpCode + ", " + (raw == null ? 0 : raw.length()) + " ký tự, " + page.items.size() + " mục"
                + ", trang sau " + (page.continuation != null ? "có" : "không")
                + " | videoRenderer " + (raw != null && raw.contains("\"videoRenderer\"") ? "có" : "không")
                + ", lockupViewModel " + (raw != null && raw.contains("\"lockupViewModel\"") ? "có" : "không")
                + ", yêu cầu đăng nhập " + (looksSignedOut(raw) ? "có" : "không");
    }

    /** Gợi ý từ khóa khi đang gõ (tối đa 8). Lỗi mạng thì ném IOException để nơi gọi bỏ qua. */
    public static List<String> suggest(String text) throws IOException {
        String q = text == null ? "" : text.trim();
        if (q.length() < 2) return new ArrayList<String>();
        if (q.length() > 100) q = q.substring(0, 100);
        String raw = getText("https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&hl=vi&q="
                + java.net.URLEncoder.encode(q, "UTF-8"));
        return parseSuggestions(raw, q);
    }

    /**
     * Đọc phản hồi gợi ý, dạng ["từ khóa",["gợi ý 1","gợi ý 2"]] (có thể bọc trong hàm JSONP, phần tử có thể là
     * mảng ["gợi ý",0]). Bỏ gợi ý trùng, rỗng và trùng hệt với chữ đang gõ. Hỏng thì trả danh sách rỗng.
     */
    static List<String> parseSuggestions(String raw, String typed) {
        List<String> out = new ArrayList<String>();
        if (raw == null) return out;
        try {
            int a = raw.indexOf('[');
            int b = raw.lastIndexOf(']');
            if (a < 0 || b <= a) return out;
            JSONArray root = new JSONArray(raw.substring(a, b + 1));
            JSONArray list = root.optJSONArray(1);
            if (list == null) return out;
            String typedLower = typed == null ? "" : typed.trim().toLowerCase(Locale.ROOT);
            Set<String> seen = new HashSet<String>();
            for (int i = 0; i < list.length() && out.size() < 8; i++) {
                Object o = list.opt(i);
                if (o instanceof JSONArray) o = ((JSONArray) o).opt(0);
                if (!(o instanceof String)) continue;
                String t = ((String) o).replaceAll("\\s+", " ").trim();
                String key = t.toLowerCase(Locale.ROOT);
                if (t.isEmpty() || key.equals(typedLower) || !seen.add(key)) continue;
                out.add(t);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    /** Đọc JSON kết quả tìm kiếm (cả trang đầu lẫn trang "Xem thêm"). Không ném lỗi, hỏng thì trả danh sách rỗng. */
    static SearchPage parseSearch(String raw) {
        List<SearchItem> items = new ArrayList<SearchItem>();
        String[] token = new String[1];
        try {
            walkSearch(new JSONObject(raw), items, new HashSet<String>(), token, 0);
        } catch (Exception ignored) {
        }
        return new SearchPage(items, token[0]);
    }

    private static boolean skipSearchKey(String key) {
        String k = key.toLowerCase(Locale.ROOT);
        return k.startsWith("adslot") || k.contains("pyv") || k.contains("promoted") || k.contains("adrenderer")
                || k.equals("reelshelfrenderer") || k.equals("shortslockupviewmodel") || k.contains("shortsshelf")
                || k.equals("playlistrenderer") || k.equals("channelrenderer") || k.equals("radiorenderer");
    }

    private static void walkSearch(Object node, List<SearchItem> out, Set<String> seen, String[] token, int depth) {
        if (depth > 40) return;
        if (node instanceof JSONArray) {
            JSONArray arr = (JSONArray) node;
            for (int i = 0; i < arr.length(); i++) walkSearch(arr.opt(i), out, seen, token, depth + 1);
            return;
        }
        if (!(node instanceof JSONObject)) return;
        JSONObject o = (JSONObject) node;
        Iterator<?> keys = o.keys();
        while (keys.hasNext()) {
            String key = (String) keys.next();
            Object child = o.opt(key);
            if (skipSearchKey(key)) continue;
            if (key.equals("videoRenderer") && child instanceof JSONObject) {
                addVideoRenderer((JSONObject) child, out, seen);
            } else if (key.equals("lockupViewModel") && child instanceof JSONObject) {
                addLockup((JSONObject) child, out, seen);
            } else if (key.equals("continuationItemRenderer") && child instanceof JSONObject) {
                JSONObject cmd = ((JSONObject) child).optJSONObject("continuationEndpoint");
                cmd = cmd == null ? null : cmd.optJSONObject("continuationCommand");
                String t = cmd == null ? "" : cmd.optString("token", "");
                if (!t.isEmpty() && token[0] == null) token[0] = t;
            } else if (child instanceof JSONObject || child instanceof JSONArray) {
                walkSearch(child, out, seen, token, depth + 1);
            }
        }
    }

    private static void addVideoRenderer(JSONObject r, List<SearchItem> out, Set<String> seen) {
        String vid = r.optString("videoId", "");
        String title = readText(r.optJSONObject("title"));
        if (vid.length() != 11 || title.length() < 1 || seen.contains(vid)) return;
        JSONObject nav = r.optJSONObject("navigationEndpoint");
        if (nav != null && nav.has("reelWatchEndpoint")) return; // Shorts
        String channel = readText(r.optJSONObject("ownerText"));
        if (channel.isEmpty()) channel = readText(r.optJSONObject("longBylineText"));
        if (channel.isEmpty()) channel = readText(r.optJSONObject("shortBylineText"));
        long dur = parseDurationText(readText(r.optJSONObject("lengthText")));
        String views = readText(r.optJSONObject("shortViewCountText"));
        if (views.isEmpty()) views = readText(r.optJSONObject("viewCountText"));
        String when = readText(r.optJSONObject("publishedTimeText"));
        seen.add(vid);
        out.add(new SearchItem(vid, title, channel, joinInfo(views, when), dur));
    }

    private static final Pattern DURATION = Pattern.compile("^\\d{1,2}(?::\\d{2}){1,2}$");

    private static void addLockup(JSONObject lvm, List<SearchItem> out, Set<String> seen) {
        if (!"LOCKUP_CONTENT_TYPE_VIDEO".equals(lvm.optString("contentType", ""))) return; // bỏ danh sách phát, kênh
        String vid = lvm.optString("contentId", "");
        String title = findFirstText(lvm);
        if (vid.length() != 11 || title.isEmpty() || seen.contains(vid)) return;
        List<String> texts = new ArrayList<String>();
        collectContent(lvm.optJSONObject("metadata"), texts, 0);
        String channel = texts.size() > 1 ? texts.get(1) : "";
        StringBuilder rest = new StringBuilder();
        for (int i = 2; i < texts.size() && i < 4; i++) {
            if (rest.length() > 0) rest.append(" · ");
            rest.append(texts.get(i));
        }
        long dur = parseDurationText(findDurationText(lvm.optJSONObject("contentImage"), 0));
        seen.add(vid);
        out.add(new SearchItem(vid, title, channel, rest.toString(), dur));
    }

    /** Tìm chuỗi dạng 12:34 hoặc 1:02:03 (nhãn thời lượng trên ảnh bìa) trong nhánh JSON. */
    private static String findDurationText(Object node, int depth) {
        if (depth > 12) return "";
        if (node instanceof String) {
            String t = ((String) node).trim();
            return DURATION.matcher(t).matches() ? t : "";
        }
        if (node instanceof JSONArray) {
            JSONArray arr = (JSONArray) node;
            for (int i = 0; i < arr.length(); i++) {
                String t = findDurationText(arr.opt(i), depth + 1);
                if (!t.isEmpty()) return t;
            }
        } else if (node instanceof JSONObject) {
            JSONObject o = (JSONObject) node;
            Iterator<?> keys = o.keys();
            while (keys.hasNext()) {
                String t = findDurationText(o.opt((String) keys.next()), depth + 1);
                if (!t.isEmpty()) return t;
            }
        }
        return "";
    }

    /** Gom mọi chuỗi "content" trong nhánh JSON theo thứ tự xuất hiện (tiêu đề, kênh, lượt xem...). */
    private static void collectContent(Object node, List<String> out, int depth) {
        if (depth > 12 || out.size() > 12) return;
        if (node instanceof JSONArray) {
            JSONArray arr = (JSONArray) node;
            for (int i = 0; i < arr.length(); i++) collectContent(arr.opt(i), out, depth + 1);
        } else if (node instanceof JSONObject) {
            JSONObject o = (JSONObject) node;
            Object c = o.opt("content");
            if (c instanceof String && !((String) c).isEmpty()) out.add((String) c);
            Iterator<?> keys = o.keys();
            while (keys.hasNext()) {
                Object child = o.opt((String) keys.next());
                if (child instanceof JSONObject || child instanceof JSONArray) collectContent(child, out, depth + 1);
            }
        }
    }

    private static String joinInfo(String a, String b) {
        if (a.isEmpty()) return b;
        return b.isEmpty() ? a : a + " · " + b;
    }

    private static String getText(String targetUrl) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(targetUrl).openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(10000);
        conn.setRequestProperty("User-Agent", WEB_UA);
        InputStream in = conn.getResponseCode() < 400 ? conn.getInputStream() : conn.getErrorStream();
        return readStream(in);
    }

    private static String postJson(String targetUrl, String jsonBody,
                                   String userAgent, String clientId, String clientVersion) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(targetUrl).openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(20000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        conn.setRequestProperty("User-Agent", userAgent);
        conn.setRequestProperty("X-YouTube-Client-Name", clientId);
        conn.setRequestProperty("X-YouTube-Client-Version", clientVersion);

        byte[] out = jsonBody.getBytes("UTF-8");
        OutputStream os = conn.getOutputStream();
        os.write(out);
        os.close();

        InputStream in = conn.getResponseCode() < 400 ? conn.getInputStream() : conn.getErrorStream();
        return readStream(in);
    }

    /** POST JSON kèm cookie và chữ ký đăng nhập; mã HTTP trả về qua codeOut[0]. Không bao giờ ghi các giá trị này ra nhật ký. */
    private static String postJsonAuth(String targetUrl, String jsonBody, String authorization, String cookie,
                                       int[] codeOut) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(targetUrl).openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(20000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        conn.setRequestProperty("User-Agent", WEB_UA);
        conn.setRequestProperty("X-YouTube-Client-Name", "1");
        conn.setRequestProperty("X-YouTube-Client-Version", CLIENT_VERSION);
        conn.setRequestProperty("Authorization", authorization);
        conn.setRequestProperty("Cookie", cookie);
        conn.setRequestProperty("Origin", YtAuth.ORIGIN);
        conn.setRequestProperty("X-Origin", YtAuth.ORIGIN);
        conn.setRequestProperty("X-Goog-AuthUser", "0");
        conn.setRequestProperty("X-Youtube-Bootstrap-Logged-In", "true");
        OutputStream os = conn.getOutputStream();
        os.write(jsonBody.getBytes("UTF-8"));
        os.close();
        codeOut[0] = conn.getResponseCode();
        InputStream in = codeOut[0] < 400 ? conn.getInputStream() : conn.getErrorStream();
        return readStream(in);
    }

    private static String readStream(InputStream in) throws IOException {
        if (in == null) return "";
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        byte[] tmp = new byte[4096];
        int n;
        while ((n = in.read(tmp)) != -1) buf.write(tmp, 0, n);
        in.close();
        return buf.toString("UTF-8");
    }
}