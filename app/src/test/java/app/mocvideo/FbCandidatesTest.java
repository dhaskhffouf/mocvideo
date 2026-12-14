package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.Test;

/** Danh sách video liên quan chỉ được chứa video thật, không lẫn tên trang hay người đăng. */
public class FbCandidatesTest {

    private static List<FbExtractor.RelatedItem> parse(String html) {
        List<FbExtractor.RelatedItem> out = new ArrayList<FbExtractor.RelatedItem>();
        FbExtractor.parseCandidatesFromHtml(html, "Phim Hay Tập 5", new HashSet<String>(), out);
        return out;
    }

    private static boolean has(List<FbExtractor.RelatedItem> list, String id) {
        for (FbExtractor.RelatedItem it : list) {
            if (id.equals(it.id)) return true;
        }
        return false;
    }

    private String resource(String name) throws IOException {
        InputStream in = getClass().getResourceAsStream("/" + name);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        return out.toString("UTF-8");
    }

    @Test
    public void pagesAndPeopleAreNotVideos() {
        String html = "<div>"
                + "{\"__typename\":\"Page\",\"id\":\"100064000000001\",\"name\":\"Chuột Xem Phim Suốt\"}"
                + "{\"__typename\":\"User\",\"id\":\"100064000000002\",\"name\":\"Dương Minh Tuấn\"}"
                + "{\"id\":\"100064000000003\",\"name\":\"Nguyễn Nguyễn\"}"
                + "</div>";
        assertTrue(parse(html).isEmpty());
    }

    @Test
    public void videoObjectsAreKept() {
        String html = "<div>"
                + "{\"__typename\":\"Video\",\"id\":\"200000000000001\",\"name\":\"Phim Hay Tập 6\"}"
                + "{\"id\":\"200000000000002\",\"name\":\"Phim Hay Tập 7\",\"__typename\":\"Video\"}"
                + "{\"__typename\": \"Video\", \"id\": \"200000000000003\", \"name\": \"Phim Hay Tập 8\"}"
                + "</div>";
        List<FbExtractor.RelatedItem> list = parse(html);
        assertEquals(3, list.size());
        for (FbExtractor.RelatedItem it : list) {
            assertEquals("https://www.facebook.com/watch/?v=" + it.id, it.url);
            assertTrue(it.title, it.isNextPart);
        }
    }

    @Test
    public void videoIdKeyIsEnoughEvenWithoutTypename() {
        List<FbExtractor.RelatedItem> list = parse("{\"video_id\":\"300000000000001\",\"title\":\"Phim Hay Tập 6\"}");
        assertEquals(1, list.size());
        assertEquals("300000000000001", list.get(0).id);
    }

    @Test
    public void pageNextToVideoIsStillDropped() {
        String html = "{\"__typename\":\"Video\",\"id\":\"400000000000001\",\"name\":\"Phim Hay Tập 6\"}"
                + "{\"__typename\":\"Page\",\"id\":\"400000000000002\",\"name\":\"Chuột Xem Phim Suốt\"}";
        List<FbExtractor.RelatedItem> list = parse(html);
        assertEquals(1, list.size());
        assertTrue(has(list, "400000000000001"));
        assertFalse(has(list, "400000000000002"));
    }

    @Test
    public void ownerOfTheVideoIsNotListedAsVideo() throws IOException {
        // trong trang mẫu, người đăng là {"__typename": "User", "id": "100000000000001", "name": "ai do"}
        List<FbExtractor.RelatedItem> list = parse(resource("page.html"));
        assertFalse(has(list, "100000000000001"));
        for (FbExtractor.RelatedItem it : list) assertFalse(it.title, "ai do".equals(it.title));
    }

    @Test
    public void currentVideoAndDuplicatesAreSkipped() {
        Set<String> seen = new HashSet<String>();
        seen.add("500000000000001");
        List<FbExtractor.RelatedItem> out = new ArrayList<FbExtractor.RelatedItem>();
        String html = "{\"__typename\":\"Video\",\"id\":\"500000000000001\",\"name\":\"Phim Hay Tập 5\"}"
                + "{\"__typename\":\"Video\",\"id\":\"500000000000002\",\"name\":\"Phim Hay Tập 6\"}"
                + "{\"__typename\":\"Video\",\"id\":\"500000000000002\",\"name\":\"Phim Hay Tập 6\"}";
        FbExtractor.parseCandidatesFromHtml(html, "Phim Hay Tập 5", seen, out);
        assertEquals(1, out.size());
        assertEquals("500000000000002", out.get(0).id);
    }

    @Test
    public void insideVideoObjectChecksOnlyTheEnclosingObject() {
        String html = "{\"__typename\":\"Video\",\"id\":\"1\"} {\"id\":\"600000000000001\",\"name\":\"Ten Nguoi\"}";
        int at = html.indexOf("\"id\":\"600000000000001\"");
        assertFalse(FbExtractor.insideVideoObject(html, at, html.length()));
        assertFalse(FbExtractor.insideVideoObject("không có ngoặc", 3, 5));
    }
}
