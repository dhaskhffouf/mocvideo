package app.mocvideo;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.parsers.DocumentBuilderFactory;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/** Đọc link video và tìm các phần tiếp theo từ trang Facebook (video công khai). */
public final class FbExtractor {

    public static final class Stream {
        public String url;
        public String codecs = "";
        public int width, height, bandwidth;

        public int shortSide() {
            return width > 0 && height > 0 ? Math.min(width, height) : height;
        }

        public String label() {
            int s = shortSide();
            return s > 0 ? s + "p" : "HD";
        }
    }

    public static final class RelatedItem {
        public final String id;
        public final String url;
        public final String title;
        public final String thumbnail;
        public final long durationMs;
        public final boolean isNextPart;
        /** Tập có số nhỏ hơn tập đang xem của cùng series (hiện nhãn "Tập trước"). */
        public final boolean isPrevPart;
        /**
         * Có số tập và giống tên phim đang xem nhưng chưa chắc cùng bộ (khớp yếu): vẫn xếp theo số tập cho dễ tìm,
         * nhưng nhãn là "Liên quan" và nút "Tiếp" không bao giờ tự chọn.
         */
        public final boolean weakSeries;

        public RelatedItem(String id, String url, String title, String thumbnail, long durationMs, boolean isNextPart) {
            this(id, url, title, thumbnail, durationMs, isNextPart, false);
        }

        public RelatedItem(String id, String url, String title, String thumbnail, long durationMs,
                           boolean isNextPart, boolean isPrevPart) {
            this(id, url, title, thumbnail, durationMs, isNextPart, isPrevPart, false);
        }

        public RelatedItem(String id, String url, String title, String thumbnail, long durationMs,
                           boolean isNextPart, boolean isPrevPart, boolean weakSeries) {
            this.id = id;
            this.url = url;
            this.title = title;
            this.thumbnail = thumbnail;
            this.durationMs = durationMs;
            this.isNextPart = isNextPart;
            this.isPrevPart = isPrevPart;
            this.weakSeries = weakSeries;
        }
    }

    public static final class Video {
        public String platform = "fb"; // "fb" hoặc "yt"
        public String id;
        public String title;
        public String hdUrl, sdUrl;
        public String thumbnail;
        public long durationMs;
        public boolean isMusic; // YouTube: đoán từ danh mục, kênh và tiêu đề (xem MediaKind)
        public String sourceUrl;
        public String rawHtml;
        public final List<Stream> videoStreams = new ArrayList<Stream>();
        public final List<Stream> audioStreams = new ArrayList<Stream>();
        public final List<RelatedItem> initialCandidates = new ArrayList<RelatedItem>();

        public boolean hasMedia() {
            return hdUrl != null || sdUrl != null || !videoStreams.isEmpty();
        }

        public List<Stream> rankedVideoStreams() {
            List<Stream> sorted = new ArrayList<Stream>(videoStreams);
            Collections.sort(sorted, new Comparator<Stream>() {
                @Override
                public int compare(Stream a, Stream b) {
                    int diff = Integer.compare(b.shortSide(), a.shortSide());
                    return diff != 0 ? diff : Integer.compare(b.bandwidth, a.bandwidth);
                }
            });
            List<Stream> unique = new ArrayList<Stream>();
            Set<Integer> seenHeights = new HashSet<Integer>();
            for (Stream s : sorted) {
                int label = s.shortSide();
                if (label > 0 && seenHeights.add(label)) {
                    unique.add(s);
                }
            }
            return unique;
        }

        public Stream bestAudioStream() {
            Stream best = null;
            for (Stream a : audioStreams) {
                if (best == null || a.bandwidth > best.bandwidth) best = a;
            }
            return best;
        }

        public List<String> availableQualities() {
            List<String> list = new ArrayList<String>();
            List<Stream> ranked = rankedVideoStreams();
            if (!ranked.isEmpty() && bestAudioStream() != null) {
                for (Stream s : ranked) {
                    list.add(s.label());
                }
            } else {
                if (hdUrl != null) list.add("HD");
                if (sdUrl != null) list.add("SD");
            }
            return list;
        }

        public Stream videoStreamForLabel(String qualityLabel) {
            List<Stream> ranked = rankedVideoStreams();
            if (ranked.isEmpty() || bestAudioStream() == null) return null;
            if (qualityLabel != null) {
                for (Stream s : ranked) {
                    if (s.label().equalsIgnoreCase(qualityLabel)) return s;
                }
            }
            return ranked.get(0);
        }

        public String urlForQuality(String quality) {
            if ("SD".equals(quality) && sdUrl != null) return sdUrl;
            if ("HD".equals(quality) && hdUrl != null) return hdUrl;
            return hdUrl != null ? hdUrl : sdUrl;
        }
    }

    public static final class ExtractException extends IOException {
        public ExtractException(String message) { super(message); }
    }

    private static final Pattern LINK = Pattern.compile(
            "(?:https?://)?(?:[\\w-]+\\.)*(?:facebook\\.com|fb\\.watch|fb\\.com)/[^\\s\"'<>]*",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern REEL = Pattern.compile("/reel/(\\d+)");
    private static final Pattern IDS = Pattern.compile(
            "/reel/(\\d+)|/videos/(?:[^/?#]+/)?(\\d+)|/(?:watch(?:/live)?/?|video\\.php|video/embed)\\?(?:[^#]*&)?v=(\\d+)");

    public static boolean isFacebookUrl(String url) {
        if (url == null) return false;
        try {
            URI u = new URI(url.split("[?#]", 2)[0]);
            String host = u.getHost() == null ? "" : u.getHost().toLowerCase(Locale.ROOT);
            if (!"https".equalsIgnoreCase(u.getScheme()) && !"http".equalsIgnoreCase(u.getScheme())) return false;
            for (String d : new String[]{"facebook.com", "fb.watch", "fb.com"}) {
                if (host.equals(d) || host.endsWith("." + d)) return true;
            }
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    /** Lấy link Facebook đầu tiên trong đoạn chữ được dán hoặc chia sẻ. */
    public static String findLink(String text) {
        if (text == null) return null;
        Matcher m = LINK.matcher(text);
        while (m.find()) {
            if (m.start() > 0) {
                char before = text.charAt(m.start() - 1);
                if (Character.isLetterOrDigit(before) || before == '-' || before == '.') continue;
            }
            String url = m.group();
            if (!url.toLowerCase(Locale.ROOT).startsWith("http")) url = "https://" + url;
            if (isFacebookUrl(url)) return url;
        }
        return null;
    }

    public static String videoIdFromUrl(String url) {
        Matcher m = IDS.matcher(url);
        if (!m.find()) return null;
        for (int i = 1; i <= m.groupCount(); i++) {
            if (m.group(i) != null) return m.group(i);
        }
        return null;
    }

    static String pageUrlFor(String url) {
        Matcher reel = REEL.matcher(url);
        if (reel.find()) return "https://www.facebook.com/watch/?v=" + reel.group(1);
        return url.replace("://m.facebook.com/", "://www.facebook.com/")
                .replace("://web.facebook.com/", "://www.facebook.com/");
    }

    /**
     * Ảnh bìa của một video Facebook, chỉ đọc phần đầu trang (không tải cả trang). Trả null khi trang không có ảnh
     * hoặc Facebook đòi đăng nhập (video không công khai); lỗi mạng thì ném IOException để thử lại sau.
     */
    public static String coverImage(String link) throws IOException {
        Http.Page page = Http.getHead(pageUrlFor(link));
        if (page.url.matches("(?i)https://[^/]+/login(?:[/.?].*)?")) return null;
        return ogImage(page.body);
    }

    public static Video extract(String link) throws IOException {
        Http.Page page = Http.getPage(pageUrlFor(link));
        String wanted = videoIdFromUrl(link);
        if (wanted == null) {
            wanted = videoIdFromUrl(page.url);
            if (REEL.matcher(page.url).find()) page = Http.getPage(pageUrlFor(page.url));
        }
        if (page.url.matches("(?i)https://[^/]+/login(?:[/.?].*)?")) {
            throw new ExtractException("Facebook đòi đăng nhập. Video này có thể không công khai.");
        }
        Video v = parse(page.body, wanted, link);
        v.platform = "fb";
        v.sourceUrl = page.url;
        return v;
    }

    public static Video parse(String html, String wanted, String link) throws ExtractException {
        Map<String, Video> found = new LinkedHashMap<String, Video>();
        int blocks = 0;
        int at = 0;
        while ((at = html.indexOf("<script", at)) >= 0) {
            int open = html.indexOf('>', at);
            if (open < 0) break;
            int close = html.indexOf("</script>", open);
            if (close < 0) break;
            if (html.substring(at, open).contains("application/json")) {
                String body = html.substring(open + 1, close);
                if (body.contains("dash_manifest") || body.contains("playable_url")
                        || body.contains("browser_native") || body.contains("progressive_url")
                        || body.contains("base_url") || body.contains("manifest_xml")
                        || body.contains("_src") || body.contains("savable_description")) {
                    blocks++;
                    try {
                        walk(new JSONTokener(body).nextValue(), null, found, 0);
                    } catch (Exception ignored) {
                    }
                }
            }
            at = close;
        }

        Map<String, Video> usable = new LinkedHashMap<String, Video>();
        for (Map.Entry<String, Video> e : found.entrySet()) {
            if (e.getValue().hasMedia()) usable.put(e.getKey(), e.getValue());
        }
        Video video = wanted != null ? usable.get(wanted) : null;
        if (video == null && !usable.isEmpty() && (wanted == null || usable.size() == 1)) {
            video = usable.values().iterator().next();
        }
        if (video == null) {
            if (html.contains("id=\"login_form\"") || html.contains("You must log in to continue")) {
                throw new ExtractException("Facebook đòi đăng nhập. Video này có thể không công khai.");
            }
            throw new ExtractException("Không thấy dữ liệu video trong trang. Có thể video không công khai "
                    + "hoặc Facebook đã đổi cấu trúc trang.\n(trang " + html.length() / 1024 + " KB, "
                    + blocks + " khối dữ liệu, " + usable.size() + " video, mã cần tìm " + wanted + ")");
        }
        if (video.id == null || video.id.length() == 0) {
            video.id = wanted != null ? wanted : "link" + Integer.toHexString(link.hashCode());
        }
        if (video.title == null) video.title = pageTitle(html);
        if (video.title == null) video.title = "Video " + video.id;
        if (video.thumbnail == null) video.thumbnail = ogImage(html);
        video.title = cleanTitle(video.title.replaceAll("\\s+", " ").trim());
        if (video.title.length() > 160) video.title = video.title.substring(0, 160).trim() + "…";
        video.sourceUrl = link;
        video.rawHtml = html;

        for (Map.Entry<String, Video> e : found.entrySet()) {
            Video other = e.getValue();
            if (other == null || other.id == null || other.id.equals(video.id)) continue;
            if (other.title != null && other.title.trim().length() >= 3) {
                String t = cleanTitle(other.title.replaceAll("\\s+", " ").trim());
                video.initialCandidates.add(new RelatedItem(
                        other.id,
                        "https://www.facebook.com/watch/?v=" + other.id,
                        t,
                        other.thumbnail,
                        other.durationMs,
                        false
                ));
            }
        }
        return video;
    }

    // ==================== TÌM PHẦN TIẾP THEO / VIDEO LIÊN QUAN FACEBOOK ====================

    public static List<RelatedItem> findRelatedVideos(Video current) {
        List<RelatedItem> results = new ArrayList<RelatedItem>();
        if (current == null) return results;

        Set<String> seenIds = new HashSet<String>();
        if (current.id != null) seenIds.add(current.id);

        String baseTitle = extractBaseSeriesTitle(current.title);
        int currentPart = extractPartNumber(current.title);

        for (RelatedItem cand : current.initialCandidates) {
            if (cand.id == null || seenIds.contains(cand.id)) continue;
            seenIds.add(cand.id);
            boolean isNext = isLikelyNextPart(baseTitle, currentPart, cand.title);
            results.add(new RelatedItem(cand.id, cand.url, cand.title, cand.thumbnail, cand.durationMs, isNext));
        }

        String html = current.rawHtml;
        if ((html == null || html.isEmpty()) && current.sourceUrl != null) {
            try {
                html = Http.getPage(pageUrlFor(current.sourceUrl)).body;
            } catch (Exception ignored) {
            }
        }
        if (html != null) {
            parseCandidatesFromHtml(html, baseTitle, currentPart, seenIds, results);
        }

        if (countNextParts(results) < 4 && html != null) {
            String channelVideosUrl = extractChannelVideosUrl(html, current.sourceUrl);
            if (channelVideosUrl != null) {
                try {
                    Http.Page channelPage = Http.getPage(channelVideosUrl);
                    parseCandidatesFromHtml(channelPage.body, baseTitle, currentPart, seenIds, results);
                } catch (Exception ignored) {
                }
            }
        }

        if (countNextParts(results) < 3 && baseTitle.length() >= 4) {
            try {
                String query = URLEncoder.encode(baseTitle, "UTF-8");
                String searchUrl = "https://www.facebook.com/watch/search/?q=" + query;
                Http.Page searchPage = Http.getPage(searchUrl);
                parseCandidatesFromHtml(searchPage.body, baseTitle, currentPart, seenIds, results);
            } catch (Exception ignored) {
            }
        }

        List<RelatedItem> nextParts = new ArrayList<RelatedItem>();
        List<RelatedItem> others = new ArrayList<RelatedItem>();
        for (RelatedItem item : results) {
            if (item.isNextPart) nextParts.add(item);
            else others.add(item);
        }
        Collections.sort(nextParts, new Comparator<RelatedItem>() {
            @Override
            public int compare(RelatedItem a, RelatedItem b) {
                int pa = extractPartNumber(a.title);
                int pb = extractPartNumber(b.title);
                if (pa > 0 && pb > 0 && pa != pb) return Integer.compare(pa, pb);
                return 0;
            }
        });

        List<RelatedItem> finalList = new ArrayList<RelatedItem>(nextParts);
        finalList.addAll(others);
        return finalList.size() > 15 ? finalList.subList(0, 15) : finalList;
    }

    private static int countNextParts(List<RelatedItem> list) {
        int c = 0;
        for (RelatedItem item : list) {
            if (item.isNextPart) c++;
        }
        return c;
    }

    private static void parseCandidatesFromHtml(String html, String baseTitle, int currentPart,
                                                Set<String> seenIds, List<RelatedItem> out) {
        if (html == null) return;
        Map<String, Video> found = new LinkedHashMap<String, Video>();
        int at = 0;
        while ((at = html.indexOf("<script", at)) >= 0) {
            int open = html.indexOf('>', at);
            if (open < 0) break;
            int close = html.indexOf("</script>", open);
            if (close < 0) break;
            if (html.substring(at, open).contains("application/json")) {
                String body = html.substring(open + 1, close);
                if (body.contains("savable_description") || body.contains("playable_duration_in_ms")
                        || body.contains("video_id") || body.contains("\"__typename\":\"Video\"")) {
                    try {
                        walk(new JSONTokener(body).nextValue(), null, found, 0);
                    } catch (Exception ignored) {
                    }
                }
            }
            at = close;
        }
        for (Map.Entry<String, Video> e : found.entrySet()) {
            Video v = e.getValue();
            if (v == null || v.id == null || seenIds.contains(v.id)) continue;
            if (v.title == null || v.title.trim().length() < 3) continue;
            String title = cleanTitle(v.title.replaceAll("\\s+", " ").trim());
            if (title.startsWith("http")) continue;
            seenIds.add(v.id);
            boolean isNext = isLikelyNextPart(baseTitle, currentPart, title);
            out.add(new RelatedItem(
                    v.id,
                    "https://www.facebook.com/watch/?v=" + v.id,
                    title,
                    v.thumbnail,
                    v.durationMs,
                    isNext
            ));
        }

        Pattern p = Pattern.compile(
                "\"(?:video_id|id)\"\\s*:\\s*\"(\\d{10,20})\"[^{}]{0,600}?\"(?:name|title|text)\"\\s*:\\s*\"([^\"]{4,200})\"");
        Matcher m = p.matcher(html);
        while (m.find()) {
            String vid = m.group(1);
            if (seenIds.contains(vid)) continue;
            String rawTitle = unescapeJson(m.group(2));
            String title = cleanTitle(rawTitle.replaceAll("\\s+", " ").trim());
            if (title.length() < 4 || title.startsWith("http") || title.equals("Facebook") || title.equals("Watch")) {
                continue;
            }
            seenIds.add(vid);
            boolean isNext = isLikelyNextPart(baseTitle, currentPart, title);
            out.add(new RelatedItem(
                    vid,
                    "https://www.facebook.com/watch/?v=" + vid,
                    title,
                    null,
                    0,
                    isNext
            ));
        }
    }

    private static String extractChannelVideosUrl(String html, String sourceUrl) {
        if (sourceUrl != null) {
            Matcher u = Pattern.compile("https://(?:www\\.)?facebook\\.com/([a-zA-Z0-9._-]+)/videos/\\d+").matcher(sourceUrl);
            if (u.find() && !"watch".equalsIgnoreCase(u.group(1)) && !"reel".equalsIgnoreCase(u.group(1))) {
                return "https://www.facebook.com/" + u.group(1) + "/videos";
            }
        }
        Matcher m = Pattern.compile(
                "\"url\"\\s*:\\s*\"(https:\\\\/\\\\/www\\.facebook\\.com\\\\/[a-zA-Z0-9._-]+\\\\/videos)\"").matcher(html);
        if (m.find()) {
            return m.group(1).replace("\\/", "/");
        }
        return null;
    }

    static final String PART_WORDS = "tập|tap|phần|phan|part|episode|ep|p";

    /**
     * Tên series, bỏ số tập và phần thừa. Số tập đứng cuối ("Phim X Tập 3 | ...") thì lấy phần trước số tập;
     * số tập đứng đầu tiêu đề ("P3 Phim X ...") thì lấy phần sau số tập.
     */
    public static String extractBaseSeriesTitle(String title) {
        if (title == null) return "";
        String s = cleanTitle(title);
        s = s.replaceAll("#\\S+", " ");
        Matcher m = Pattern.compile("(?i)\\b(?:" + PART_WORDS + ")\\s*\\d+").matcher(s);
        if (m.find()) {
            String before = s.substring(0, m.start());
            if (MediaKind.flat(before).trim().length() < 4) {
                s = s.substring(m.end()).replaceFirst("^[\\s:.,\\-–—|)\\]]+", "");
            } else {
                s = before;
            }
        }
        s = s.replaceAll("(?i)\\b(full|trọn bộ|thuyết minh|vietsub|lồng tiếng|hd|1080p|720p)\\b.*", " ");
        s = s.replaceAll("[\\[\\]()【】|_-]+", " ").replaceAll("\\s+", " ").trim();
        return s.length() > 45 ? s.substring(0, 45).trim() : s;
    }

    public static int extractPartNumber(String title) {
        if (title == null) return -1;
        Matcher m = Pattern.compile("(?i)\\b(?:" + PART_WORDS + ")\\s*(\\d+)").matcher(title);
        if (m.find()) {
            try {
                return Integer.parseInt(m.group(1));
            } catch (Exception ignored) {
            }
        }
        return -1;
    }

    /** Cùng series với tiêu đề gốc baseTitle (tiêu đề ứng viên có chứa phần tên gốc). */
    public static boolean isSameSeries(String baseTitle, String candidateTitle) {
        if (baseTitle == null || candidateTitle == null) return false;
        // So sánh sau khi bỏ dấu, ký tự lạ và biểu tượng cảm xúc, để "-", "|", emoji hay dấu cách thừa không làm lệch
        String base = MediaKind.flat(baseTitle).trim();
        return base.length() >= 4 && MediaKind.flat(candidateTitle).contains(base);
    }

    /**
     * Ứng viên có phải phần TIẾP THEO của tập đang xem không. Chỉ tập có số lớn hơn mới tính;
     * tập có số nhỏ hơn hoặc bằng là tập trước/cùng tập nên không được coi là phần tiếp.
     */
    public static boolean isLikelyNextPart(String baseTitle, int currentPart, String candidateTitle) {
        if (candidateTitle == null || !isSameSeries(baseTitle, candidateTitle)) return false;
        int candPart = extractPartNumber(candidateTitle);
        if (candPart > 0) return currentPart <= 0 || candPart > currentPart;
        String candLower = candidateTitle.toLowerCase(Locale.ROOT);
        boolean hasPartKeyword = candLower.contains("tập ") || candLower.contains("phần ")
                || candLower.contains("full") || candLower.contains("cuối");
        // Không có số tập: chỉ coi là phần tiếp khi có từ khóa (full, cuối...) hoặc tập đang xem cũng không có số
        return hasPartKeyword || currentPart <= 0;
    }

    private static String unescapeJson(String s) {
        try {
            return new JSONTokener("\"" + s + "\"").nextValue().toString();
        } catch (Exception e) {
            return s.replace("\\n", " ").replace("\\\"", "\"").replace("\\/", "/");
        }
    }

    // ==================== WALK & PARSE MEDIA ====================

    private static void walk(Object node, String videoId, Map<String, Video> found, int depth) {
        if (depth > 80) return;
        if (node instanceof JSONArray) {
            JSONArray array = (JSONArray) node;
            for (int i = 0; i < array.length(); i++) walk(array.opt(i), videoId, found, depth + 1);
            return;
        }
        if (!(node instanceof JSONObject)) return;
        JSONObject o = (JSONObject) node;

        if ("Video".equals(o.optString("__typename")) && digits(o, "id") != null) videoId = digits(o, "id");
        else if (digits(o, "videoId") != null) videoId = digits(o, "videoId");
        else if (digits(o, "video_id") != null) videoId = digits(o, "video_id");
        else if (digits(o, "id") != null && (videoId == null || o.has("videoDeliveryLegacyFields")
                || o.has("videoDeliveryResponseFragment") || o.has("playable_duration_in_ms"))) {
            videoId = digits(o, "id");
        }

        String key = videoId == null ? "" : videoId;
        Video v = found.get(key);
        if (v == null) {
            v = new Video();
            v.id = videoId;
        }

        String hd = firstUrl(o, "browser_native_hd_url", "playable_url_quality_hd", "hd_src_no_ratelimit", "hd_src");
        String sd = firstUrl(o, "browser_native_sd_url", "playable_url", "sd_src_no_ratelimit", "sd_src");
        String progressive = firstUrl(o, "progressive_url");
        if (progressive != null) {
            JSONObject meta = o.optJSONObject("metadata");
            if (meta != null && "HD".equalsIgnoreCase(meta.optString("quality"))) hd = progressive;
            else sd = progressive;
        }
        if (hd != null && v.hdUrl == null) v.hdUrl = hd;
        if (sd != null && v.sdUrl == null) v.sdUrl = sd;

        for (String name : new String[]{"dash_manifest", "dash_manifest_xml_string", "manifest_xml", "playlist"}) {
            Object value = o.opt(name);
            if (value instanceof String) parseMpd((String) value, v);
        }
        JSONArray reps = o.optJSONArray("representations");
        if (reps != null) {
            for (int i = 0; i < reps.length(); i++) {
                JSONObject r = reps.optJSONObject(i);
                if (r == null) continue;
                addStream(v, r.optString("mime_type"), r.optString("base_url"), r.optString("codecs"),
                        r.optInt("width"), r.optInt("height"), r.optInt("bandwidth"));
            }
        }

        if (v.thumbnail == null) {
            JSONObject preferred = o.optJSONObject("preferred_thumbnail");
            JSONObject image = preferred != null ? preferred.optJSONObject("image") : o.optJSONObject("thumbnailImage");
            if (image != null && image.optString("uri").startsWith("https://")) v.thumbnail = image.optString("uri");
        }

        if (v.durationMs == 0) {
            long ms = o.optLong("playable_duration_in_ms");
            if (ms == 0) ms = (long) (o.optDouble("length_in_second", 0) * 1000);
            v.durationMs = ms;
        }
        if (v.title == null && "Video".equals(o.optString("__typename"))) {
            Object name = o.opt("name");
            JSONObject desc = o.optJSONObject("savable_description");
            if (name instanceof String && ((String) name).length() > 0) v.title = (String) name;
            else if (desc != null && desc.optString("text").length() > 0) v.title = desc.optString("text");
        }
        if (v.hasMedia() || v.title != null || v.thumbnail != null || v.durationMs > 0 || !v.audioStreams.isEmpty()) {
            found.put(key, v);
        }

        Iterator<?> keys = o.keys();
        while (keys.hasNext()) {
            Object child = o.opt((String) keys.next());
            if (child instanceof JSONObject || child instanceof JSONArray) {
                walk(child, videoId, found, depth + 1);
            }
        }
    }

    private static String digits(JSONObject o, String key) {
        Object value = o.opt(key);
        if (value == null) return null;
        String s = String.valueOf(value);
        return s.matches("\\d{5,}") ? s : null;
    }

    private static String firstUrl(JSONObject o, String... keys) {
        for (String key : keys) {
            Object value = o.opt(key);
            if (value instanceof String && ((String) value).startsWith("https://")
                    && !((String) value).split("\\?", 2)[0].endsWith(".mpd")) {
                return (String) value;
            }
        }
        return null;
    }

    private static void parseMpd(String xml, Video v) {
        try {
            if (xml.startsWith("%3C")) xml = URLDecoder.decode(xml, "UTF-8");
            if (!xml.contains("<MPD") || xml.contains("<!DOCTYPE")) return;
            Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                    .parse(new ByteArrayInputStream(xml.trim().getBytes("UTF-8")));
            NodeList reps = doc.getElementsByTagName("Representation");
            for (int i = 0; i < reps.getLength(); i++) {
                Element r = (Element) reps.item(i);
                Element set = (Element) r.getParentNode();
                NodeList base = r.getElementsByTagName("BaseURL");
                if (base.getLength() == 0) continue;
                String mime = attr(r, set, "mimeType");
                if (mime.length() == 0) mime = set.getAttribute("contentType");
                addStream(v, mime, base.item(0).getTextContent().trim(), attr(r, set, "codecs"),
                        number(attr(r, set, "width")), number(attr(r, set, "height")),
                        number(r.getAttribute("bandwidth")));
            }
        } catch (Exception ignored) {
        }
    }

    private static String attr(Element rep, Element set, String name) {
        return rep.hasAttribute(name) ? rep.getAttribute(name) : set.getAttribute(name);
    }

    private static int number(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static void addStream(Video v, String mime, String url, String codecs, int w, int h, int bandwidth) {
        if (!url.startsWith("https://")) return;
        List<Stream> list;
        if (mime.startsWith("audio")) list = v.audioStreams;
        else if (mime.startsWith("video")) list = v.videoStreams;
        else return;
        for (Stream s : list) {
            if (s.url.equals(url)) return;
        }
        Stream s = new Stream();
        s.url = url;
        s.codecs = codecs;
        s.width = w;
        s.height = h;
        s.bandwidth = bandwidth;
        list.add(s);
    }

    private static String metaContent(String html, String property) {
        Matcher m = Pattern.compile("<meta[^>]+property=\"" + property + "\"[^>]+content=\"([^\"]*)\"").matcher(html);
        if (m.find()) return unescape(m.group(1));
        m = Pattern.compile("<meta[^>]+content=\"([^\"]*)\"[^>]+property=\"" + property + "\"").matcher(html);
        return m.find() ? unescape(m.group(1)) : null;
    }

    /**
     * Địa chỉ ảnh bìa trong thẻ og:image của trang, hoặc null nếu không có, không phải ảnh https, hoặc là ảnh chung
     * của Facebook (logo, trang đăng nhập) chứ không phải ảnh của video.
     */
    static String ogImage(String html) {
        if (html == null) return null;
        String image = metaContent(html, "og:image");
        if (image == null || !image.startsWith("https://")) return null;
        if (!image.matches("(?i).*\\.(jpg|jpeg|png|webp).*")) return null;
        if (image.contains("rsrc.php") || image.matches("(?i)https://static\\.[^/]*/.*")) return null;
        return image;
    }

    public static String cleanTitle(String title) {
        if (title == null) return "";
        String rest = title.replaceFirst("(?i)^[\\s\u00a0]*(?:[\\d.,]+[KMB]?[\\s\u00a0]+(?:views?|reactions?|comments?|shares?|plays?)"
                + "[\\s\u00a0]*(?:·[\\s\u00a0]*)?)+\\|\\s*", "").trim();
        return rest.length() > 0 ? rest : title;
    }

    private static String pageTitle(String html) {
        for (String regex : new String[]{
                "<meta[^>]+property=\"og:title\"[^>]+content=\"([^\"]*)\"", "<title[^>]*>([^<]*)</title>"}) {
            Matcher m = Pattern.compile(regex).matcher(html);
            if (m.find()) {
                String t = unescape(m.group(1)).replaceAll("\\s*\\|\\s*Facebook$", "").trim();
                if (t.length() > 0 && !t.equals("Facebook") && !t.equals("Watch")) return t;
            }
        }
        return null;
    }

    static String unescape(String s) {
        Matcher m = Pattern.compile("&(#x[0-9a-fA-F]+|#\\d+|amp|lt|gt|quot|apos);").matcher(s);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            String e = m.group(1);
            String r;
            try {
                if (e.startsWith("#x")) r = new String(Character.toChars(Integer.parseInt(e.substring(2), 16)));
                else if (e.startsWith("#")) r = new String(Character.toChars(Integer.parseInt(e.substring(1))));
                else if (e.equals("amp")) r = "&";
                else if (e.equals("lt")) r = "<";
                else if (e.equals("gt")) r = ">";
                else if (e.equals("quot")) r = "\"";
                else r = "'";
            } catch (IllegalArgumentException bad) {
                r = m.group();
            }
            m.appendReplacement(out, Matcher.quoteReplacement(r));
        }
        m.appendTail(out);
        return out.toString();
    }
}