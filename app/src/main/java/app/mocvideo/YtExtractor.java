package app.mocvideo;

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

import org.json.JSONArray;
import org.json.JSONObject;

/** Đọc link video và tìm các phần tiếp theo từ YouTube công khai (vượt chặn bot bằng visitorData). */
public final class YtExtractor {

    private static final String WEB_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
    private static final String TV_UA = "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version";
    private static final String VR_UA = "com.google.android.apps.youtube.vr.oculus/1.56.21 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip";
    private static final String IOS_UA = "com.google.ios.youtube/19.29.1 (iPhone16,2; U; CPU iOS 17_5_1 like Mac OS X;)";

    private static final Pattern LINK = Pattern.compile(
            "(?:https?://)?(?:[\\w-]+\\.)*(?:youtube\\.com|youtu\\.be)/[^\\s\"'<>]*",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern VIDEO_ID = Pattern.compile(
            "(?:v=|/shorts/|/embed/|/live/|youtu\\.be/)([a-zA-Z0-9_-]{11})");
    private static final Pattern VISITOR_PATTERN = Pattern.compile(
            "\"VISITOR_DATA\"\\s*:\\s*\"([^\"]+)\"|\"visitorData\"\\s*:\\s*\"([^\"]+)\"");

    private static volatile String cachedVisitorData = null;
    private static volatile long cachedVisitorTime = 0;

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

    /** Lấy mã VISITOR_DATA thật từ trang embed của YouTube để xác thực phiên không phải robot. */
    private static String fetchVisitorData(String videoId) {
        if (cachedVisitorData != null && System.currentTimeMillis() - cachedVisitorTime < 15 * 60 * 1000L) {
            return cachedVisitorData;
        }
        String[] probeUrls = new String[]{
                "https://www.youtube.com/embed/" + videoId + "?hl=vi",
                "https://www.youtube.com/watch?v=" + videoId + "&hl=vi"
        };
        for (String probe : probeUrls) {
            try {
                HttpURLConnection conn = (HttpURLConnection) new URL(probe).openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(12000);
                conn.setRequestProperty("User-Agent", WEB_UA);
                conn.setRequestProperty("Accept-Language", "vi-VN,vi;q=0.9,en;q=0.8");
                if (conn.getResponseCode() == 200) {
                    String html = readStream(conn.getInputStream());
                    Matcher m = VISITOR_PATTERN.matcher(html);
                    if (m.find()) {
                        String vd = m.group(1) != null ? m.group(1) : m.group(2);
                        if (vd != null && vd.length() > 10) {
                            cachedVisitorData = vd;
                            cachedVisitorTime = System.currentTimeMillis();
                            return vd;
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return "";
    }

    public static FbExtractor.Video extract(String link) throws IOException {
        String videoId = videoIdFromUrl(link);
        if (videoId == null) {
            throw new FbExtractor.ExtractException("Link YouTube không hợp lệ hoặc thiếu mã video.");
        }

        String visitorData = fetchVisitorData(videoId);

        // Thử lần lượt các client có tỷ lệ vượt chặn bot cao nhất khi đi kèm visitorData
        String[][] clients = new String[][]{
                {
                        "TVHTML5_SIMPLY_EMBEDDED_PLAYER", "2.0", "85", TV_UA,
                        "\"clientScreen\":\"EMBED\",",
                        "\"thirdParty\":{\"embedUrl\":\"https://www.youtube.com/\"},"
                },
                {
                        "ANDROID_VR", "1.56.21", "28", VR_UA,
                        "\"deviceMake\":\"Oculus\",\"deviceModel\":\"Quest 3\",\"androidSdkVersion\":32,",
                        ""
                },
                {
                        "IOS", "19.29.1", "5", IOS_UA,
                        "\"deviceMake\":\"Apple\",\"deviceModel\":\"iPhone16,2\",\"osName\":\"iPhone\",\"osVersion\":\"17.5.1.21F90\",",
                        ""
                }
        };

        String lastError = "Không tìm thấy luồng phát trực tiếp cho video YouTube này.";
        for (String[] c : clients) {
            try {
                FbExtractor.Video v = tryExtractWithClient(
                        videoId, visitorData, c[0], c[1], c[2], c[3], c[4], c[5]);
                if (v != null && v.hasMedia()) {
                    return v;
                }
            } catch (FbExtractor.ExtractException e) {
                lastError = e.getMessage();
            } catch (Exception ignored) {
            }
        }
        // Xóa cache visitorData nếu tất cả đều thất bại để lần sau lấy mã mới
        cachedVisitorData = null;
        throw new FbExtractor.ExtractException(lastError);
    }

    private static FbExtractor.Video tryExtractWithClient(
            String videoId, String visitorData, String clientName, String clientVersion,
            String clientHeaderId, String userAgent, String extraClientFields, String extraContextFields) throws IOException {

        String vdField = (visitorData != null && !visitorData.isEmpty())
                ? "\"visitorData\":\"" + visitorData + "\","
                : "";

        String payload = "{"
                + "\"videoId\":\"" + videoId + "\","
                + "\"contentCheckOk\":true,"
                + "\"racyCheckOk\":true,"
                + "\"context\":{"
                + extraContextFields
                + "\"client\":{"
                + "\"clientName\":\"" + clientName + "\","
                + "\"clientVersion\":\"" + clientVersion + "\","
                + vdField
                + extraClientFields
                + "\"hl\":\"vi\",\"gl\":\"VN\""
                + "}}}";

        String jsonRaw = postJson(
                "https://www.youtube.com/youtubei/v1/player?prettyPrint=false",
                payload, userAgent, clientHeaderId, clientVersion, visitorData);

        JSONObject root;
        try {
            root = new JSONObject(jsonRaw);
        } catch (Exception e) {
            return null;
        }

        JSONObject playability = root.optJSONObject("playabilityStatus");
        if (playability != null) {
            String status = playability.optString("status");
            if (!"OK".equalsIgnoreCase(status)) {
                String reason = playability.optString("reason", "");
                if (!reason.isEmpty()) {
                    throw new FbExtractor.ExtractException("YouTube: " + reason);
                }
                return null;
            }
        }

        FbExtractor.Video video = new FbExtractor.Video();
        video.platform = "yt";
        video.id = videoId;
        video.sourceUrl = "https://www.youtube.com/watch?v=" + videoId;

        JSONObject details = root.optJSONObject("videoDetails");
        if (details != null) {
            video.title = details.optString("title", "YouTube " + videoId);
            long sec = details.optLong("lengthSeconds", 0);
            video.durationMs = sec * 1000L;
            JSONObject thumbObj = details.optJSONObject("thumbnail");
            JSONArray thumbs = thumbObj != null ? thumbObj.optJSONArray("thumbnails") : null;
            if (thumbs != null && thumbs.length() > 0) {
                JSONObject lastThumb = thumbs.optJSONObject(thumbs.length() - 1);
                if (lastThumb != null) {
                    video.thumbnail = lastThumb.optString("url", null);
                }
            }
        }
        if (video.title == null || video.title.isEmpty()) video.title = "YouTube " + videoId;

        JSONObject streaming = root.optJSONObject("streamingData");
        if (streaming != null) {
            JSONArray formats = streaming.optJSONArray("formats");
            if (formats != null) {
                for (int i = 0; i < formats.length(); i++) {
                    JSONObject f = formats.optJSONObject(i);
                    if (f == null) continue;
                    String url = f.optString("url", null);
                    if (url == null || !url.startsWith("https://")) continue;
                    int h = f.optInt("height", 0);
                    if (h >= 720 && video.hdUrl == null) video.hdUrl = url;
                    else if (video.sdUrl == null) video.sdUrl = url;
                }
            }

            JSONArray adaptive = streaming.optJSONArray("adaptiveFormats");
            if (adaptive != null) {
                for (int i = 0; i < adaptive.length(); i++) {
                    JSONObject f = adaptive.optJSONObject(i);
                    if (f == null) continue;
                    String url = f.optString("url", null);
                    String mime = f.optString("mimeType", "");
                    if (url == null || !url.startsWith("https://")) continue;

                    FbExtractor.Stream s = new FbExtractor.Stream();
                    s.url = url;
                    s.width = f.optInt("width", 0);
                    s.height = f.optInt("height", 0);
                    s.bandwidth = f.optInt("bitrate", 0);
                    s.codecs = mime;

                    if (mime.startsWith("video/mp4")) {
                        video.videoStreams.add(s);
                    } else if (mime.startsWith("audio/mp4")) {
                        video.audioStreams.add(s);
                    }
                }
            }

            String hlsUrl = streaming.optString("hlsManifestUrl", null);
            if (hlsUrl != null && hlsUrl.startsWith("https://") && video.hdUrl == null) {
                video.hdUrl = hlsUrl;
            }
        }

        return video.hasMedia() ? video : null;
    }

    /** Tìm danh sách video tiếp theo và video liên quan trên YouTube. */
    public static List<FbExtractor.RelatedItem> findRelatedVideos(FbExtractor.Video current) {
        List<FbExtractor.RelatedItem> results = new ArrayList<FbExtractor.RelatedItem>();
        if (current == null || current.id == null) return results;

        String visitorData = fetchVisitorData(current.id);
        String vdField = (visitorData != null && !visitorData.isEmpty())
                ? "\"visitorData\":\"" + visitorData + "\","
                : "";

        String payload = "{"
                + "\"videoId\":\"" + current.id + "\","
                + "\"context\":{\"client\":{"
                + "\"clientName\":\"WEB\","
                + "\"clientVersion\":\"2.20261201.00.00\","
                + vdField
                + "\"hl\":\"vi\",\"gl\":\"VN\""
                + "}}}";

        try {
            String raw = postJson(
                    "https://www.youtube.com/youtubei/v1/next?prettyPrint=false",
                    payload, WEB_UA, "1", "2.20261201.00.00", visitorData);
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

    private static String postJson(String targetUrl, String jsonBody,
                                   String userAgent, String clientId, String clientVersion,
                                   String visitorData) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(targetUrl).openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(20000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        conn.setRequestProperty("User-Agent", userAgent);
        conn.setRequestProperty("Origin", "https://www.youtube.com");
        conn.setRequestProperty("Referer", "https://www.youtube.com/");
        conn.setRequestProperty("X-YouTube-Client-Name", clientId);
        conn.setRequestProperty("X-YouTube-Client-Version", clientVersion);
        if (visitorData != null && !visitorData.isEmpty()) {
            conn.setRequestProperty("X-Goog-Visitor-Id", visitorData);
        }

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