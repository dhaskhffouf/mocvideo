package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Quét rộng các tập còn lại của phim: câu tìm, tập thiếu, bộ lọc, chọn danh sách phát. */
public class SeriesScanPlanTest {

    private static final String CUR = "Phim Tình Yêu Và Hận Thù Tập 5";

    private static FbExtractor.RelatedItem it(String id, String title, String channel, long durMs) {
        FbExtractor.RelatedItem r = new FbExtractor.RelatedItem(id, "https://x/" + id, title, null, durMs, false);
        r.channel = channel;
        return r;
    }

    private static List<FbExtractor.RelatedItem> list(FbExtractor.RelatedItem... items) {
        return new ArrayList<FbExtractor.RelatedItem>(Arrays.asList(items));
    }

    // ---------- câu tìm ----------

    @Test
    public void extraQueriesAddChannelAndPreviousEpisode() {
        List<String> normal = SeriesScanPlan.extraQueries(CUR, "Kênh Phim A", false);
        assertFalse(normal.isEmpty());
        for (String q : normal) assertTrue(q, q.contains("Kênh Phim A"));
        List<String> deep = SeriesScanPlan.extraQueries(CUR, "Kênh Phim A", true);
        boolean prev = false, first = false;
        for (String q : deep) {
            if (q.endsWith("tập 4")) prev = true;
            if (q.endsWith("tập 1")) first = true;
        }
        assertTrue(prev);
        assertTrue(first);
    }

    @Test
    public void extraQueriesEmptyWhenNothingToSearch() {
        assertTrue(SeriesScanPlan.extraQueries("Ab", "K", true).isEmpty());
        assertTrue(SeriesScanPlan.extraQueries(CUR, "", false).isEmpty());
    }

    @Test
    public void scanQueriesAreUniqueAndKeepBuildQueries() {
        List<String> q = SeriesScanPlan.scanQueries(CUR, "Kênh Phim A", true);
        assertTrue(q.size() >= SeriesQueries.build(CUR, true).size());
        java.util.Set<String> lower = new java.util.HashSet<String>();
        for (String s : q) assertTrue("trùng: " + s, lower.add(s.toLowerCase(java.util.Locale.ROOT)));
        assertEquals(SeriesQueries.build(CUR, true).get(0), q.get(0));
    }

    @Test
    public void episodeQueriesTargetOneEpisode() {
        List<String> q = SeriesScanPlan.episodeQueries(CUR, "Kênh Phim A", 3);
        assertFalse(q.isEmpty());
        for (String s : q) assertTrue(s, s.contains("3"));
        assertTrue(SeriesScanPlan.episodeQueries(CUR, "", 0).isEmpty());
    }

    // ---------- cần tìm thêm ----------

    @Test
    public void deepScanAlsoWantsPreviousEpisode() {
        EpisodeTitle cur = EpisodeTitle.parse(CUR);
        List<FbExtractor.RelatedItem> r = list(
                new FbExtractor.RelatedItem("a", "u", "Phim Tình Yêu Và Hận Thù Tập 6", null, 0, true),
                new FbExtractor.RelatedItem("b", "u", "Phim Tình Yêu Và Hận Thù Tập 7", null, 0, true),
                new FbExtractor.RelatedItem("c", "u", "Phim Tình Yêu Và Hận Thù Tập 8", null, 0, true));
        assertFalse(SeriesScanPlan.needMoreWide(r, cur, CUR, 3, false));
        assertTrue(SeriesScanPlan.needMoreWide(r, cur, CUR, 3, true)); // thiếu tập 4
        r.add(it("d", "Phim Tình Yêu Và Hận Thù Tập 4", "", 0));
        assertTrue(SeriesScanPlan.hasExactPrev(r, CUR));
        assertFalse(SeriesScanPlan.needMoreWide(r, cur, CUR, 3, true));
    }

    @Test
    public void firstEpisodeNeverNeedsPrevious() {
        String t = "Phim Tình Yêu Và Hận Thù Tập 1";
        EpisodeTitle cur = EpisodeTitle.parse(t);
        List<FbExtractor.RelatedItem> r = list(
                new FbExtractor.RelatedItem("a", "u", "Phim Tình Yêu Và Hận Thù Tập 2", null, 0, true),
                new FbExtractor.RelatedItem("b", "u", "Phim Tình Yêu Và Hận Thù Tập 3", null, 0, true),
                new FbExtractor.RelatedItem("c", "u", "Phim Tình Yêu Và Hận Thù Tập 4", null, 0, true));
        assertFalse(SeriesScanPlan.needMoreWide(r, cur, t, 3, true));
    }

    // ---------- kênh ----------

    @Test
    public void sameChannelIgnoresCaseAndAccents() {
        assertTrue(SeriesScanPlan.sameChannel("Kênh Phim A", "kenh phim a"));
        assertFalse(SeriesScanPlan.sameChannel("Kênh Phim A", "Kênh Phim B"));
        assertFalse(SeriesScanPlan.sameChannel("", ""));
        assertFalse(SeriesScanPlan.sameChannel(null, "x"));
    }

    @Test
    public void channelFirstIsStableAndKeepsUnknown() {
        List<FbExtractor.RelatedItem> r = list(it("1", "a", "Khác", 0), it("2", "b", "", 0),
                it("3", "c", "Kênh A", 0), it("4", "d", "Khác", 0), it("5", "e", "kênh a", 0));
        List<FbExtractor.RelatedItem> out = SeriesScanPlan.channelFirst(r, "Kênh A");
        assertEquals("3", out.get(0).id);
        assertEquals("5", out.get(1).id);
        assertEquals("1", out.get(2).id);
        assertEquals("2", out.get(3).id);
        assertEquals("4", out.get(4).id);
        assertEquals(r, SeriesScanPlan.channelFirst(r, ""));
    }

    @Test
    public void anyChannelKnown() {
        assertFalse(SeriesScanPlan.anyChannelKnown(list(it("1", "a", "", 0), it("2", "b", null, 0))));
        assertTrue(SeriesScanPlan.anyChannelKnown(list(it("1", "a", "", 0), it("2", "b", "K", 0))));
    }

    // ---------- bộ lọc ----------

    @Test
    public void filterSameChannelKeepsUnknownChannel() {
        List<FbExtractor.RelatedItem> r = list(it("1", "a", "Khác", 0), it("2", "b", "", 0), it("3", "c", "Kênh A", 0));
        List<FbExtractor.RelatedItem> out = SeriesScanPlan.filter(r, "Kênh A", 0, true, false);
        assertEquals(2, out.size());
        assertEquals("2", out.get(0).id);
        assertEquals("3", out.get(1).id);
        // không biết kênh đang xem thì không lọc được
        assertEquals(3, SeriesScanPlan.filter(r, "", 0, true, false).size());
    }

    @Test
    public void hideShortUsesCurrentDurationOrFallback() {
        long min = 60000L;
        List<FbExtractor.RelatedItem> r = list(it("1", "a", "", 5 * min), it("2", "b", "", 40 * min),
                it("3", "c", "", 0));
        List<FbExtractor.RelatedItem> out = SeriesScanPlan.filter(r, "", 90 * min, false, true);
        assertEquals(2, out.size()); // 5 phút < 35% của 90 phút bị ẩn, chưa biết thời lượng thì giữ
        assertEquals("2", out.get(0).id);
        r.add(it("4", "d", "", 2 * min));
        out = SeriesScanPlan.filter(r, "", 0, false, true);
        assertEquals(3, out.size()); // không biết thời lượng đang xem: dưới 3 phút mới ẩn
        assertTrue(SeriesScanPlan.isTooShort(2 * min, 0));
        assertFalse(SeriesScanPlan.isTooShort(0, 90 * min));
    }

    @Test
    public void hideShortKeepsEpisodes() {
        FbExtractor.RelatedItem ep = new FbExtractor.RelatedItem("1", "u", "Phim X Tập 3", null, 60000L, true);
        FbExtractor.RelatedItem prev = new FbExtractor.RelatedItem("2", "u", "Phim X Tập 1", null, 60000L, false, true);
        List<FbExtractor.RelatedItem> out = SeriesScanPlan.filter(list(ep, prev, it("3", "t", "", 60000L)), "",
                3600000L, false, true);
        assertEquals(2, out.size());
    }

    // ---------- tập thiếu ----------

    @Test
    public void missingEpisodesBetweenKnown() {
        List<FbExtractor.RelatedItem> r = list(
                it("1", "Phim Tình Yêu Và Hận Thù Tập 2", "", 0),
                it("2", "Phim Tình Yêu Và Hận Thù Tập 7", "", 0),
                it("3", "Phim Tình Yêu Và Hận Thù Tập 8", "", 0),
                it("4", "Phim Khác Hẳn Tập 20", "", 0));
        List<Integer> m = SeriesScanPlan.missingEpisodes(r, CUR, 8);
        assertEquals(Arrays.asList(3, 4, 6), m);
        assertEquals("tập 3, 4, 6", SeriesScanPlan.missingLabel(m));
        assertEquals(Arrays.asList(3, 4), SeriesScanPlan.missingEpisodes(r, CUR, 2));
    }

    @Test
    public void missingEpisodesNoneWhenContiguousOrNoNumber() {
        List<FbExtractor.RelatedItem> r = list(it("1", "Phim Tình Yêu Và Hận Thù Tập 6", "", 0));
        assertTrue(SeriesScanPlan.missingEpisodes(r, CUR, 8).isEmpty());
        assertTrue(SeriesScanPlan.missingEpisodes(r, "Phim Tình Yêu Và Hận Thù Full", 8).isEmpty());
    }

    @Test
    public void missingLabelFormats() {
        assertEquals("tập 5", SeriesScanPlan.missingLabel(Arrays.asList(5)));
        assertEquals("tập 5–8", SeriesScanPlan.missingLabel(Arrays.asList(5, 6, 7, 8)));
        assertEquals("tập 5, 6", SeriesScanPlan.missingLabel(Arrays.asList(5, 6)));
        assertEquals("", SeriesScanPlan.missingLabel(new ArrayList<Integer>()));
    }

    @Test
    public void coversEpisodeChecksSeriesAndRange() {
        assertTrue(SeriesScanPlan.coversEpisode(CUR, "Phim Tình Yêu Và Hận Thù Tập 3", 3));
        assertTrue(SeriesScanPlan.coversEpisode(CUR, "Phim Tình Yêu Và Hận Thù Tập 1 - 4", 3));
        assertFalse(SeriesScanPlan.coversEpisode(CUR, "Phim Tình Yêu Và Hận Thù Tập 4", 3));
        assertFalse(SeriesScanPlan.coversEpisode(CUR, "Phim Hoàn Toàn Khác Tập 3", 3));
        assertFalse(SeriesScanPlan.coversEpisode(CUR, null, 3));
    }

    // ---------- danh sách phát ----------

    @Test
    public void pickPlaylistPrefersSameChannelThenSize() {
        List<SeriesScanPlan.PlaylistRef> refs = new ArrayList<SeriesScanPlan.PlaylistRef>();
        refs.add(new SeriesScanPlan.PlaylistRef("PLother000001", "Phim Tình Yêu Và Hận Thù", "Kênh B", 60));
        refs.add(new SeriesScanPlan.PlaylistRef("PLmine0000001", "Phim Tình Yêu Và Hận Thù (Full)", "Kênh A", 30));
        refs.add(new SeriesScanPlan.PlaylistRef("PLnoise000001", "Nhạc chill cuối tuần", "Kênh A", 99));
        SeriesScanPlan.PlaylistRef pick = SeriesScanPlan.pickPlaylist(refs, CUR, "Kênh A");
        assertNotNull(pick);
        assertEquals("PLmine0000001", pick.id);
        // không biết kênh: lấy danh sách nhiều video hơn
        assertEquals("PLother000001", SeriesScanPlan.pickPlaylist(refs, CUR, "").id);
    }

    @Test
    public void pickPlaylistNullWhenNothingMatches() {
        List<SeriesScanPlan.PlaylistRef> refs = new ArrayList<SeriesScanPlan.PlaylistRef>();
        refs.add(new SeriesScanPlan.PlaylistRef("PLnoise000001", "Nhạc chill cuối tuần", "Kênh A", 99));
        assertNull(SeriesScanPlan.pickPlaylist(refs, CUR, "Kênh A"));
        assertNull(SeriesScanPlan.pickPlaylist(null, CUR, "Kênh A"));
    }

    @Test
    public void playlistLooksRightNeedsCurrentVideoOrMostSameSeries() {
        List<FbExtractor.RelatedItem> r = list(
                it("a", "Phim Tình Yêu Và Hận Thù Tập 1", "", 0),
                it("b", "Phim Tình Yêu Và Hận Thù Tập 2", "", 0),
                it("c", "Nhạc không liên quan", "", 0));
        assertTrue(SeriesScanPlan.playlistLooksRight("zzz", CUR, r));
        assertTrue(SeriesScanPlan.playlistLooksRight("c", CUR, list(it("c", "Gì đó", "", 0))));
        assertFalse(SeriesScanPlan.playlistLooksRight("zzz", CUR,
                list(it("a", "Phim Tình Yêu Và Hận Thù Tập 1", "", 0), it("c", "Nhạc A", "", 0), it("d", "Nhạc B", "", 0))));
        assertFalse(SeriesScanPlan.playlistLooksRight("zzz", CUR, new ArrayList<FbExtractor.RelatedItem>()));
    }

    @Test
    public void playlistIdFromUrlOnlyRealPlaylists() {
        assertEquals("PLabcdefghij123", SeriesScanPlan.playlistIdFromUrl(
                "https://www.youtube.com/watch?v=abcdefghijk&list=PLabcdefghij123&index=2"));
        assertNull(SeriesScanPlan.playlistIdFromUrl("https://www.youtube.com/watch?v=abcdefghijk&list=RDabcdefghijk"));
        assertNull(SeriesScanPlan.playlistIdFromUrl("https://youtu.be/abcdefghijk"));
        assertNull(SeriesScanPlan.playlistIdFromUrl(null));
    }
}
