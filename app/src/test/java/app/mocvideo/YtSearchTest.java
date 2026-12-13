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

public class YtSearchTest {

    private static String resource(String name) throws Exception {
        InputStream in = YtSearchTest.class.getClassLoader().getResourceAsStream(name);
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

    private static YtExtractor.SearchItem byId(YtExtractor.SearchPage page, String id) {
        for (YtExtractor.SearchItem it : page.items) if (it.id.equals(id)) return it;
        return null;
    }

    @Test
    public void keepsOnlyRealVideosInOrder() throws Exception {
        YtExtractor.SearchPage page = YtExtractor.parseSearch(resource("yt_search.json"));
        assertEquals("[aaaaaaaaaa1, aaaaaaaaaa2, lockuplock1, shelfvideo1, livelive001]", ids(page).toString());
    }

    @Test
    public void skipsAdsShortsPlaylistsAndChannels() throws Exception {
        YtExtractor.SearchPage page = YtExtractor.parseSearch(resource("yt_search.json"));
        for (String bad : new String[]{"ADADADADAD1", "shortshort1", "reelinside01", "reelreel001",
                "plplplpl001", "PL999", "short"}) {
            assertNull(bad, byId(page, bad));
        }
    }

    @Test
    public void readsTitleChannelDurationAndInfo() throws Exception {
        YtExtractor.SearchPage page = YtExtractor.parseSearch(resource("yt_search.json"));
        YtExtractor.SearchItem a = byId(page, "aaaaaaaaaa1");
        assertEquals("Phim Hay Tập 1", a.title);
        assertEquals("Kênh Phim", a.channel);
        assertEquals((12 * 60 + 34) * 1000L, a.durationMs);
        assertEquals("1,2 N lượt xem · 3 tháng trước", a.info);
        assertEquals("https://www.youtube.com/watch?v=aaaaaaaaaa1", a.url());

        YtExtractor.SearchItem b = byId(page, "aaaaaaaaaa2");
        assertEquals("Kênh Dài", b.channel);
        assertEquals((3600 + 2 * 60 + 3) * 1000L, b.durationMs);
    }

    @Test
    public void readsNewStyleLockupVideo() throws Exception {
        YtExtractor.SearchItem l = byId(YtExtractor.parseSearch(resource("yt_search.json")), "lockuplock1");
        assertEquals("Phim Hay Tập 3", l.title);
        assertEquals(7 * 60 * 1000L + 5000, l.durationMs);
    }

    @Test
    public void liveVideoHasNoDuration() throws Exception {
        assertEquals(0, byId(YtExtractor.parseSearch(resource("yt_search.json")), "livelive001").durationMs);
    }

    @Test
    public void findsContinuationToken() throws Exception {
        assertEquals("TOKEN_TRANG_2", YtExtractor.parseSearch(resource("yt_search.json")).continuation);
    }

    @Test
    public void parsesMorePage() throws Exception {
        YtExtractor.SearchPage page = YtExtractor.parseSearch(resource("yt_search_more.json"));
        assertEquals("[moremore001]", ids(page).toString());
        assertNull(page.continuation);
    }

    @Test
    public void badJsonGivesEmptyPage() {
        assertTrue(YtExtractor.parseSearch("không phải json").items.isEmpty());
        assertTrue(YtExtractor.parseSearch("").items.isEmpty());
        assertTrue(YtExtractor.parseSearch("{}").items.isEmpty());
        assertNull(YtExtractor.parseSearch("{}").continuation);
    }

    @Test
    public void tellsLinksFromKeywords() {
        assertTrue(YtExtractor.looksLikeUrl("https://www.youtube.com/@kenh"));
        assertTrue(YtExtractor.looksLikeUrl("youtube.com/playlist?list=PL1"));
        assertTrue(YtExtractor.looksLikeUrl("youtu.be/abc"));
        assertTrue(YtExtractor.looksLikeUrl("www.example.com/x"));
        assertTrue(YtExtractor.looksLikeUrl("  https://example.com  "));
        assertFalse(YtExtractor.looksLikeUrl("phim hay tập 1"));
        assertFalse(YtExtractor.looksLikeUrl("nhạc youtube hay nhất"));
        assertFalse(YtExtractor.looksLikeUrl("cách dùng youtube.com mới"));
        assertFalse(YtExtractor.looksLikeUrl(null));
    }

    @Test
    public void thumbnailUrlFromId() throws Exception {
        YtExtractor.SearchItem a = byId(YtExtractor.parseSearch(resource("yt_search.json")), "aaaaaaaaaa1");
        assertEquals("https://i.ytimg.com/vi/aaaaaaaaaa1/mqdefault.jpg", a.thumbUrl());
    }

    @Test
    public void parsesPlainSuggestions() {
        List<String> s = YtExtractor.parseSuggestions(
                "[\"phim hay\",[\"phim hay 2026\",\"phim hay tập 1\",\"Phim Hay\",\"phim hay 2026\",\"\"]]", "phim hay");
        assertEquals("[phim hay 2026, phim hay tập 1]", s.toString());
    }

    @Test
    public void parsesJsonpAndNestedSuggestions() {
        String raw = "window.google.ac.h([\"nhạc\",[[\"nhạc trẻ\",0],[\"nhạc  lofi\",0]],{\"k\":[\"QUERY\"]}])";
        assertEquals("[nhạc trẻ, nhạc lofi]", YtExtractor.parseSuggestions(raw, "nhạc").toString());
    }

    @Test
    public void suggestionsCappedAtEight() {
        StringBuilder sb = new StringBuilder("[\"a\",[");
        for (int i = 0; i < 20; i++) sb.append(i > 0 ? "," : "").append("\"gợi ý ").append(i).append("\"");
        sb.append("]]");
        assertEquals(8, YtExtractor.parseSuggestions(sb.toString(), "a").size());
    }

    @Test
    public void badSuggestionsGiveEmptyList() {
        assertTrue(YtExtractor.parseSuggestions(null, "a").isEmpty());
        assertTrue(YtExtractor.parseSuggestions("", "a").isEmpty());
        assertTrue(YtExtractor.parseSuggestions("<html>lỗi</html>", "a").isEmpty());
        assertTrue(YtExtractor.parseSuggestions("[\"a\"]", "a").isEmpty());
        assertTrue(YtExtractor.parseSuggestions("[\"a\",\"không phải mảng\"]", "a").isEmpty());
    }

    @Test
    public void shortTextGetsNoSuggestionRequest() throws Exception {
        assertTrue(YtExtractor.suggest(null).isEmpty());
        assertTrue(YtExtractor.suggest(" a ").isEmpty());
    }

    @Test
    public void thumbUrlIsBuiltFromElevenCharVideoId() {
        assertEquals("https://i.ytimg.com/vi/dQw4w9WgXcQ/mqdefault.jpg", YtExtractor.thumbUrlForId("dQw4w9WgXcQ"));
        assertEquals("https://i.ytimg.com/vi/a-_B1c2D3e4/mqdefault.jpg", YtExtractor.thumbUrlForId("a-_B1c2D3e4"));
        assertNull(YtExtractor.thumbUrlForId(null));
        assertNull(YtExtractor.thumbUrlForId(""));
        assertNull(YtExtractor.thumbUrlForId("1234567890")); // thiếu ký tự
        assertNull(YtExtractor.thumbUrlForId("1234567890123")); // và thừa ký tự (id Facebook)
        assertNull(YtExtractor.thumbUrlForId("dQw4w9WgXc/")); // ký tự lạ không lọt vào địa chỉ
    }

    @Test
    public void largerThumbUrlIsTheBackupSize() {
        assertEquals("https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg", YtExtractor.hqThumbUrlForId("dQw4w9WgXcQ"));
        assertNull(YtExtractor.hqThumbUrlForId(null));
        assertNull(YtExtractor.hqThumbUrlForId("1234567890123"));
        assertNull(YtExtractor.hqThumbUrlForId("dQw4w9WgXc/"));
    }
}
