package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class RelatedFilterTest {
    private static final String VI = "Phần 1-2 | Bị Hủy Hôn Vì Xem Là Kẻ Phế Vật, Ta Một Quyền Liền Trấn Áp Kiếm Hoàng";
    private static final String AR = "\uD83D\uDECD\uFE0F بيع جميع ملابس الصبايا بالجملة موديلات فقط \uD83C\uDDF9\uD83C\uDDF7 شحن من تركيا";
    private static final long FIVE_HOURS = 5L * 3600 * 1000;

    @Test
    public void detectsScripts() {
        assertEquals(RelatedFilter.LATIN, RelatedFilter.script(VI));
        assertEquals(RelatedFilter.ARABIC, RelatedFilter.script(AR));
        assertEquals(RelatedFilter.CYRILLIC, RelatedFilter.script("Привет мир"));
        assertEquals(RelatedFilter.CJK, RelatedFilter.script("我的世界 第一集"));
        assertEquals(RelatedFilter.CJK, RelatedFilter.script("ありがとう"));
        assertEquals(RelatedFilter.HANGUL, RelatedFilter.script("안녕하세요"));
        assertEquals(RelatedFilter.THAI, RelatedFilter.script("สวัสดีครับ"));
        assertEquals(RelatedFilter.UNKNOWN, RelatedFilter.script("1234 !!!"));
        assertEquals(RelatedFilter.UNKNOWN, RelatedFilter.script(null));
    }

    @Test
    public void mostLettersWin() {
        assertEquals(RelatedFilter.LATIN, RelatedFilter.script("Review phim hay nhất 2026 (سلسلة)"));
    }

    @Test
    public void dropsOtherScript() {
        assertFalse(RelatedFilter.keep(VI, FIVE_HOURS, AR, 0));
        assertFalse(RelatedFilter.keep(VI, 0, AR, 3600000));
        assertTrue(RelatedFilter.keep(VI, 0, "Tiểu Hồ Review phim khác", 3600000));
    }

    @Test
    public void unknownScriptIsKept() {
        assertTrue(RelatedFilter.keep(VI, 0, "12345", 0));
        assertTrue(RelatedFilter.keep("2026", 0, AR, 0));
        assertTrue(RelatedFilter.keep(null, 0, AR, 0));
    }

    @Test
    public void dropsTooShortOnlyForLongVideos() {
        assertFalse(RelatedFilter.keep(VI, FIVE_HOURS, "Cắt clip hài", 14000));
        assertFalse(RelatedFilter.keep(VI, RelatedFilter.LONG_VIDEO_MS, "Cắt clip hài", RelatedFilter.MIN_RELATED_MS - 1));
        assertTrue(RelatedFilter.keep(VI, FIVE_HOURS, "Cắt clip hài", RelatedFilter.MIN_RELATED_MS));
        assertTrue(RelatedFilter.keep(VI, RelatedFilter.LONG_VIDEO_MS - 1, "Cắt clip hài", 14000));
        assertTrue(RelatedFilter.keep(VI, FIVE_HOURS, "Cắt clip hài", 0)); // chưa biết độ dài thì giữ
    }

    @Test
    public void arrangeDropsOffTopicButKeepsEpisodesAndReasonableOthers() {
        List<FbExtractor.RelatedItem> found = new ArrayList<FbExtractor.RelatedItem>(Arrays.asList(
                new FbExtractor.RelatedItem("a1", "https://x/a1", AR, null, 14000, false),
                new FbExtractor.RelatedItem("a2", "https://x/a2", AR, null, 18000, false),
                new FbExtractor.RelatedItem("n3", "https://x/n3", "Phần 3-4 | Bị Hủy Hôn Vì Xem Là Kẻ Phế Vật, Ta Một Quyền Liền Trấn Áp Kiếm Hoàng", null, 0, true),
                new FbExtractor.RelatedItem("o1", "https://x/o1", "Review phim tiên hiệp hay nhất", null, 3600000, false)));
        List<FbExtractor.RelatedItem> out = SeriesMemory.arrange(found, null, "cur", VI, FIVE_HOURS);
        List<String> ids = new ArrayList<String>();
        for (FbExtractor.RelatedItem it : out) ids.add(it.id);
        assertEquals(Arrays.asList("n3", "o1"), ids);
    }

    @Test
    public void arrangeWithoutDurationStillDropsOtherScript() {
        List<FbExtractor.RelatedItem> found = new ArrayList<FbExtractor.RelatedItem>(Arrays.asList(
                new FbExtractor.RelatedItem("a1", "https://x/a1", AR, null, 14000, false),
                new FbExtractor.RelatedItem("o1", "https://x/o1", "Review phim tiên hiệp hay nhất", null, 20000, false)));
        List<FbExtractor.RelatedItem> out = SeriesMemory.arrange(found, null, "cur", VI);
        assertEquals(1, out.size());
        assertEquals("o1", out.get(0).id);
    }
}
