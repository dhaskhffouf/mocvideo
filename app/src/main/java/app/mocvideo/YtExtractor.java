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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Đọc link video YouTube bằng WebView Chromium thật, dùng đúng User-Agent & Cookie của máy để tránh 403. */
public final class YtExtractor {

    private static final String WEB_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
    private static volatile String cachedWebViewUa = null;

    private static final Pattern LINK = Pattern.compile(
            "(?:https?://)?(?:[\\w-]+\\.)*(?:youtube\\.com|youtu\\.be)/[^\\s\"'<>]*",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern VIDEO_ID = Pattern.compile(
            "(?:v=|/shorts/|/embed/|/live/|youtu\\.be/)([a-zA-Z0-9_-]{11})");

    public static String getActiveUserAgent() {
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
        return "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36";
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

        // Cách 1: Cho WebView thật nạp và kích phát để Chromium tự giải mã poToken & chữ ký n
        FbExtractor.Video webViewVideo = extractViaHiddenWebView(videoId);
        if (webViewVideo != null && webViewVideo.hasMedia()) {
            return webViewVideo;
        }

        // Cách 2: Dự phòng qua Piped / Invidious API công khai
        FbExtractor.Video fallbackVideo = extractViaPublicApiFallback(videoId);
        if (fallbackVideo != null && fallbackVideo.hasMedia()) {
            return fallbackVideo;
        }

        throw new FbExtractor.ExtractException("Không lấy được luồng phát video YouTube này (video có thể bị giới hạn độ tuổi hoặc riêng tư).");
    }

    private static String stripRangeParams(String url) {
        if (url == null) return null;
        return url.replaceAll("([?&])(range|rn|rbuf)=[^&]*&?", "$1")
                .replaceAll("[?&]$", "");
    }

    /** Nạp m.youtube.com trong WebView ẩn, kích hoạt phát để bắt luồng thật đã qua kiểm tra poToken. */
    private static FbExtractor.Video extractViaHiddenWebView(final String videoId) {
        final android.app.Application app = getApplicationContext();
        if (app == null) return null;

        final CountDownLatch latch = new CountDownLatch(1);
        final AtomicReference<String> hlsUrlRef = new AtomicReference<String>(null);
        final AtomicReference<String> videoTrackUrlRef = new AtomicReference<String>(null);
        final AtomicReference<String> audioTrackUrlRef = new AtomicReference<String>(null);
        final AtomicReference<String> muxedUrlRef = new AtomicReference<String>(null);
        final AtomicReference<String> playerJsonRef = new AtomicReference<String>(null);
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
                    // Dùng đúng User-Agent mặc định của WebView trên máy để khớp hoàn toàn với TLS/Chromium fingerprint
                    cachedWebViewUa = ws.getUserAgentString();

                    final Runnable poller = new Runnable() {
                        int tries = 0;

                        @Override
                        public void run() {
                            if (latch.getCount() == 0 || tries++ > 28) return;
                            String js = "(function(){"
                                    + "try {"
                                    + "  var v = document.querySelector('video');"
                                    + "  if (v) {"
                                    + "    v.muted = true;"
                                    + "    if (v.paused) { var p = v.play(); if (p && p.catch) p.catch(function(){}); }"
                                    + "  } else {"
                                    + "    var btn = document.querySelector('.ytp-large-play-button, button[aria-label*=\"Phát\"], button[aria-label*=\"Play\"]');"
                                    + "    if (btn) btn.click();"
                                    + "  }"
                                    + "  var dur = (v && v.duration && isFinite(v.duration)) ? Math.round(v.duration * 1000) : 0;"
                                    + "  var pr = window.ytInitialPlayerResponse || null;"
                                    + "  return JSON.stringify({title: document.title || '', dur: dur, player: pr});"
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
                                        long d = res.optLong("dur", 0);
                                        if (d > 0) durationMsRef.set(d);

                                        JSONObject pr = res.optJSONObject("player");
                                        if (pr != null && pr.has("streamingData")) {
                                            playerJsonRef.set(pr.toString());
                                        }

                                        // Chỉ chốt khi đã bắt được luồng phát thật từ trình duyệt (HLS hoặc Video+Audio hoặc Muxed)
                                        if (hlsUrlRef.get() != null
                                                || muxedUrlRef.get() != null
                                                || (videoTrackUrlRef.get() != null && audioTrackUrlRef.get() != null)) {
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
                                    latch.countDown();
                                } else if (u.contains("googlevideo.com/videoplayback")) {
                                    String clean = stripRangeParams(u);
                                    if (u.contains("mime=audio") || u.contains("mime%3Daudio")) {
                                        audioTrackUrlRef.set(clean);
                                    } else if (u.contains("mime=video") || u.contains("mime%3Dvideo")) {
                                        videoTrackUrlRef.set(clean);
                                    } else {
                                        muxedUrlRef.set(clean);
                                    }
                                    if (muxedUrlRef.get() != null
                                            || (videoTrackUrlRef.get() != null && audioTrackUrlRef.get() != null)) {
                                        latch.countDown();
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
            latch.await(14, TimeUnit.SECONDS);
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

        // Xây dựng metadata từ playerJson nếu có
        FbExtractor.Video meta = null;
        String pJson = playerJsonRef.get();
        if (pJson != null) {
            meta = parsePlayerMetaOnly(videoId, pJson);
        }

        String hls = hlsUrlRef.get();
        String muxed = muxedUrlRef.get();
        String vTrack = videoTrackUrlRef.get();
        String aTrack = audioTrackUrlRef.get();

        if (hls != null || muxed != null || (vTrack != null && aTrack != null)) {
            FbExtractor.Video v = new FbExtractor.Video();
            v.platform = "yt";
            v.id = videoId;
            v.sourceUrl = "https://www.youtube.com/watch?v=" + videoId;
            v.title = (meta != null && meta.title != null && !meta.title.isEmpty())
                    ? meta.title
                    : (pageTitleRef.get() != null && !pageTitleRef.get().isEmpty() ? pageTitleRef.get() : "YouTube " + videoId);
            v.thumbnail = (meta != null && meta.thumbnail != null)
                    ? meta.thumbnail
                    : "https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg";
            v.durationMs = (meta != null && meta.durationMs > 0) ? meta.durationMs : durationMsRef.get();

            if (hls != null) {
                v.hdUrl = hls;
            }
            if (muxed != null) {
                if (v.hdUrl == null) v.hdUrl = muxed;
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

        // Nếu chỉ bắt được 1 track video từ trình duyệt
        if (vTrack != null) {
            FbExtractor.Video v = new FbExtractor.Video();
            v.platform = "yt";
            v.id = videoId;
            v.sourceUrl = "https://www.youtube.com/watch?v=" + videoId;
            v.title = pageTitleRef.get() != null && !pageTitleRef.get().isEmpty() ? pageTitleRef.get() : "YouTube " + videoId;
            v.thumbnail = "https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg";
            v.durationMs = durationMsRef.get();
            v.hdUrl = vTrack;
            v.sdUrl = vTrack;
            return v;
        }

        return null;
    }

    private static FbExtractor.Video parsePlayerMetaOnly(String videoId, String jsonRaw) {
        try {
            JSONObject root = new JSONObject(jsonRaw);
            FbExtractor.Video video = new FbExtractor.Video();
            JSONObject details = root.optJSONObject("videoDetails");
            if (details != null) {
                video.title = details.optString("title", null);
                video.durationMs = details.optLong("lengthSeconds", 0) * 1000L;
                JSONObject thumbObj = details.optJSONObject("thumbnail");
                JSONArray thumbs = thumbObj != null ? thumbObj.optJSONArray("thumbnails") : null;
                if (thumbs != null && thumbs.length() > 0) {
                    JSONObject last = thumbs.optJSONObject(thumbs.length() - 1);
                    if (last != null) video.thumbnail = last.optString("url", null);
                }
            }
            return video;
        } catch (Exception e) {
            return null;
        }
    }

    /** Dự phòng gọi cụm Piped / Invidious API công khai nếu WebView không bắt kịp luồng. */
    private static FbExtractor.Video extractViaPublicApiFallback(String videoId) {
        String[] pipedInstances = new String[]{
                "https://pipedapi.kavin.rocks",
                "https://pipedapi.tokhmi.xyz",
                "https://pipedapi.moomoo.me",
                "https://api.piped.projectsegfau.lt"
        };
        for (String base : pipedInstances) {
            try {
                HttpURLConnection conn = (HttpURLConnection) new URL(base + "/streams/" + videoId).openConnection();
                conn.setConnectTimeout(7000);
                conn.setReadTimeout(9000);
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