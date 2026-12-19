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

        String payload = "{"
                + "\"videoId\":\"" + current.id + "\","
                + "\"context\":{\"client\":{"
                + "\"clientName\":\"WEB\","
                + "\"clientVersion\":\"2.20261201.00.00\","
                + "\"hl\":\"vi\",\"gl\":\"VN\""
                + "}}}";

        try {
            String raw = postJson(
                    "https://www.youtube.com/youtubei/v1/next?prettyPrint=false",
                    payload, WEB_UA, "1", "2.20261201.00.00");
            JSONObject root = new JSONObject(raw);

            Set<String> seenIds = new HashSet<String>();
            seenIds.add(current.id);
            String title = current.title;
            EpisodeTitle cur = EpisodeTitle.parse(title);

            walkRelated(root, title, seenIds, results, 0);

            // Tìm bù: YouTube hay chỉ gợi ý vài tập, nên tìm thêm theo tên series để lấp các tập còn thiếu.
            // Thử lần lượt: tên đầy đủ, vài từ khóa chính, "tên + tập kế tiếp", tên không dấu... (cho tới khi đủ)
            if (cur.episode > 0 && !cur.finalEp) {
                int budget = (deep ? SeriesQueries.DEEP_CALLS : SeriesQueries.NORMAL_CALLS) - 1; // 1 lần đã gọi ở trên
                int enough = deep ? 6 : 3;
                for (String query : SeriesQueries.build(title, deep)) {
                    if (budget <= 0 || !FbExtractor.needMore(results, cur, enough)) break;
                    budget--;
                    try {
                        SearchPage page = search(query, null);
                        for (SearchItem si : page.items) {
                            if (si.id == null || seenIds.contains(si.id)) continue;
                            if (!FbExtractor.isSameSeries(cur.base, si.title)
                                    && SeriesMatch.level(title, si.title) != SeriesMatch.STRONG) continue;
                            seenIds.add(si.id);
                            results.add(new FbExtractor.RelatedItem(si.id, si.url(), si.title, null, si.durationMs,
                                    FbExtractor.isNextOf(title, si.title)));
                        }
                    } catch (Exception ignored) {
                    }
                }
            }

            return FbExtractor.sortScanResults(results, cur, 30);
        } catch (Exception ignored) {
            return results;
        }
    }

    private static void walkRelated(Object node, String currentTitle,
                                    Set<String> seenIds, List<FbExtractor.RelatedItem> out, int depth) {
        if (depth > 40 || out.size() >= 30) return;
        if (node instanceof JSONArray) {
            JSONArray arr = (JSONArray) node;
            for (int i = 0; i < arr.length(); i++) {
                walkRelated(arr.opt(i), currentTitle, seenIds, out, depth + 1);
            }
            return;
        }
        if (!(node instanceof JSONObject)) return;
        JSONObject o = (JSONObject) node;

        if (o.has("compactVideoRenderer")) {
            JSONObject r = o.optJSONObject("compactVideoRenderer");
            if (r != null) {
                String vid = r.optString("videoId", null);
                String title = readText(r.optJSONObject("title"));
                long durMs = parseDurationText(readText(r.optJSONObject("lengthText")));
                if (vid != null && vid.length() == 11 && !seenIds.contains(vid) && title.length() >= 3) {
                    seenIds.add(vid);
                    boolean isNext = FbExtractor.isNextOf(currentTitle, title);
                    out.add(new FbExtractor.RelatedItem(
                            vid,
                            "https://www.youtube.com/watch?v=" + vid,
                            title,
                            null,
                            durMs,
                            isNext
                    ));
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
                    out.add(new FbExtractor.RelatedItem(
                            vid,
                            "https://www.youtube.com/watch?v=" + vid,
                            title,
                            null,
                            0,
                            isNext
                    ));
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