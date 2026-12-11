package app.mocvideo;

import android.os.Handler;
import android.os.Looper;
import android.webkit.ConsoleMessage;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.json.JSONArray;
import org.json.JSONObject;

/** Đọc link video YouTube bằng trình duyệt Chromium thật (WebView ẩn) để vượt qua kiểm tra robot & poToken. */
public final class YtExtractor {

    public static final String MOBILE_UA = "Mozilla/5.0 (Linux; Android 14; Pixel 8 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36";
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

    public static String getCookiesFor(String url) {
        try {
            String c = CookieManager.getInstance().getCookie(url);
            return c != null ? c : "";
        } catch (Exception e) {
            return "";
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

    public static FbExtractor.Video extract(String link) throws IOException {
        String videoId = videoIdFromUrl(link);
        if (videoId == null) {
            throw new FbExtractor.ExtractException("Link YouTube không hợp lệ hoặc thiếu mã video.");
        }

        // Cách 1: Dùng WebView Chromium thật trên máy để giải mã ytInitialPlayerResponse + bắt luồng phát thật
        FbExtractor.Video webViewVideo = extractViaHiddenWebView(videoId);
        if (webViewVideo != null && webViewVideo.hasMedia()) {
            return webViewVideo;
        }

        // Cách 2: Dự phòng qua Piped API công khai nếu WebView không bắt kịp luồng
        FbExtractor.Video pipedVideo = extractViaPipedFallback(videoId);
        if (pipedVideo != null && pipedVideo.hasMedia()) {
            return pipedVideo;
        }

        throw new FbExtractor.ExtractException("Không lấy được luồng phát video YouTube này (video có thể bị giới hạn độ tuổi hoặc riêng tư).");
    }

    private static String stripRangeParam(String url) {
        if (url == null) return null;
        return url.replaceAll("([?&])range=[^&]*&?", "$1")
                .replaceAll("[?&]$", "");
    }

    /** Nạp trang YouTube di động trong WebView ẩn để lấy dữ liệu đã giải mã chữ ký & poToken thật. */
    private static FbExtractor.Video extractViaHiddenWebView(final String videoId) {
        final android.app.Application app = getApplicationContext();
        if (app == null) return null;

        final CountDownLatch latch = new CountDownLatch(1);
        final AtomicReference<String> playerJsonRef = new AtomicReference<String>(null);
        final AtomicReference<String> directStreamUrlRef = new AtomicReference<String>(null);
        final AtomicReference<String> hlsUrlRef = new AtomicReference<String>(null);
        final AtomicReference<String> pageTitleRef = new AtomicReference<String>(null);

        final Handler mainHandler = new Handler(Looper.getMainLooper());
        final AtomicReference<WebView> webViewHolder = new AtomicReference<WebView>(null);

        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                try {
                    CookieManager.getInstance().setAcceptCookie(true);
                    final WebView wv = new WebView(app);
                    CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true);
                    webViewHolder.set(wv);
                    WebSettings ws = wv.getSettings();
                    ws.setJavaScriptEnabled(true);
                    ws.setDomStorageEnabled(true);
                    ws.setMediaPlaybackRequiresUserGesture(false);
                    ws.setUserAgentString(MOBILE_UA);
                    ws.setLoadsImagesAutomatically(false);
                    ws.setBlockNetworkImage(true);

                    final Runnable poller = new Runnable() {
                        int tries = 0;

                        @Override
                        public void run() {
                            if (latch.getCount() == 0 || tries++ > 25) return;
                            String js = "(function(){"
                                    + "try {"
                                    + "  var v = document.querySelector('video');"
                                    + "  var vSrc = (v && v.currentSrc && v.currentSrc.indexOf('http') === 0) ? v.currentSrc : '';"
                                    + "  var pr = window.ytInitialPlayerResponse || null;"
                                    + "  return JSON.stringify({title: document.title || '', vSrc: vSrc, player: pr});"
                                    + "} catch(e) { return ''; }"
                                    + "})();";
                            wv.evaluateJavascript(js, new android.webkit.ValueCallback<String>() {
                                @Override
                                public void onReceiveValue(String value) {
                                    if (value == null || value.equals("null") || value.length() < 10) return;
                                    try {
                                        String unescaped = new JSONArray("[" + value + "]").getString(0);
                                        if (unescaped.isEmpty()) return;
                                        JSONObject res = new JSONObject(unescaped);
                                        String t = res.optString("title", "");
                                        if (!t.isEmpty()) pageTitleRef.set(t.replace(" - YouTube", "").trim());

                                        String vSrc = res.optString("vSrc", "");
                                        if (vSrc.startsWith("https://") && vSrc.contains("googlevideo.com")) {
                                            directStreamUrlRef.set(stripRangeParam(vSrc));
                                        }

                                        JSONObject pr = res.optJSONObject("player");
                                        if (pr != null && pr.has("streamingData")) {
                                            playerJsonRef.set(pr.toString());
                                            latch.countDown();
                                            return;
                                        }
                                        if (directStreamUrlRef.get() != null || hlsUrlRef.get() != null) {
                                            latch.countDown();
                                        }
                                    } catch (Exception ignored) {
                                    }
                                }
                            });
                            if (latch.getCount() > 0) {
                                mainHandler.postDelayed(this, 450);
                            }
                        }
                    };

                    wv.setWebChromeClient(new WebChromeClient() {
                        @Override
                        public boolean onConsoleMessage(ConsoleMessage cm) {
                            return true;
                        }
                    });

                    wv.setWebViewClient(new WebViewClient() {
                        @Override
                        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                            try {
                                String u = request.getUrl().toString();
                                if (u.contains(".m3u8")) {
                                    hlsUrlRef.set(u);
                                    if (playerJsonRef.get() != null) latch.countDown();
                                } else if (u.contains("googlevideo.com/videoplayback")) {
                                    if (!u.contains("mime=audio") && !u.contains("mime%3Daudio")) {
                                        directStreamUrlRef.set(stripRangeParam(u));
                                    }
                                }
                            } catch (Exception ignored) {
                            }
                            return super.shouldInterceptRequest(view, request);
                        }

                        @Override
                        public void onPageFinished(WebView view, String url) {
                            mainHandler.post(poller);
                        }
                    });

                    wv.loadUrl("https://m.youtube.com/watch?v=" + videoId + "&hl=vi");
                } catch (Exception e) {
                    latch.countDown();
                }
            }
        });

        try {
            latch.await(12, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
        }

        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                try {
                    CookieManager.getInstance().flush();
                } catch (Exception ignored) {
                }
                WebView wv = webViewHolder.get();
                if (wv != null) {
                    try {
                        wv.stopLoading();
                        wv.loadUrl("about:blank");
                        wv.destroy();
                    } catch (Exception ignored) {
                    }
                }
            }
        });

        String pJson = playerJsonRef.get();
        if (pJson != null) {
            FbExtractor.Video parsed = parsePlayerJson(videoId, pJson);
            if (parsed != null && parsed.hasMedia()) {
                return parsed;
            }
        }

        String hls = hlsUrlRef.get();
        String direct = directStreamUrlRef.get();
        if (hls != null || direct != null) {
            FbExtractor.Video v = new FbExtractor.Video();
            v.platform = "yt";
            v.id = videoId;
            v.sourceUrl = "https://www.youtube.com/watch?v=" + videoId;
            v.title = pageTitleRef.get() != null && !pageTitleRef.get().isEmpty()
                    ? pageTitleRef.get() : "YouTube " + videoId;
            v.thumbnail = "https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg";
            v.hdUrl = hls != null ? hls : direct;
            v.sdUrl = direct != null ? direct : hls;
            return v;
        }

        return null;
    }

    private static FbExtractor.Video parsePlayerJson(String videoId, String jsonRaw) {
        try {
            JSONObject root = new JSONObject(jsonRaw);
            FbExtractor.Video video = new FbExtractor.Video();
            video.platform = "yt";
            video.id = videoId;
            video.sourceUrl = "https://www.youtube.com/watch?v=" + videoId;

            JSONObject details = root.optJSONObject("videoDetails");
            if (details != null) {
                video.title = details.optString("title", "YouTube " + videoId);
                video.durationMs = details.optLong("lengthSeconds", 0) * 1000L;
                JSONObject thumbObj = details.optJSONObject("thumbnail");
                JSONArray thumbs = thumbObj != null ? thumbObj.optJSONArray("thumbnails") : null;
                if (thumbs != null && thumbs.length() > 0) {
                    JSONObject last = thumbs.optJSONObject(thumbs.length() - 1);
                    if (last != null) video.thumbnail = last.optString("url", null);
                }
            }
            if (video.title == null || video.title.isEmpty()) video.title = "YouTube " + videoId;
            if (video.thumbnail == null) video.thumbnail = "https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg";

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
        } catch (Exception e) {
            return null;
        }
    }

    /** Dự phòng gọi cụm Piped API công khai nếu WebView không lấy được luồng. */
    private static FbExtractor.Video extractViaPipedFallback(String videoId) {
        String[] instances = new String[]{
                "https://pipedapi.kavin.rocks",
                "https://pipedapi.tokhmi.xyz",
                "https://pipedapi.moomoo.me",
                "https://api.piped.projectsegfau.lt"
        };
        for (String base : instances) {
            try {
                HttpURLConnection conn = (HttpURLConnection) new URL(base + "/streams/" + videoId).openConnection();
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(10000);
                conn.setRequestProperty("User-Agent", WEB_UA);
                if (conn.getResponseCode() != 200) continue;

                String raw = readStream(conn.getInputStream());
                JSONObject root = new JSONObject(raw);
                FbExtractor.Video v = new FbExtractor.Video();
                v.platform = "yt";
                v.id = videoId;
                v.sourceUrl = "https://www.youtube.com/watch?v=" + videoId;
                v.title = root.optString("title", "YouTube " + videoId);
                v.thumbnail = root.optString("thumbnailUrl", "https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg");
                v.durationMs = root.optLong("duration", 0) * 1000L;

                String hls = root.optString("hls", null);
                if (hls != null && hls.startsWith("http")) v.hdUrl = hls;

                JSONArray videoStreams = root.optJSONArray("videoStreams");
                if (videoStreams != null) {
                    for (int i = 0; i < videoStreams.length(); i++) {
                        JSONObject sObj = videoStreams.optJSONObject(i);
                        if (sObj == null) continue;
                        String u = sObj.optString("url", null);
                        if (u == null || !u.startsWith("http")) continue;
                        boolean videoOnly = sObj.optBoolean("videoOnly", true);
                        int h = sObj.optInt("height", 0);
                        if (!videoOnly) {
                            if (h >= 720 && v.hdUrl == null) v.hdUrl = u;
                            else if (v.sdUrl == null) v.sdUrl = u;
                        } else if (sObj.optString("mimeType", "").startsWith("video/mp4")) {
                            FbExtractor.Stream st = new FbExtractor.Stream();
                            st.url = u;
                            st.width = sObj.optInt("width", 0);
                            st.height = h;
                            st.bandwidth = sObj.optInt("bitrate", 0);
                            st.codecs = sObj.optString("mimeType", "");
                            v.videoStreams.add(st);
                        }
                    }
                }

                JSONArray audioStreams = root.optJSONArray("audioStreams");
                if (audioStreams != null) {
                    for (int i = 0; i < audioStreams.length(); i++) {
                        JSONObject aObj = audioStreams.optJSONObject(i);
                        if (aObj == null) continue;
                        String u = aObj.optString("url", null);
                        if (u != null && u.startsWith("http")
                                && aObj.optString("mimeType", "").startsWith("audio/mp4")) {
                            FbExtractor.Stream st = new FbExtractor.Stream();
                            st.url = u;
                            st.bandwidth = aObj.optInt("bitrate", 0);
                            st.codecs = aObj.optString("mimeType", "");
                            v.audioStreams.add(st);
                        }
                    }
                }

                if (v.hasMedia()) return v;
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private static android.app.Application getApplicationContext() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            return (android.app.Application) at.getMethod("currentApplication").invoke(null);
        } catch (Exception e) {
            return null;
        }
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