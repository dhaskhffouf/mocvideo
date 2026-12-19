package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

public class YtHistoryTest {

    private static String resource(String name) throws Exception {
        InputStream in = YtHistoryTest.class.getClassLoader().getResourceAsStream(name);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        in.close();
        return out.toString("UTF-8");
    }

    private static List<String> ids(YtExtractor.SearchPage page) {
        List<String> out = new ArrayList<String>();
        for (YtExtractor.SearchItem it : page.items) out.add(it.id);
        return out;
    }

    @Test
    public void readsHistoryVideosInOrderAndDropsDuplicatesShortsPlaylistsChannels() throws Exception {
        YtExtractor.SearchPage page = YtExtractor.parseSearch(resource("yt_history.json"));
        assertEquals("[histvideo01, histvideo02, histlockup1]", ids(page).toString());
    }

    @Test
    public void readsTitleChannelDurationFromHistoryItems() throws Exception {
        YtExtractor.SearchPage page = YtExtractor.parseSearch(resource("yt_history.json"));
        YtExtractor.SearchItem a = page.items.get(0);
        assertEquals("Bài hát đã nghe", a.title);
        assertEquals("Kênh Nhạc", a.channel);
        assertEquals((4 * 60 + 5) * 1000L, a.durationMs);
        assertEquals("https://www.youtube.com/watch?v=histvideo01", a.url());
        YtExtractor.SearchItem b = page.items.get(1);
        assertEquals("Kênh Phim", b.channel);
        assertEquals((3600 + 20 * 60 + 30) * 1000L, b.durationMs);
        YtExtractor.SearchItem c = page.items.get(2);
        assertEquals("Video kiểu mới", c.title);
        assertEquals("Kênh Mới", c.channel);
        assertEquals((7 * 60 + 5) * 1000L, c.durationMs);
    }

    @Test
    public void firstPageHasContinuationAndNextPageIsReadFromAppendAction() throws Exception {
        YtExtractor.SearchPage first = YtExtractor.parseSearch(resource("yt_history.json"));
        assertEquals("HISTORY_NEXT_TOKEN", first.continuation);
        YtExtractor.SearchPage more = YtExtractor.parseSearch(resource("yt_history_more.json"));
        assertEquals("[histmore001]", ids(more).toString());
        assertNull(more.continuation);
    }

    @Test
    public void emptyHistoryGivesNoItemsAndNoToken() throws Exception {
        YtExtractor.SearchPage page = YtExtractor.parseSearch(resource("yt_history_empty.json"));
        assertTrue(page.items.isEmpty());
        assertNull(page.continuation);
    }

    @Test
    public void signedOutPageIsRecognised() throws Exception {
        String raw = resource("yt_history_signin.json");
        assertTrue(YtExtractor.looksSignedOut(raw));
        assertTrue(YtExtractor.parseSearch(raw).items.isEmpty());
        assertTrue(YtExtractor.looksSignedOut("... ServiceLogin?service=youtube ..."));
        assertFalse(YtExtractor.looksSignedOut(resource("yt_history.json")));
        assertFalse(YtExtractor.looksSignedOut(""));
        assertFalse(YtExtractor.looksSignedOut(null));
    }

    @Test
    public void hintSummarisesWithoutAnyCookieOrTokenValue() throws Exception {
        String raw = resource("yt_history.json");
        YtExtractor.SearchPage page = YtExtractor.parseSearch(raw);
        String hint = YtExtractor.historyHint(raw, page, 200);
        assertEquals("HTTP 200, " + raw.length() + " ký tự, 3 mục, trang sau có"
                + " | videoRenderer có, lockupViewModel có, yêu cầu đăng nhập không", hint);
        assertFalse(hint.contains("HISTORY_NEXT_TOKEN"));
    }

    @Test
    public void hintForBrokenOrEmptyResponse() {
        YtExtractor.SearchPage empty = YtExtractor.parseSearch("không phải json");
        assertEquals("HTTP 200, 15 ký tự, 0 mục, trang sau không"
                + " | videoRenderer không, lockupViewModel không, yêu cầu đăng nhập không",
                YtExtractor.historyHint("không phải json", empty, 200));
        assertEquals("HTTP 500, 0 ký tự, 0 mục, trang sau không"
                + " | videoRenderer không, lockupViewModel không, yêu cầu đăng nhập không",
                YtExtractor.historyHint(null, empty, 500));
    }
}
