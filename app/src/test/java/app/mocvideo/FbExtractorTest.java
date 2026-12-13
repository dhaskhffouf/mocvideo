package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

import org.junit.Test;

/**
 * Khi Facebook đổi trang: lưu mã nguồn trang bị lỗi vào src/test/resources,
 * viết thêm một test ở đây rồi sửa FbExtractor cho đến khi đạt.
 */
public class FbExtractorTest {

    private String page(String name) throws IOException {
        InputStream in = getClass().getResourceAsStream("/" + name);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        return out.toString("UTF-8");
    }

    @Test
    public void readsAllStreams() throws IOException {
        FbExtractor.Video v = FbExtractor.parse(page("page.html"), "222222222222", "x");
        assertEquals("222222222222", v.id);
        assertEquals("Video đích", v.title);
        assertEquals(61000, v.durationMs);
        assertTrue(v.hdUrl.endsWith("T_hd.mp4"));
        assertTrue(v.sdUrl.endsWith("T_sd.mp4"));
        assertEquals(2, v.videoStreams.size());
        assertEquals(1, v.audioStreams.size());
        assertEquals(1080, v.videoStreams.get(1).shortSide());
        assertTrue(v.videoStreams.get(0).url.endsWith("?a=1&b=2"));
    }

    @Test
    public void picksRequestedVideo() throws IOException {
        assertTrue(FbExtractor.parse(page("two.html"), "222222222222", "x").hdUrl.endsWith("T_hd.mp4"));
        try {
            FbExtractor.parse(page("two.html"), "444444444444", "x");
            fail("không được lấy nhầm video khác");
        } catch (FbExtractor.ExtractException expected) {
            // đúng
        }
    }

    @Test
    public void readsNewDeliveryFormat() throws IOException {
        FbExtractor.Video v = FbExtractor.parse(page("new.html"), null, "x");
        assertEquals("333333333333", v.id);
        assertEquals("Tiêu đề & thử", v.title);
        assertTrue(v.hdUrl.endsWith("N_hd.mp4"));
        assertTrue(v.sdUrl.endsWith("N_sd.mp4"));
        assertEquals(2, v.videoStreams.size());
    }

    @Test
    public void removesViewCountsFromTitle() {
        assertEquals("hài vãi | Review Tumlum",
                FbExtractor.cleanTitle("392K views · 7.5K reactions | hài vãi | Review Tumlum"));
        assertEquals("Một video", FbExtractor.cleanTitle("1,234 views | Một video"));
        assertEquals("10 views of Hanoi | A", FbExtractor.cleanTitle("10 views of Hanoi | A"));
        assertEquals("Tiêu đề thường", FbExtractor.cleanTitle("Tiêu đề thường"));
    }

    @Test
    public void findsThumbnail() throws IOException {
        String json = "{\"__typename\":\"Video\",\"id\":\"555555555\","
                + "\"browser_native_sd_url\":\"https://video.xx.fbcdn.net/a.mp4\","
                + "\"preferred_thumbnail\":{\"image\":{\"uri\":\"https://scontent.xx.fbcdn.net/t.jpg\"}}}";
        String html = "<script type=\"application/json\">" + json + "</script>";
        assertEquals("https://scontent.xx.fbcdn.net/t.jpg", FbExtractor.parse(html, "555555555", "x").thumbnail);
    }

    @Test
    public void reportsLoginWall() {
        try {
            FbExtractor.parse("<html><form id=\"login_form\"></form></html>", "1", "x");
            fail();
        } catch (FbExtractor.ExtractException e) {
            assertTrue(e.getMessage().contains("đăng nhập"));
        }
    }

    @Test
    public void findsFacebookLinks() {
        assertEquals("https://www.facebook.com/share/v/AbC/?mibextid=x",
                FbExtractor.findLink("Xem nè https://www.facebook.com/share/v/AbC/?mibextid=x nha"));
        assertEquals("https://fb.watch/abc/", FbExtractor.findLink("fb.watch/abc/"));
        assertNull(FbExtractor.findLink("https://notfacebook.com/a"));
        assertNull(FbExtractor.findLink("https://facebook.com.evil.com/a"));
        assertFalse(FbExtractor.isFacebookUrl("https://evil.com/?u=facebook.com"));
    }

    @Test
    public void readsVideoIdFromLink() {
        assertEquals("123456", FbExtractor.videoIdFromUrl("https://www.facebook.com/reel/123456"));
        assertEquals("123456", FbExtractor.videoIdFromUrl("https://www.facebook.com/watch/?v=123456"));
        assertEquals("123456", FbExtractor.videoIdFromUrl("https://www.facebook.com/a/videos/ten/123456/"));
        assertNull(FbExtractor.videoIdFromUrl("https://www.facebook.com/groups/1/posts/2"));
    }

    // ---------------------------------------------------------------- ảnh bìa từ thẻ og:image

    @Test
    public void ogImageReadsCoverFromMeta() {
        assertEquals("https://scontent.fbcdn.net/v/t15/a.jpg?x=1&y=2",
                FbExtractor.ogImage("<head><meta property=\"og:image\" "
                        + "content=\"https://scontent.fbcdn.net/v/t15/a.jpg?x=1&amp;y=2\" /></head>"));
    }

    @Test
    public void ogImageAcceptsContentBeforeProperty() {
        assertEquals("https://scontent.fbcdn.net/b.png",
                FbExtractor.ogImage("<meta content=\"https://scontent.fbcdn.net/b.png\" property=\"og:image\">"));
    }

    @Test
    public void ogImageIgnoresOtherMetaAndSizeTags() {
        String html = "<meta property=\"og:image:width\" content=\"1280\">"
                + "<meta property=\"og:title\" content=\"Tên\">"
                + "<meta property=\"og:image\" content=\"https://cdn.example/c.webp\">";
        assertEquals("https://cdn.example/c.webp", FbExtractor.ogImage(html));
    }

    @Test
    public void ogImageRejectsWhatIsNotAVideoCover() {
        assertNull(FbExtractor.ogImage(null));
        assertNull(FbExtractor.ogImage("<head><title>không có ảnh</title></head>"));
        assertNull(FbExtractor.ogImage("<meta property=\"og:image\" content=\"http://cdn.example/d.jpg\">"));
        assertNull(FbExtractor.ogImage("<meta property=\"og:image\" content=\"https://cdn.example/d.gif\">"));
        // ảnh chung của Facebook (logo, trang đăng nhập), không phải ảnh của video
        assertNull(FbExtractor.ogImage("<meta property=\"og:image\" "
                + "content=\"https://static.xx.fbcdn.net/images/logo.png\">"));
        assertNull(FbExtractor.ogImage("<meta property=\"og:image\" "
                + "content=\"https://www.facebook.com/rsrc.php/v3/yy/r/abc.png\">"));
    }

    @Test
    public void parseUsesOgImageOnlyWhenPageDataHasNoCover() throws IOException {
        String meta = "<meta property=\"og:image\" content=\"https://scontent.fbcdn.net/og.jpg\">";
        String plain = page("page.html");
        assertNull(FbExtractor.parse(plain, "222222222222", "x").thumbnail);
        assertEquals("https://scontent.fbcdn.net/og.jpg",
                FbExtractor.parse(meta + plain, "222222222222", "x").thumbnail);
    }
}
