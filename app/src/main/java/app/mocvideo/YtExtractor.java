package app.mocvideo;

import android.graphics.Bitmap;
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

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Đọc link YouTube bằng WebView Chromium thật, ép MP4 ngay từ onPageStarted để tránh bot-check & WebM. */
public final class YtExtractor {

    private static final String WEB_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
    private static final String ANDROID_TESTSUITE_UA = "com.google.android.youtube/19.29.37 (Linux; U; Android 14; en_US) gzip";

    private static volatile String cachedWebViewUa = null;
    private static final Map<String, String> streamUaByVideoId = Collections.synchronizedMap(new HashMap<String, String>());

    private static final Pattern LINK = Pattern.compile(
            "(?:https?://)?(?:[\\w-]+\\.)*(?:youtube\\.com|youtu\\.be)/[^\\s\"'<>]*",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern VIDEO_ID = Pattern.compile(
            "(?:v=|/shorts/|/embed/|/live/|youtu\\.be/)([a-zA-Z0-9_-]{11})");

    private static final String INJECT_MP4_ONLY_JS =
            "(function(){"
                    + "try {"
                    + "  if (!window.__mp4Hooked && window.MediaSource) {"
                    + "    window.__mp4Hooked = true;"
                    + "    var orig = MediaSource.isTypeSupported;"
                    + "    MediaSource.isTypeSupported = function(t) {"
                    + "      if (t) {"
                    + "        var s = String(t).toLowerCase();"
                    + "        if (s.indexOf('webm') !== -1 || s.indexOf('vp9') !== -1 || s.indexOf('vp09') !== -1 || s.indexOf('av01') !== -1 || s.indexOf('opus') !== -1) return false;"
                    + "      }"
                    + "      return orig.call(this, t);"
                    + "    };"
                    + "  }"
                    + "} catch(e) {}"
                    + "})();";

    public static String getActiveUserAgent() {
        return getActiveUserAgent(null);
    }

    public static String getActiveUserAgent(String videoId) {
        if (videoId != null) {
            String specific = streamUaByVideoId.get(videoId);
            if (specific != null && !specific.isEmpty()) {
                return specific;
            }
        }
        if (cachedWebViewUa != null && !cachedWebViewUa.isEmpty()) {
            return cachedWebViewUa;
        }
        try {
            android.app.Application app = getApplicationContext();
            if (app != null) {
                cachedWebViewUa = WebSettings.getDefaultUserAgent(app);
                return cachedWebViewUa;
            }
        } catch (Exception ignored) {
        }
        return WEB_UA;
    }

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

        // Cách 1: Nạp m.youtube.com trong WebView Chromium thật + khóa WebM từ onPageStarted để ép MP4
        FbExtractor.Video webViewVideo = extractViaHiddenWebViewMp4(videoId);
        if (webViewVideo != null && webViewVideo.hasMedia()) {
            streamUaByVideoId.put(videoId, getActiveUserAgent(null));
            return webViewVideo;
        }

        // Cách 2: Dự phòng TVHTML5_SIMPLY_EMBEDDED_PLAYER (ít bị chặn bot hơn IOS/VR)
        FbExtractor.Video embedVideo = extractViaEmbedClient(videoId);
        if (embedVideo != null && embedVideo.hasMedia()) {
            streamUaByVideoId.put(videoId, WEB_UA);
            return embedVideo;
        }

        throw new FbExtractor.ExtractException("Không lấy được luồng MP4 từ YouTube (video có thể bị giới hạn độ tuổi hoặc riêng tư).");
    }

    private static String stripRangeParams(String url) {
        if (url == null) return null;
        return url.replaceAll("([?&])(range|rn|rbuf)=[^&]*&?", "$1")
                .replaceAll("[?&]$", "");
    }

    private static String decodeUrl(String url) {
        try {
            return URLDecoder.decode(url, "UTF-8").toLowerCase(Locale.ROOT);
        } catch (Exception e) {
            return url.toLowerCase(Locale.ROOT);
        }
    }

    /** Nạp m.youtube.com, khóa WebM ngay khi bắt đầu tải trang, ép player xuất MP4 (avc1 + mp4a) hoặc muxed MP4. */
    private static FbExtractor.Video extractViaHiddenWebViewMp4(final String videoId) {
        final android.app.Application app = getApplicationContext();
        if (app == null) return null;

        final CountDownLatch latch = new CountDownLatch(1);
        final AtomicReference<String> videoMp4Ref = new AtomicReference<String>(null);
        final AtomicReference<String> audioMp4Ref = new AtomicReference<String>(null);
        final AtomicReference<String> muxedMp4Ref = new AtomicReference<String>(null);
        final AtomicReference<String> pageTitleRef = new AtomicReference<String>(null);
        final AtomicReference<Long> durationMsRef = new AtomicReference<Long>(0L);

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
                    cachedWebViewUa = ws.getUserAgentString();

                    final Runnable poller = new Runnable() {
                        int tries = 0;

                        @Override
                        public void run() {
                            if (latch.getCount() == 0 || tries++ > 35) return;
                            String js = INJECT_MP4_ONLY_JS
                                    + "(function(){"
                                    + "try {"
                                    + "  var v = document.querySelector('video');"
                                    + "  if (v) {"
                                    + "    v.muted = true;"
                                    + "    if (v.paused) { var p = v.play(); if (p && p.catch) p.catch(function(){}); }"
                                    + "  }"
                                    + "  var btns = document.querySelectorAll('.ytp-large-play-button, .ytp-play-button, button[aria-label*=\"Phát\"], button[aria-label*=\"Play\"], .ytm-autonav-cancel-button');"
                                    + "  for (var i = 0; i < btns.length; i++) { try { btns[i].click(); } catch(e){} }"
                                    + "  var dur = (v && v.duration && isFinite(v.duration)) ? Math.round(v.duration * 1000) : 0;"
                                    + "  var title = document.title ? document.title.replace(' - YouTube', '').trim() : '';"
                                    + "  if (window.ytInitialPlayerResponse && window.ytInitialPlayerResponse.videoDetails) {"
                                    + "    var vd = window.ytInitialPlayerResponse.videoDetails;"
                                    + "    if (vd.title) title = vd.title;"
                                    + "    if (!dur && vd.lengthSeconds) dur = parseInt(vd.lengthSeconds, 10) * 1000;"
                                    + "  }"
                                    + "  var src = (v && v.currentSrc) ? v.currentSrc : '';"
                                    + "  return JSON.stringify({title: title, dur: dur, src: src});"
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
                                        if (!t.isEmpty() && !t.equals("YouTube")) pageTitleRef.set(t);
                                        long d = res.optLong("dur", 0);
                                        if (d > 0) durationMsRef.set(d);

                                        String src = res.optString("src", "");
                                        if (src.startsWith("https://") && src.contains("googlevideo.com/videoplayback")) {
                                            muxedMp4Ref.set(stripRangeParams(src));
                                            latch.countDown();
                                            return;
                                        }

                                        if (muxedMp4Ref.get() != null
                                                || (videoMp4Ref.get() != null && audioMp4Ref.get() != null)) {
                                            latch.countDown();
                                        }
                                    } catch (Exception ignored) {
                                    }
                                }
                            });
                            if (latch.getCount() > 0) {
                                mainHandler.postDelayed(this, 400);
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
                        public void onPageStarted(WebView view, String url, Bitmap favicon) {
                            view.evaluateJavascript(INJECT_MP4_ONLY_JS, null);
                            mainHandler.postDelayed(poller, 350);
                        }

                        @Override
                        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                            try {
                                String u = request.getUrl().toString();
                                if (u.contains("googlevideo.com/videoplayback")) {
                                    String decoded = decodeUrl(u);
                                    String clean = stripRangeParams(u);
                                    if (decoded.contains("mime=audio/mp4")) {
                                        audioMp4Ref.set(clean);
                                    } else if (decoded.contains("mime=video/mp4")) {
                                        // Ưu tiên itag=18 (360p muxed cả hình lẫn tiếng) hoặc tách video/mp4
                                        if (decoded.contains("itag=18") || decoded.contains("itag=22")) {
                                            muxedMp4Ref.set(clean);
                                        } else {
                                            videoMp4Ref.set(clean);
                                        }
                                    }
                                    if (muxedMp4Ref.get() != null
                                            || (videoMp4Ref.get() != null && audioMp4Ref.get() != null)) {
                                        latch.countDown();
                                    }
                                }
                            } catch (Exception ignored) {
                            }
                            return super.shouldInterceptRequest(view, request);
                        }

                        @Override
                        public void onPageFinished(WebView view, String url) {
                            view.evaluateJavascript(INJECT_MP4_ONLY_JS, null);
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
            latch.await(16, TimeUnit.SECONDS);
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

        String muxed = muxedMp4Ref.get();
        String vTrack = videoMp4Ref.get();
        String aTrack = audioMp4Ref.get();

        if (muxed != null || (vTrack != null && aTrack != null)) {
            FbExtractor.Video v = new FbExtractor.Video();
            v.platform = "yt";
            v.id = videoId;
            v.sourceUrl = "https://www.youtube.com/watch?v=" + videoId;
            v.title = pageTitleRef.get() != null && !pageTitleRef.get().isEmpty()
                    ? pageTitleRef.get() : "YouTube " + videoId;
            v.thumbnail = "https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg";
            v.durationMs = durationMsRef.get();

            if (muxed != null) {
                v.hdUrl = muxed;
                v.sdUrl = muxed;
            }
            if (vTrack != null && aTrack != null) {
                FbExtractor.Stream vs = new FbExtractor.Stream();
                vs.url = vTrack;
                vs.height = 720;
                vs.codecs = "video/mp4";
                v.videoStreams.add(vs);

                FbExtractor.Stream as = new FbExtractor.Stream();
                as.url = aTrack;
                as.codecs = "audio/mp4";
                v.audioStreams.add(as);
            }
            return v;
        }
        return null;
    }

    /** Dự phòng qua TVHTML5_SIMPLY_EMBEDDED_PLAYER client. */
    private static FbExtractor.Video extractViaEmbedClient(String videoId) {
        try {
            String payload = "{"
                    + "\"videoId\":\"" + videoId + "\","
                    + "\"context\":{"
                    + "  \"client\":{"
                    + "    \"clientName\":\"TVHTML5_SIMPLY_EMBEDDED_PLAYER\","
                    + "    \"clientVersion\":\"2.0\","
                    + "    \"hl\":\"vi\",\"gl\":\"VN\""
                    + "  },"
                    + "  \"thirdParty\":{\"embedUrl\":\"https://www.youtube.com/\"}"
                    + "}"
                    + "}";
            String raw = postJson(
                    "https://www.youtube.com/youtubei/v1/player?prettyPrint=false",
                    payload, WEB_UA, "85", "2.0");
            if (raw == null || raw.isEmpty()) return null;

            JSONObject root = new JSONObject(raw);
            JSONObject streaming = root.optJSONObject("streamingData");
            if (streaming == null) return null;

            FbExtractor.Video video = new FbExtractor.Video();
            video.platform = "yt";
            video.id = videoId;
            video.sourceUrl = "https://www.youtube.com/watch?v=" + videoId;
            JSONObject details = root.optJSONObject("videoDetails");
            if (details != null) {
                video.title = details.optString("title", "YouTube " + videoId);
                video.durationMs = details.optLong("lengthSeconds", 0) * 1000L;
            }
            video.thumbnail = "https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg";

            JSONArray formats = streaming.optJSONArray("formats");
            if (formats != null) {
                for (int i = 0; i < formats.length(); i++) {
                    JSONObject f = formats.optJSONObject(i);
                    if (f == null) continue;
                    String url = f.optString("url", null);
                    String mime = f.optString("mimeType", "");
                    if (url != null && url.startsWith("http") && mime.contains("video/mp4")) {
                        if (video.hdUrl == null) video.hdUrl = url;
                        video.sdUrl = url;
                    }
                }
            }
            return video.hasMedia() ? video : null;
        } catch (Exception e) {
            return null;
        }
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