package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/** Chọn tập kế tiếp, báo thiếu tập/tập cuối và các câu tìm kiếm của quét tập. */
public class SeriesScanTest {

    private static FbExtractor.RelatedItem item(String id, String title) {
        return new FbExtractor.RelatedItem(id, "https://x/" + id, title, null, 0, false);
    }

    private static FbExtractor.RelatedItem next(String id, String title) {
        return new FbExtractor.RelatedItem(id, "https://x/" + id, title, null, 0, true);
    }

    private static List<FbExtractor.RelatedItem> arrange(String curTitle, String... titles) {
        List<FbExtractor.RelatedItem> found = new ArrayList<FbExtractor.RelatedItem>();
        for (int i = 0; i < titles.length; i++) found.add(item("v" + i, titles[i]));
        return SeriesMemory.arrange(found, null, "cur", curTitle);
    }

    // ---------- isNextOf ----------

    @Test
    public void isNextOfUsesSeasonRangeAndStrongKeywords() {
        assertTrue(FbExtractor.isNextOf("Phim Hay Tập 5", "Phim Hay Tập 6"));
        assertTrue(FbExtractor.isNextOf("Phim Hay Tập 5", "Phim Hay Tập 7"));
        assertFalse(FbExtractor.isNextOf("Phim Hay Tập 5", "Phim Hay Tập 4"));
        assertFalse(FbExtractor.isNextOf("Phim Hay Tập 5", "Phim Khác Hoàn Toàn Tập 6"));
        // khoảng tập: tập sau là khoảng bắt đầu sau tập cuối của khoảng
        assertTrue(FbExtractor.isNextOf("《Tập 1 - 30》 Bế Quan Mười Vạn Năm", "《Tập 31 - 60》 Bế Quan Mười Vạn Năm"));
        assertFalse(FbExtractor.isNextOf("《Tập 1 - 30》 Bế Quan Mười Vạn Năm", "Bế Quan Mười Vạn Năm Tập 20"));
        // mùa
        assertTrue(FbExtractor.isNextOf("Phim Hay Mùa 1 Tập 30", "Phim Hay Mùa 2 Tập 1"));
        assertFalse(FbExtractor.isNextOf("Phim Hay Mùa 2 Tập 3", "Phim Hay Mùa 1 Tập 9"));
        // tiêu đề ứng viên bị cắt "…" vẫn nhận ra cùng phim
        assertTrue(FbExtractor.isNextOf("Bế Quan Mười Vạn Năm Xuất Quan Lại Bị Tà Thần Truy Sát Tập 1",
                "Bế Quan Mười Vạn Năm Xuất Quan Lại Bị Tà… Tập 2"));
    }

    @Test
    public void isNextOfMatchesSameShowByKeywordsWhenNameIsNotContained() {
        // tên gốc không nằm nguyên văn trong tiêu đề kia nhưng gần như cùng bộ từ khóa
        String cur = "Thiên Kim Thật Phát Điên Cả Kinh Thành Run Sợ Tập 3";
        String cand = "Cả Kinh Thành Run Sợ Thiên Kim Thật Phát Điên | Tập 4";
        assertTrue(FbExtractor.isNextOf(cur, cand));
    }

    @Test
    public void isNextOfFinalWithoutNumber() {
        assertTrue(FbExtractor.isNextOf("Phim Hay Tập 5", "Phim Hay Tập cuối"));
    }

    @Test
    public void truncatedCandidateStillSameSeries() {
        String base = FbExtractor.extractBaseSeriesTitle("Bế Quan Mười Vạn Năm Xuất Quan Lại Bị Tà Thần Truy Sát Tập 1");
        assertTrue(FbExtractor.isSameSeries(base, "Bế Quan Mười Vạn Năm Xuất Quan Lại Bị Tà…"));
        // không bị cắt "…" thì phải chứa nguyên tên gốc như trước
        assertFalse(FbExtractor.isSameSeries(base, "Bế Quan Mười Vạn Năm Xuất Quan Lại Bị Tà"));
        // cắt quá ngắn: không đủ chắc chắn
        assertFalse(FbExtractor.isSameSeries(base, "Bế Quan…"));
    }

    // ---------- sắp xếp và chọn tập tiếp ----------

    @Test
    public void arrangeKeepsSeasonsAndRangesInOrder() {
        List<FbExtractor.RelatedItem> out = arrange("Phim Hay Mùa 1 Tập 30",
                "Phim Hay Mùa 2 Tập 2", "Phim Hay Mùa 2 Tập 1", "Phim Hay Mùa 1 Tập 29", "Phim Hay Mùa 1 Tập 31");
        assertEquals("Phim Hay Mùa 1 Tập 31", out.get(0).title);
        assertEquals("Phim Hay Mùa 2 Tập 1", out.get(1).title);
        assertEquals("Phim Hay Mùa 2 Tập 2", out.get(2).title);
        assertTrue(out.get(0).isNextPart && out.get(1).isNextPart && out.get(2).isNextPart);
        assertEquals("Phim Hay Mùa 1 Tập 29", out.get(3).title);
        assertTrue(out.get(3).isPrevPart);
    }

    @Test
    public void arrangeWithRangeCurrent() {
        List<FbExtractor.RelatedItem> out = arrange("《Tập 1 - 30》 Bế Quan Mười Vạn Năm Xuất Quan",
                "《Tập 61 - 90》 Bế Quan Mười Vạn Năm Xuất Quan", "《Tập 31 - 60》 Bế Quan Mười Vạn Năm Xuất Quan");
        assertEquals(2, out.size());
        assertTrue(out.get(0).title.contains("31 - 60"));
        assertTrue(out.get(1).title.contains("61 - 90"));
        assertTrue(out.get(0).isNextPart);
    }

    @Test
    public void seasonsOfSameEpisodeNumberAreNotDuplicates() {
        List<FbExtractor.RelatedItem> out = arrange("Phim Hay Mùa 1 Tập 5",
                "Phim Hay Mùa 1 Tập 6", "Phim Hay Mùa 2 Tập 6");
        assertEquals(2, out.size());
    }

    @Test
    public void planNextPrefersExactNextEpisode() {
        List<FbExtractor.RelatedItem> list = arrange("Phim Hay Tập 5", "Phim Hay Tập 7", "Phim Hay Tập 6", "Khác Hẳn");
        SeriesMemory.NextPlan plan = SeriesMemory.planNext(list, "cur", "Phim Hay Tập 5");
        assertEquals("Phim Hay Tập 6", plan.item.title);
        assertFalse(plan.hasGap());
        assertFalse(plan.finalEpisode);
        assertEquals(6, plan.playingEpisode);
    }

    @Test
    public void planNextReportsMissingEpisode() {
        List<FbExtractor.RelatedItem> list = arrange("Phim Hay Tập 5", "Phim Hay Tập 7", "Phim Hay Tập 8");
        SeriesMemory.NextPlan plan = SeriesMemory.planNext(list, "cur", "Phim Hay Tập 5");
        assertEquals("Phim Hay Tập 7", plan.item.title);
        assertTrue(plan.hasGap());
        assertEquals(6, plan.missingFrom);
        assertEquals(1, plan.missingCount);
        assertEquals("tập 6", plan.missingLabel());
        assertEquals(7, plan.playingEpisode);
    }

    @Test
    public void planNextReportsMissingRange() {
        List<FbExtractor.RelatedItem> list = arrange("Phim Hay Tập 5", "Phim Hay Tập 9");
        SeriesMemory.NextPlan plan = SeriesMemory.planNext(list, "cur", "Phim Hay Tập 5");
        assertEquals(3, plan.missingCount);
        assertEquals("tập 6–8", plan.missingLabel());
    }

    @Test
    public void planNextAfterRangeHasNoGap() {
        List<FbExtractor.RelatedItem> list = arrange("《Tập 1 - 30》 Bế Quan Mười Vạn Năm Xuất Quan",
                "《Tập 31 - 60》 Bế Quan Mười Vạn Năm Xuất Quan");
        SeriesMemory.NextPlan plan = SeriesMemory.planNext(list, "cur", "《Tập 1 - 30》 Bế Quan Mười Vạn Năm Xuất Quan");
        assertNotNull(plan.item);
        assertFalse(plan.hasGap());
    }

    @Test
    public void planNextAtFinalEpisodeStopsInsteadOfPlayingUnrelated() {
        List<FbExtractor.RelatedItem> list = arrange("Phim Hay Tập 30 Tập cuối", "Video Khác Hẳn 1", "Video Khác Hẳn 2");
        SeriesMemory.NextPlan plan = SeriesMemory.planNext(list, "cur", "Phim Hay Tập 30 Tập cuối");
        assertTrue(plan.finalEpisode);
        assertNull(plan.item);
    }

    @Test
    public void planNextPlaysNextSeasonAfterFinal() {
        List<FbExtractor.RelatedItem> list = arrange("Phim Hay Mùa 1 Tập 30 Tập cuối", "Phim Hay Mùa 2 Tập 1");
        SeriesMemory.NextPlan plan = SeriesMemory.planNext(list, "cur", "Phim Hay Mùa 1 Tập 30 Tập cuối");
        assertFalse(plan.finalEpisode);
        assertEquals("Phim Hay Mùa 2 Tập 1", plan.item.title);
        assertFalse(plan.hasGap());
    }

    @Test
    public void planNextPlaysLaterEpisodeEvenIfTitleSaysFinal() {
        // danh sách có tập sau thì tin danh sách, không tin chữ "cuối" trong tiêu đề
        List<FbExtractor.RelatedItem> list = arrange("Phim Hay Tập 30 Tập cuối", "Phim Hay Tập 31");
        SeriesMemory.NextPlan plan = SeriesMemory.planNext(list, "cur", "Phim Hay Tập 30 Tập cuối");
        assertFalse(plan.finalEpisode);
        assertEquals("Phim Hay Tập 31", plan.item.title);
    }

    @Test
    public void planNextWithoutEpisodeNumberStillPicksRelated() {
        List<FbExtractor.RelatedItem> list = new ArrayList<FbExtractor.RelatedItem>();
        list.add(item("a", "Video bất kỳ"));
        SeriesMemory.NextPlan plan = SeriesMemory.planNext(list, "cur", "Video đang xem");
        assertEquals("a", plan.item.id);
        assertFalse(plan.hasGap());
        assertFalse(plan.finalEpisode);
        assertEquals("", plan.missingLabel());
    }

    @Test
    public void planNextWithNothingAvailable() {
        SeriesMemory.NextPlan plan = SeriesMemory.planNext(new ArrayList<FbExtractor.RelatedItem>(), "cur", "Phim Hay Tập 5");
        assertNull(plan.item);
        assertFalse(plan.finalEpisode);
        assertNull(SeriesMemory.planNext(null, "cur", "x").item);
    }

    // ---------- bộ nhớ có mùa ----------

    @Test
    public void memoryKeepsSeasonsApart() {
        final String[] box = new String[1];
        SeriesMemory mem = new SeriesMemory(new SeriesMemory.Storage() {
            @Override
            public String load() {
                return box[0];
            }

            @Override
            public void save(String json) {
                box[0] = json;
            }
        });
        mem.remember("fb", "a", "https://x/a", "Phim Hay Mùa 1 Tập 5", 0);
        mem.remember("fb", "b", "https://x/b", "Phim Hay Mùa 2 Tập 5", 0);
        List<SeriesMemory.Ep> eps = mem.episodes("fb", "Phim Hay Mùa 1 Tập 4");
        assertEquals(2, eps.size());
        assertEquals(1, eps.get(0).season);
        assertEquals(2, eps.get(1).season);
        // ghi lại cùng mùa cùng tập thì thay bản cũ, không nhân đôi
        mem.remember("fb", "c", "https://x/c", "Phim Hay Mùa 1 Tập 5", 0);
        assertEquals(2, mem.episodes("fb", "Phim Hay Mùa 1 Tập 4").size());
    }

    // ---------- kết quả quét ----------

    @Test
    public void needMoreUntilExactNextAndEnoughParts() {
        EpisodeTitle cur = EpisodeTitle.parse("Phim Hay Tập 5");
        List<FbExtractor.RelatedItem> list = new ArrayList<FbExtractor.RelatedItem>();
        assertTrue(FbExtractor.needMore(list, cur, 3));
        list.add(next("a", "Phim Hay Tập 7"));
        list.add(next("b", "Phim Hay Tập 8"));
        list.add(next("c", "Phim Hay Tập 9"));
        // đủ 3 phần tiếp nhưng thiếu tập 6: vẫn cần tìm
        assertTrue(FbExtractor.needMore(list, cur, 3));
        assertFalse(FbExtractor.hasExactNext(list, cur));
        list.add(next("d", "Phim Hay Tập 6"));
        assertTrue(FbExtractor.hasExactNext(list, cur));
        assertFalse(FbExtractor.needMore(list, cur, 3));
        // tiêu đề không có số tập: chỉ cần đủ số phần tiếp
        EpisodeTitle none = EpisodeTitle.parse("Video Bất Kỳ");
        assertFalse(FbExtractor.needMore(list, none, 3));
        assertTrue(FbExtractor.needMore(list, none, 6));
    }

    @Test
    public void sortScanResultsOrdersNextPartsBySeasonThenEpisode() {
        EpisodeTitle cur = EpisodeTitle.parse("Phim Hay Mùa 1 Tập 3");
        List<FbExtractor.RelatedItem> list = new ArrayList<FbExtractor.RelatedItem>();
        list.add(item("x", "Video khác"));
        list.add(next("a", "Phim Hay Mùa 2 Tập 1"));
        list.add(next("b", "Phim Hay Mùa 1 Tập 10"));
        list.add(next("c", "Phim Hay Mùa 1 Tập 4"));
        list.add(next("d", "Phim Hay Tập cuối"));
        List<FbExtractor.RelatedItem> out = FbExtractor.sortScanResults(list, cur, 15);
        assertEquals("c", out.get(0).id);
        assertEquals("b", out.get(1).id);
        assertEquals("a", out.get(2).id);
        assertEquals("d", out.get(3).id);
        assertEquals("x", out.get(4).id);
        assertEquals(2, FbExtractor.sortScanResults(list, cur, 2).size());
    }

    // ---------- câu tìm kiếm ----------

    @Test
    public void queriesInOrderForNumberedTitle() {
        List<String> q = SeriesQueries.build("Bế Quan Mười Vạn Năm, Xuất Quan Lại Bị Tà Thần Truy Sát Tập 5", false);
        assertEquals(4, q.size());
        // 1. tên phim; 2. vài từ khóa; 3. tên + tập N+1; 4. tên không dấu
        assertTrue(q.get(0).startsWith("Bế Quan Mười Vạn Năm"));
        assertFalse(q.get(0).matches(".*\\d.*"));
        String[] kw = q.get(1).split(" ");
        assertTrue(kw.length >= 3 && kw.length <= 4);
        assertTrue(q.get(2).endsWith("tập 6"));
        assertTrue(q.get(2).startsWith(q.get(0)));
        assertEquals(SeriesQueries.noAccents(q.get(0)), q.get(3));
    }

    @Test
    public void queryForRangeTitleAsksForTheNextRange() {
        assertEquals("Bế Quan Mười Vạn Năm tập 31",
                SeriesQueries.nextEpisodeQuery("《Tập 1 - 30》 Bế Quan Mười Vạn Năm"));
    }

    @Test
    public void queriesSkipNextEpisodeWhenTitleHasNoNumber() {
        List<String> q = SeriesQueries.build("Thiên Kim Thật Phát Điên, Cả Kinh Thành Run Sợ", false);
        for (String s : q) assertFalse(s, s.contains(" tập "));
        assertNull(SeriesQueries.nextEpisodeQuery("Thiên Kim Thật Phát Điên, Cả Kinh Thành Run Sợ"));
        assertNull(SeriesQueries.nextEpisodeQuery("Phim Hay Tập cuối"));
    }

    @Test
    public void queriesAreUniqueAndWithinBudget() {
        List<String> normal = SeriesQueries.build("Bế Quan Mười Vạn Năm Xuất Quan Lại Bị Tà Thần Tập 5", false);
        List<String> deep = SeriesQueries.build("Bế Quan Mười Vạn Năm Xuất Quan Lại Bị Tà Thần Tập 5", true);
        assertTrue(normal.size() <= SeriesQueries.NORMAL_CALLS);
        assertTrue(deep.size() > normal.size());
        assertTrue(deep.size() <= SeriesQueries.DEEP_CALLS + 2);
        assertTrue(deep.containsAll(normal));
        java.util.Set<String> lower = new java.util.HashSet<String>();
        for (String s : deep) assertTrue(s, lower.add(s.toLowerCase()));
        boolean hasNextPlusOne = false;
        for (String s : deep) hasNextPlusOne |= s.endsWith("tập 7");
        assertTrue(hasNextPlusOne);
    }

    @Test
    public void queriesEmptyForTooShortName() {
        assertTrue(SeriesQueries.build("Tập 5", false).isEmpty());
        assertTrue(SeriesQueries.build(null, true).isEmpty());
    }

    @Test
    public void queriesNoAccentsAddedOnlyWhenDifferent() {
        List<String> q = SeriesQueries.build("Phim Hay Nhat Tap 5", false);
        // tên đã không có dấu: không thêm bản không dấu trùng nội dung
        java.util.Set<String> lower = new java.util.HashSet<String>();
        for (String s : q) assertTrue(s, lower.add(s.toLowerCase()));
    }

    @Test
    public void seasonedTitleAddsSeasonQueryOnlyInDeepScan() {
        String t = "Phim Hay Mùa 2 Tập 5";
        boolean normalHas = false;
        for (String s : SeriesQueries.build(t, false)) normalHas |= s.contains("mùa 2");
        boolean deepHas = false;
        for (String s : SeriesQueries.build(t, true)) deepHas |= s.contains("mùa 2");
        assertFalse(normalHas);
        assertTrue(deepHas);
    }

    @Test
    public void keywordQueryDropsGenericWordsAndKeepsOrder() {
        String k = SeriesQueries.keywordQuery("Phim Hay Nhất Bế Quan Mười Vạn Năm Xuất Quan");
        assertNotNull(k);
        assertFalse(k.toLowerCase().contains("phim"));
        assertFalse(k.toLowerCase().contains("hay"));
        String base = "Phim Hay Nhất Bế Quan Mười Vạn Năm Xuất Quan";
        String[] picked = k.split(" ");
        assertTrue(picked.length >= 3 && picked.length <= 4);
        int from = 0;
        for (String w : picked) {
            int at = base.indexOf(w, from);
            assertTrue(w, at >= from); // đúng thứ tự xuất hiện trong tên gốc
            from = at + w.length();
        }
        // ít hơn 3 từ đặc trưng: không tạo câu riêng
        assertNull(SeriesQueries.keywordQuery("Phim Hay Nhất"));
        assertNull(SeriesQueries.keywordQuery(null));
    }
}
