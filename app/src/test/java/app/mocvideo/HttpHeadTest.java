package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;

import org.junit.Test;

public class HttpHeadTest {

    /** Đếm số byte đã bị đọc, để biết hàm đọc đầu trang có dừng sớm không. */
    private static final class Counting extends InputStream {
        private final byte[] data;
        int pos;

        Counting(byte[] data) {
            this.data = data;
        }

        @Override
        public int read() {
            return pos < data.length ? (data[pos++] & 0xFF) : -1;
        }

        @Override
        public int read(byte[] b, int off, int len) {
            if (pos >= data.length) return -1;
            int n = Math.min(len, data.length - pos);
            System.arraycopy(data, pos, b, off, n);
            pos += n;
            return n;
        }
    }

    private static String filler(int bytes) {
        StringBuilder sb = new StringBuilder();
        while (sb.length() < bytes) sb.append("<script>var a=1;</script>\n");
        return sb.toString();
    }

    @Test
    public void shortPageIsReturnedWhole() throws IOException {
        String html = "<html><head><title>x</title></head><body>Xin chào</body></html>";
        assertEquals(html, Http.readHead(new ByteArrayInputStream(html.getBytes("UTF-8")), Http.HEAD_BYTES));
    }

    @Test
    public void stopsEarlyOnceOgImageIsRead() throws IOException {
        String html = "<html><head>" + "<meta property=\"og:image\" content=\"https://cdn.example/a.jpg\">"
                + filler(20 * 1024) + "</head><body>" + filler(400 * 1024) + "</body></html>";
        Counting in = new Counting(html.getBytes("UTF-8"));
        String head = Http.readHead(in, Http.HEAD_BYTES);
        assertEquals("https://cdn.example/a.jpg", FbExtractor.ogImage(head));
        assertTrue("đọc " + in.pos, in.pos <= 32 * 1024);
    }

    @Test
    public void stopsAfterHeadEndsEvenWithoutOgImage() throws IOException {
        String html = "<html><head><title>x</title>" + filler(20 * 1024) + "</head><body>" + filler(400 * 1024)
                + "</body></html>";
        Counting in = new Counting(html.getBytes("UTF-8"));
        String head = Http.readHead(in, Http.HEAD_BYTES);
        assertTrue(head.contains("</head>"));
        assertTrue("đọc " + in.pos, in.pos <= 32 * 1024);
    }

    @Test
    public void neverReadsPastTheLimit() throws IOException {
        String html = "<html><head>" + filler(500 * 1024);   // không có og:image, không có </head>
        Counting in = new Counting(html.getBytes("UTF-8"));
        String head = Http.readHead(in, 64 * 1024);
        assertEquals(64 * 1024, in.pos);
        assertFalse(head.contains("</head>"));
    }

    @Test
    public void ogImageCutInHalfIsNotAccepted() throws IOException {
        String html = filler(30 * 1024) + "<meta property=\"og:image\" content=\"https://cdn.example/cut.jp";
        String head = Http.readHead(new ByteArrayInputStream(html.getBytes("UTF-8")), Http.HEAD_BYTES);
        assertEquals(null, FbExtractor.ogImage(head));
    }
}
