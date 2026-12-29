package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

/** Đọc kết quả tìm danh sách phát và các video trong danh sách phát (dữ liệu giả theo cấu trúc YouTube). */
public class YtPlaylistTest {

    private static final String SEARCH = "{\"contents\":{\"sectionListRenderer\":{\"contents\":[{\"itemSectionRenderer\":{\"contents\":["
            + "{\"playlistRenderer\":{\"playlistId\":\"PLaaaaaaaaaaaa\",\"title\":{\"simpleText\":\"Phim Hay Full\"},"
            + "\"videoCount\":\"1.234\",\"shortBylineText\":{\"runs\":[{\"text\":\"Kênh A\"}]}}},"
            + "{\"playlistRenderer\":{\"playlistId\":\"PLbbbbbbbbbbbb\",\"title\":{\"runs\":[{\"text\":\"Phim \"},{\"text\":\"Khác\"}]},"
            + "\"videoCountText\":{\"runs\":[{\"text\":\"45\"},{\"text\":\" video\"}]},\"longBylineText\":{\"runs\":[{\"text\":\"Kênh B\"}]}}},"
            + "{\"lockupViewModel\":{\"contentType\":\"LOCKUP_CONTENT_TYPE_PLAYLIST\",\"contentId\":\"PLcccccccccccc\","
            + "\"metadata\":{\"lockupMetadataViewModel\":{\"title\":{\"content\":\"Phim Mới\"},"
            + "\"metadata\":{\"contentMetadataViewModel\":{\"metadataRows\":[{\"metadataParts\":[{\"text\":{\"content\":\"Kênh C\"}}]},"
            + "{\"metadataParts\":[{\"text\":{\"content\":\"12 video\"}}]}]}}}}}},"
            + "{\"lockupViewModel\":{\"contentType\":\"LOCKUP_CONTENT_TYPE_VIDEO\",\"contentId\":\"abcdefghijk\"}}"
            + "]}}]}}}";

    @Test
    public void parsesPlaylistRenderersAndLockups() {
        List<SeriesScanPlan.PlaylistRef> refs = YtExtractor.parsePlaylistRefs(SEARCH);
        assertTrue(refs.size() >= 2);
        SeriesScanPlan.PlaylistRef a = refs.get(0);
        assertEquals("PLaaaaaaaaaaaa", a.id);
        assertEquals("Phim Hay Full", a.title);
        assertEquals("Kênh A", a.channel);
        assertEquals(1234, a.count);
        SeriesScanPlan.PlaylistRef b = refs.get(1);
        assertEquals("PLbbbbbbbbbbbb", b.id);
        assertEquals("Kênh B", b.channel);
        assertEquals(45, b.count);
        boolean lockup = false;
        for (SeriesScanPlan.PlaylistRef r : refs) if (r.id.equals("PLcccccccccccc")) lockup = true;
        assertTrue(lockup);
        for (SeriesScanPlan.PlaylistRef r : refs) assertTrue(!r.id.equals("abcdefghijk"));
    }

    @Test
    public void badJsonGivesEmpty() {
        assertTrue(YtExtractor.parsePlaylistRefs("không phải json").isEmpty());
        assertTrue(YtExtractor.parsePlaylistVideos("{").items.isEmpty());
    }

    private static final String BROWSE = "{\"contents\":{\"twoColumnBrowseResultsRenderer\":{\"tabs\":[{\"tabRenderer\":{\"content\":{"
            + "\"sectionListRenderer\":{\"contents\":[{\"itemSectionRenderer\":{\"contents\":[{\"playlistVideoListRenderer\":{\"contents\":["
            + "{\"playlistVideoRenderer\":{\"videoId\":\"aaaaaaaaaa1\",\"title\":{\"runs\":[{\"text\":\"Phim Hay Tập 1\"}]},"
            + "\"lengthText\":{\"simpleText\":\"45:10\"},\"shortBylineText\":{\"runs\":[{\"text\":\"Kênh A\"}]}}},"
            + "{\"playlistVideoRenderer\":{\"videoId\":\"aaaaaaaaaa2\",\"title\":{\"simpleText\":\"Phim Hay Tập 2\"},"
            + "\"lengthText\":{\"simpleText\":\"1:02:03\"},\"shortBylineText\":{\"runs\":[{\"text\":\"Kênh A\"}]}}},"
            + "{\"playlistVideoRenderer\":{\"videoId\":\"aaaaaaaaaa2\",\"title\":{\"simpleText\":\"trùng\"}}},"
            + "{\"playlistVideoRenderer\":{\"videoId\":\"short\",\"title\":{\"simpleText\":\"mã sai\"}}},"
            + "{\"continuationItemRenderer\":{\"continuationEndpoint\":{\"continuationCommand\":{\"token\":\"TOKEN123\"}}}}"
            + "]}}]}}]}}}}]}}}";

    @Test
    public void parsesPlaylistVideosAndContinuation() {
        YtExtractor.SearchPage page = YtExtractor.parsePlaylistVideos(BROWSE);
        assertEquals(2, page.items.size());
        YtExtractor.SearchItem first = page.items.get(0);
        assertEquals("aaaaaaaaaa1", first.id);
        assertEquals("Phim Hay Tập 1", first.title);
        assertEquals("Kênh A", first.channel);
        assertEquals((45 * 60 + 10) * 1000L, first.durationMs);
        assertEquals((3600 + 2 * 60 + 3) * 1000L, page.items.get(1).durationMs);
        assertEquals("TOKEN123", page.continuation);
    }

    @Test
    public void parsesNextPageOfPlaylist() {
        String more = "{\"onResponseReceivedActions\":[{\"appendContinuationItemsAction\":{\"continuationItems\":["
                + "{\"playlistVideoRenderer\":{\"videoId\":\"aaaaaaaaaa3\",\"title\":{\"simpleText\":\"Phim Hay Tập 3\"}}}]}}]}";
        YtExtractor.SearchPage page = YtExtractor.parsePlaylistVideos(more);
        assertEquals(1, page.items.size());
        assertNull(page.continuation);
    }

    @Test
    public void parsesPlaylistPanelFromNextResponse() {
        String next = "{\"contents\":{\"playlist\":{\"playlist\":{\"contents\":[{\"playlistPanelVideoRenderer\":{"
                + "\"videoId\":\"bbbbbbbbbb1\",\"title\":{\"simpleText\":\"Phim Hay Tập 4\"},"
                + "\"lengthText\":{\"simpleText\":\"40:00\"},\"longBylineText\":{\"runs\":[{\"text\":\"Kênh A\"}]}}}]}}}}";
        YtExtractor.SearchPage page = YtExtractor.parsePlaylistVideos(next);
        assertEquals(1, page.items.size());
        assertEquals("Kênh A", page.items.get(0).channel);
    }
}
