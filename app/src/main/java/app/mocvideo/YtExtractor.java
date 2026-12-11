package app.mocvideo;

import android.webkit.CookieManager;

import org.json.JSONArray;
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
                }
            }
        } catch (Exception ignored) {
        }

        return video;
    }

    /** Tìm danh sách video tiếp theo và video liên quan trên YouTube. */
    public static List<FbExtractor.RelatedItem> findRelatedVideos(FbExtractor.Video current) {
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
            String baseTitle = FbExtractor.extractBaseSeriesTitle(current.title);
            int currentPart = FbExtractor.extractPartNumber(current.title);

            walkRelated(root, baseTitle, currentPart, seenIds, results, 0);

            List<FbExtractor.RelatedItem> nextParts = new ArrayList<FbExtractor.RelatedItem>();
            List<FbExtractor.RelatedItem> others = new ArrayList<FbExtractor.RelatedItem>();
            for (FbExtractor.RelatedItem item : results) {
                if (item.isNextPart) nextParts.add(item);
                else others.add(item);
            }
            Collections.sort(nextParts, new Comparator<FbExtractor.RelatedItem>() {
                @Override
                public int compare(FbExtractor.RelatedItem a, FbExtractor.RelatedItem b) {
                    int pa = FbExtractor.extractPartNumber(a.title);
                    int pb = FbExtractor.extractPartNumber(b.title);
                    if (pa > 0 && pb > 0 && pa != pb) return Integer.compare(pa, pb);
                    return 0;
                }
            });

            List<FbExtractor.RelatedItem> finalList = new ArrayList<FbExtractor.RelatedItem>(nextParts);
            finalList.addAll(others);
            return finalList.size() > 15 ? finalList.subList(0, 15) : finalList;
        } catch (Exception ignored) {
            return results;
        }
    }

    private static void walkRelated(Object node, String baseTitle, int currentPart,
                                    Set<String> seenIds, List<FbExtractor.RelatedItem> out, int depth) {
        if (depth > 40 || out.size() >= 30) return;
        if (node instanceof JSONArray) {
            JSONArray arr = (JSONArray) node;
            for (int i = 0; i < arr.length(); i++) {
                walkRelated(arr.opt(i), baseTitle, currentPart, seenIds, out, depth + 1);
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
                    boolean isNext = FbExtractor.isLikelyNextPart(baseTitle, currentPart, title);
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
                    boolean isNext = FbExtractor.isLikelyNextPart(baseTitle, currentPart, title);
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
                walkRelated(child, baseTitle, currentPart, seenIds, out, depth + 1);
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