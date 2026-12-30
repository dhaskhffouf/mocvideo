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
        /** Tên kênh đăng video khi biết (YouTube); rỗng là không biết. Gán sau khi tạo, dùng để ưu tiên/lọc cùng kênh. */
        public String channel = "";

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
        /** Tên kênh (YouTube) khi biết; null nếu không. */
        public String channel;
        /** Mã danh sách phát (YouTube) nếu link mở video có kèm {@code list=}; null nếu không. */
        public String playlistId;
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

    /** Quét thường (tối đa {@link SeriesQueries#NORMAL_CALLS} lần gọi mạng). */
    public static List<RelatedItem> findRelatedVideos(Video current) {
        return findRelatedVideos(current, false);
    }

    /**
     * Tìm các phần tiếp theo và video liên quan. {@code deep} = quét sâu (nút "Quét lại"): thêm nhiều câu tìm hơn,
     * tối đa {@link SeriesQueries#DEEP_CALLS} lần gọi mạng. Tiêu đề báo đây đã là tập cuối thì không gọi mạng thêm.
     */
    public static List<RelatedItem> findRelatedVideos(Video current, boolean deep) {
        List<RelatedItem> results = new ArrayList<RelatedItem>();
        if (current == null) return results;

        Set<String> seenIds = new HashSet<String>();
        if (current.id != null) seenIds.add(current.id);

        String title = current.title;
        EpisodeTitle cur = EpisodeTitle.parse(title);

        for (RelatedItem cand : current.initialCandidates) {
            if (cand.id == null || seenIds.contains(cand.id)) continue;
            seenIds.add(cand.id);
            boolean isNext = isNextOf(title, cand.title);
            results.add(new RelatedItem(cand.id, cand.url, cand.title, cand.thumbnail, cand.durationMs, isNext));
        }

        int budget = deep ? SeriesQueries.DEEP_CALLS : SeriesQueries.NORMAL_CALLS;
        String html = current.rawHtml;
        if ((html == null || html.isEmpty()) && current.sourceUrl != null && budget > 0) {
            budget--;
            try {
                html = Http.getPage(pageUrlFor(current.sourceUrl)).body;
            } catch (Exception ignored) {
            }
        }
        if (html != null) {
            parseCandidatesFromHtml(html, title, seenIds, results);
        }

        if (!cur.finalEp) {
            if (budget > 0 && html != null && needMore(results, cur, 4)) {
                String channelVideosUrl = extractChannelVideosUrl(html, current.sourceUrl);
                if (channelVideosUrl != null) {
                    budget--;
                    try {
                        Http.Page channelPage = Http.getPage(channelVideosUrl);
                        parseCandidatesFromHtml(channelPage.body, title, seenIds, results);
                    } catch (Exception ignored) {
                    }
                }
            }

            // Tìm theo tên phim lần lượt: tên đầy đủ, vài từ khóa chính, "tên + tập kế tiếp", tên không dấu...
            // Dừng khi đã thấy tập kế tiếp và đủ phần tiếp, hoặc hết lượt gọi mạng
            int enough = deep ? 6 : 3;
            for (String query : SeriesScanPlan.scanQueries(title, "", deep)) {
                if (budget <= 0 || !SeriesScanPlan.needMoreWide(results, cur, title, enough, deep)) break;
                budget--;
                try {
                    String searchUrl = "https://www.facebook.com/watch/search/?q=" + URLEncoder.encode(query, "UTF-8");
                    Http.Page searchPage = Http.getPage(searchUrl);
                    parseCandidatesFromHtml(searchPage.body, title, seenIds, results);
                } catch (Exception ignored) {
                }
            }
        }

        return sortScanResults(results, cur, 40);
    }

    /**
     * Tìm đúng tập {@code episode} của phim đang xem (nút "Tìm tập N"): thử vài câu tìm trên Facebook, dừng khi thấy.
     * Facebook không cho đọc trang kế tiếp nên mỗi câu chỉ đọc kết quả đầu.
     */
    public static List<RelatedItem> findEpisode(Video current, int episode) {
        List<RelatedItem> found = new ArrayList<RelatedItem>();
        if (current == null || current.title == null || episode <= 0) return found;
        String title = current.title;
        Set<String> seen = new HashSet<String>();
        if (current.id != null) seen.add(current.id);
        int budget = 4;
        for (String query : SeriesScanPlan.episodeQueries(title, "", episode)) {
            if (budget <= 0) break;
            budget--;
            try {
                List<RelatedItem> batch = new ArrayList<RelatedItem>();
                Http.Page page = Http.getPage("https://www.facebook.com/watch/search/?q=" + URLEncoder.encode(query, "UTF-8"));
                parseCandidatesFromHtml(page.body, title, seen, batch);
                for (RelatedItem it : batch) {
                    if (SeriesScanPlan.coversEpisode(title, it.title, episode)) found.add(it);
                }
            } catch (Exception ignored) {
            }
            if (!found.isEmpty()) break;
        }
        return found;
    }

    /**
     * Báo tập mới: tìm trên Facebook "tên phim + tập kế tiếp" của tiêu đề đã xem. Trả null khi lỗi mạng (để không nhầm
     * là không có tập mới), danh sách rỗng khi tìm được mà không có gì.
     */
    public static List<RelatedItem> findNewer(String watchedTitle) {
        String query = SeriesQueries.nextEpisodeQuery(watchedTitle);
        if (query == null) return new ArrayList<RelatedItem>();
        try {
            List<RelatedItem> batch = new ArrayList<RelatedItem>();
            Http.Page page = Http.getPage("https://www.facebook.com/watch/search/?q=" + URLEncoder.encode(query, "UTF-8"));
            parseCandidatesFromHtml(page.body, watchedTitle, new HashSet<String>(), batch);
            return batch;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Xếp kết quả quét: các phần tiếp theo (theo mùa rồi số tập tăng dần) lên đầu, rồi các video liên quan khác.
     * Cắt còn {@code cap} mục.
     */
    static List<RelatedItem> sortScanResults(List<RelatedItem> results, EpisodeTitle cur, int cap) {
        List<RelatedItem> nextParts = new ArrayList<RelatedItem>();
        List<RelatedItem> others = new ArrayList<RelatedItem>();
        for (RelatedItem item : results) {
            if (item.isNextPart) nextParts.add(item);
            else others.add(item);
        }
        final int defaultSeason = cur == null ? 0 : cur.season;
        Collections.sort(nextParts, new Comparator<RelatedItem>() {
            @Override
            public int compare(RelatedItem a, RelatedItem b) {
                long ka = EpisodeTitle.parse(a.title).orderKey(defaultSeason);
                long kb = EpisodeTitle.parse(b.title).orderKey(defaultSeason);
                // mục không có số tập (Long.MAX_VALUE) đứng sau; hai mục cùng khóa giữ thứ tự cũ
                return ka == kb ? 0 : (ka < kb ? -1 : 1);
            }
        });

        List<RelatedItem> finalList = new ArrayList<RelatedItem>(nextParts);
        finalList.addAll(others);
        return finalList.size() > cap ? new ArrayList<RelatedItem>(finalList.subList(0, cap)) : finalList;
    }

    /**
     * Còn cần tìm thêm không: chưa thấy tập kế tiếp ngay sau tập đang xem (khi tiêu đề có số tập),
     * hoặc số phần tiếp theo chưa tới {@code enough}.
     */
    static boolean needMore(List<RelatedItem> results, EpisodeTitle cur, int enough) {
        if (countNextParts(results) < enough) return true;
        return cur != null && cur.episode > 0 && !hasExactNext(results, cur);
    }

    /** Trong danh sách có tập đúng kế tiếp (số tập = tập cuối của tập đang xem + 1) không. */
    static boolean hasExactNext(List<RelatedItem> results, EpisodeTitle cur) {
        if (results == null || cur == null || cur.episode <= 0) return false;
        for (RelatedItem item : results) {
            if (item.isNextPart && EpisodeTitle.parse(item.title).isExactNextOf(cur)) return true;
        }
        return false;
    }

    static int countNextParts(List<RelatedItem> list) {
        int c = 0;
        for (RelatedItem item : list) {
            if (item.isNextPart) c++;
        }
        return c;
    }

    static void parseCandidatesFromHtml(String html, String currentTitle,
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
            boolean isNext = isNextOf(currentTitle, title);
            out.add(new RelatedItem(
                    v.id,
                    "https://www.facebook.com/watch/?v=" + v.id,
                    title,
                    v.thumbnail,
                    v.durationMs,
                    isNext
            ));
        }

        Matcher m = FALLBACK_CANDIDATE.matcher(html);
        while (m.find()) {
            String vid = m.group(2);
            if (seenIds.contains(vid)) continue;
            // Mã dài kèm một cái tên cũng là dạng của trang, người đăng hay người bình luận (đường dẫn video của họ
            // không phát được), nên chỉ nhận khi có khoá video_id hoặc khối dữ liệu ghi rõ là Video
            if (!"video_id".equals(m.group(1)) && !insideVideoObject(html, m.start(), m.end())) continue;
            String rawTitle = unescapeJson(m.group(3));
            String title = cleanTitle(rawTitle.replaceAll("\\s+", " ").trim());
            if (title.length() < 4 || title.startsWith("http") || title.equals("Facebook") || title.equals("Watch")) {
                continue;
            }
            seenIds.add(vid);
            boolean isNext = isNextOf(currentTitle, title);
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

    private static final Pattern FALLBACK_CANDIDATE = Pattern.compile(
            "\"(video_id|id)\"\\s*:\\s*\"(\\d{10,20})\"[^{}]{0,600}?\"(?:name|title|text)\"\\s*:\\s*\"([^\"]{4,200})\"");
    private static final Pattern TYPENAME_VIDEO = Pattern.compile("\"__typename\"\\s*:\\s*\"Video\"");

    /**
     * Đoạn [start, end) nằm trong một khối JSON có "__typename":"Video" (cả khối, từ dấu { mở gần nhất tới dấu }
     * đóng đầu tiên). Khối User, Page, Group... không tính.
     */
    static boolean insideVideoObject(String html, int start, int end) {
        int open = html.lastIndexOf('{', start);
        if (open < 0) return false;
        int close = html.indexOf('}', end);
        if (close < 0) close = Math.min(html.length(), end + 400);
        return TYPENAME_VIDEO.matcher(html.substring(open, Math.min(close, open + 2000))).find();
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
     * số tập đứng đầu tiêu đề ("P3 Phim X ...") thì lấy phần sau số tập. Nhận nhiều kiểu ghi số tập, khoảng tập và
     * mùa, xem {@link EpisodeTitle}.
     */
    public static String extractBaseSeriesTitle(String title) {
        return EpisodeTitle.baseOf(title);
    }

    /** Số tập của tiêu đề (đầu khoảng tập "Tập 1 - 30" là 1), -1 nếu không có. */
    public static int extractPartNumber(String title) {
        return EpisodeTitle.partOf(title);
    }

    /**
     * Cùng series với tiêu đề gốc baseTitle: tiêu đề ứng viên có chứa phần tên gốc, hoặc (khi ứng viên bị cắt "…" nên
     * ngắn hơn) tên gốc của ứng viên là phần đầu của tên gốc này.
     */
    public static boolean isSameSeries(String baseTitle, String candidateTitle) {
        if (baseTitle == null || candidateTitle == null) return false;
        // So sánh sau khi bỏ dấu, ký tự lạ và biểu tượng cảm xúc, để "-", "|", emoji hay dấu cách thừa không làm lệch
        String base = MediaKind.flat(baseTitle).trim();
        if (base.length() < 4) return false;
        if (MediaKind.flat(candidateTitle).contains(base)) return true;
        String t = candidateTitle.trim();
        if (t.endsWith("…") || t.endsWith("...")) {
            String candBase = MediaKind.flat(EpisodeTitle.baseOf(candidateTitle)).trim();
            return candBase.length() >= 16 && base.startsWith(candBase);
        }
        return false;
    }

    /**
     * Ứng viên có phải phần TIẾP THEO của tập đang xem không. Chỉ tập có số lớn hơn mới tính;
     * tập có số nhỏ hơn hoặc bằng là tập trước/cùng tập nên không được coi là phần tiếp.
     */
    public static boolean isLikelyNextPart(String baseTitle, int currentPart, String candidateTitle) {
        if (candidateTitle == null || !isSameSeries(baseTitle, candidateTitle)) return false;
        int candPart = extractPartNumber(candidateTitle);
        if (candPart > 0) return currentPart <= 0 || candPart > currentPart;
        return noNumberLooksLikeNext(candidateTitle, currentPart <= 0);
    }

    /**
     * Như {@link #isLikelyNextPart(String, int, String)} nhưng so cả mùa và khoảng tập, và nhận ứng viên cùng phim
     * theo hai lớp: chứa tên gốc, hoặc khớp chắc theo từ khóa tên phim ({@link SeriesMatch#STRONG}).
     */
    public static boolean isNextOf(String currentTitle, String candidateTitle) {
        if (candidateTitle == null) return false;
        EpisodeTitle cur = EpisodeTitle.parse(currentTitle);
        boolean same = isSameSeries(cur.base, candidateTitle)
                || SeriesMatch.level(currentTitle, candidateTitle) == SeriesMatch.STRONG;
        if (!same) return false;
        EpisodeTitle cand = EpisodeTitle.parse(candidateTitle);
        if (cand.episode > 0) return cand.isLaterThan(cur);
        return cand.finalEp || noNumberLooksLikeNext(candidateTitle, cur.episode <= 0);
    }

    private static boolean noNumberLooksLikeNext(String candidateTitle, boolean currentHasNoNumber) {
        String candLower = candidateTitle.toLowerCase(Locale.ROOT);
        boolean hasPartKeyword = candLower.contains("tập ") || candLower.contains("phần ")
                || candLower.contains("full") || candLower.contains("cuối");
        // Không có số tập: chỉ coi là phần tiếp khi có từ khóa (full, cuối...) hoặc tập đang xem cũng không có số
        return hasPartKeyword || currentHasNoNumber;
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