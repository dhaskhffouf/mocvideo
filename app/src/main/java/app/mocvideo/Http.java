package app.mocvideo;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.net.CookieHandler;
import java.net.CookieManager;
import java.net.HttpURLConnection;
import java.net.URL;

/** Tải trang và tải file. Chỉ dùng Java chuẩn để kiểm thử được ngoài điện thoại. */
public final class Http {
    static final String BROWSER_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
            + "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36";
    private static final String APP_UA = "MocVideo/1.0";
    private static final int MAX_PAGE = 15 * 1024 * 1024;
    /** Chỉ đọc chừng này byte đầu trang khi cần lấy thẻ meta (ảnh bìa), không tải cả trang. */
    static final int HEAD_BYTES = 160 * 1024;
    static int chunkSize = 10 * 1024 * 1024;

    static {
        if (CookieHandler.getDefault() == null) CookieHandler.setDefault(new CookieManager());
    }

    public static final class Page {
        public final String url;
        public final String body;
        Page(String url, String body) { this.url = url; this.body = body; }
    }

    public interface Progress {
        void update(long done, long total);
    }

    /** Tải trang Facebook, tự đi theo chuyển hướng nhưng không rời khỏi Facebook. */
    public static Page getPage(String url) throws IOException {
        return fetch(url, false);
    }

    /**
     * Như {@link #getPage} nhưng chỉ đọc phần đầu trang (tối đa {@link #HEAD_BYTES}) và dừng sớm khi đã thấy thẻ
     * og:image hoặc hết phần head. Dùng để lấy ảnh bìa mà không tải cả trang video.
     */
    public static Page getHead(String url) throws IOException {
        return fetch(url, true);
    }

    private static Page fetch(String url, boolean headOnly) throws IOException {
        for (int hop = 0; hop < 8; hop++) {
            if (url.startsWith("http://")) url = "https://" + url.substring(7);
            if (!FbExtractor.isFacebookUrl(url)) throw new IOException("Link chuyển ra ngoài Facebook");
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(headOnly ? 10000 : 20000);
            c.setReadTimeout(headOnly ? 15000 : 30000);
            c.setRequestProperty("User-Agent", BROWSER_UA);
            c.setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8");
            c.setRequestProperty("Accept-Language", "en-us,en;q=0.5");
            c.setRequestProperty("Sec-Fetch-Mode", "navigate");
            try {
                int code = c.getResponseCode();
                if (code >= 300 && code < 400) {
                    String next = c.getHeaderField("Location");
                    if (next == null) throw new IOException("Chuyển hướng không có địa chỉ");
                    url = new URL(new URL(url), next).toString();
                    continue;
                }
                if (code != 200) throw new IOException("Facebook trả về mã lỗi " + code);
                InputStream in = c.getInputStream();
                try {
                    if (headOnly) return new Page(url, readHead(in, HEAD_BYTES));
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                        if (out.size() > MAX_PAGE) throw new IOException("Trang quá lớn");
                    }
                    return new Page(url, out.toString("UTF-8"));
                } finally {
                    in.close();
                }
            } finally {
                c.disconnect();
            }
        }
        throw new IOException("Chuyển hướng quá nhiều lần");
    }

    /**
     * Đọc phần đầu của trang, tối đa {@code limit} byte. Dừng sớm khi đã đọc được thẻ og:image đầy đủ
     * hoặc đã qua hết phần head, vì lúc đó không còn gì cần đọc nữa.
     */
    static String readHead(InputStream in, int limit) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        int checkedAt = 0;
        while (out.size() < limit && (n = in.read(buf, 0, Math.min(buf.length, limit - out.size()))) > 0) {
            out.write(buf, 0, n);
            if (out.size() - checkedAt >= 16 * 1024) {
                checkedAt = out.size();
                String text = out.toString("UTF-8");
                if (FbExtractor.ogImage(text) != null || text.contains("</head>")) return text;
            }
        }
        return out.toString("UTF-8");
    }

    /** Tải file theo từng đoạn, lỗi mạng thì thử lại đúng đoạn đó. */
    public static void download(String url, File target, Progress progress) throws IOException {
        RandomAccessFile file = new RandomAccessFile(target, "rw");
        try {
            file.setLength(0);
            long done = 0;
            long total = -1;
            int failures = 0;
            byte[] buf = new byte[65536];
            while (total < 0 || done < total) {
                HttpURLConnection c = null;
                long start = done;
                try {
                    c = (HttpURLConnection) new URL(url).openConnection();
                    c.setConnectTimeout(20000);
                    c.setReadTimeout(30000);
                    c.setRequestProperty("User-Agent", APP_UA);
                    c.setRequestProperty("Accept-Encoding", "identity");
                    c.setRequestProperty("Range", "bytes=" + done + "-" + (done + chunkSize - 1));
                    int code = c.getResponseCode();
                    long expected;
                    if (code == 206) {
                        String range = c.getHeaderField("Content-Range");   // bytes a-b/tổng
                        total = Long.parseLong(range.substring(range.indexOf('/') + 1).trim());
                        expected = Math.min(chunkSize, total - done);
                    } else if (code == 200) {   // máy chủ bỏ qua Range: tải một lèo
                        file.setLength(0);
                        done = 0;
                        start = 0;
                        total = c.getContentLength();
                        expected = total;
                    } else {
                        throw new IOException("Máy chủ video trả về mã lỗi " + code);
                    }
                    file.seek(done);
                    InputStream in = c.getInputStream();
                    try {
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            file.write(buf, 0, n);
                            done += n;
                            if (progress != null) progress.update(done, total);
                        }
                    } finally {
                        in.close();
                    }
                    if (expected >= 0 && done - start < expected) throw new IOException("Mất kết nối giữa chừng");
                    if (total < 0) total = done;
                    if (done == start) throw new IOException("Máy chủ không gửi dữ liệu");
                    failures = 0;
                } catch (IOException e) {
                    if (++failures >= 4) throw e;
                    done = start;
                    file.setLength(done);
                    try {
                        Thread.sleep(1500L * failures);
                    } catch (InterruptedException ignored) {
                        throw e;
                    }
                } finally {
                    if (c != null) c.disconnect();
                }
            }
        } finally {
            file.close();
        }
    }
}
