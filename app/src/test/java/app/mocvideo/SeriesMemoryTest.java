package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class SeriesMemoryTest {

    static final class Mem implements SeriesMemory.Storage {
        String json;

        public String load() {
            return json;
        }

        public void save(String j) {
            json = j;
        }
    }

    private static FbExtractor.RelatedItem item(String id, String title, boolean next) {
        return new FbExtractor.RelatedItem(id, "https://www.youtube.com/watch?v=" + id, title, null, 0, next);
    }

    private static List<String> ids(List<FbExtractor.RelatedItem> list) {
        List<String> out = new ArrayList<String>();
        for (FbExtractor.RelatedItem it : list) out.add(it.id);
        return out;
    }

    // ---------- Sửa lỗi: tập trước không được tính là phần tiếp ----------

    @Test
    public void earlierEpisodeIsNotNextPart() {
        String base = FbExtractor.extractBaseSeriesTitle("Phim Hay Tập 3");
        assertFalse(FbExtractor.isLikelyNextPart(base, 3, "Phim Hay Tập 1"));
        assertFalse(FbExtractor.isLikelyNextPart(base, 3, "Phim Hay Tập 3"));
        assertTrue(FbExtractor.isLikelyNextPart(base, 3, "Phim Hay Tập 4"));
        assertTrue(FbExtractor.isLikelyNextPart(base, 3, "Phim Hay Tập 9"));
    }

    @Test
    public void unrelatedTitleIsNeverNextPart() {
        String base = FbExtractor.extractBaseSeriesTitle("Phim Hay Tập 3");
        assertFalse(FbExtractor.isLikelyNextPart(base, 3, "Nhạc thiếu nhi tập 4"));
    }

    @Test
    public void unnumberedSeriesStillWorks() {
        String base = FbExtractor.extractBaseSeriesTitle("Phim Hay");
        assertTrue(FbExtractor.isLikelyNextPart(base, -1, "Phim Hay tập 2"));
        assertTrue(FbExtractor.isLikelyNextPart(base, -1, "Phim Hay"));
        String base3 = FbExtractor.extractBaseSeriesTitle("Phim Hay Tập 3");
        assertTrue(FbExtractor.isLikelyNextPart(base3, 3, "Phim Hay full trọn bộ"));
        assertFalse(FbExtractor.isLikelyNextPart(base3, 3, "Phim Hay bản review"));
    }

    // ---------- Số tập đứng đầu tiêu đề ("P3 Tên phim ...") ----------

    private static final String P3 = "P3 Bộ này xem phải nói là đã luôn😄 hài quặn ruột luôn á các SẾP like follow #xemgihomnay";
    private static final String P4 = "P4 Bộ này xem phải nói là đã luôn 😄 hài quặn ruột luôn á các SẾP like follow #xemgihomnay";

    @Test
    public void prefixPartNumberGivesSeriesName() {
        String base = FbExtractor.extractBaseSeriesTitle(P3);
        assertTrue(base, base.length() >= 20);
        assertFalse(base, base.startsWith("P3"));
        assertEquals(3, FbExtractor.extractPartNumber(P3));
        assertEquals(4, FbExtractor.extractPartNumber(P4));
    }

    @Test
    public void prefixNumberedNextEpisodeIsNextPart() {
        String base = FbExtractor.extractBaseSeriesTitle(P3);
        assertTrue(FbExtractor.isLikelyNextPart(base, 3, P4));
        assertFalse(FbExtractor.isLikelyNextPart(base, 4, P3));
        assertFalse(FbExtractor.isLikelyNextPart(base, 3,
                "Phim Mới Siêu Hài hước P4: Cuộc sống của Sư muội Pin – Em Bé được cưng chiều"));
        assertFalse(FbExtractor.isLikelyNextPart(base, 3,
                "Review Phim hay : Vua và hoàng hậu núi Cương Thành😘#xemgihomnay #Phim"));
    }

    @Test
    public void prefixNumberedSeriesAppearsAsNextInList() {
        List<FbExtractor.RelatedItem> found = new ArrayList<FbExtractor.RelatedItem>();
        found.add(item("rv", "Review Phim hay : Vua và hoàng hậu núi Cương Thành😘#xemgihomnay #Phim", false));
        found.add(item("o6", "Phim Mới Siêu Hài hước P6: Cuộc sống của Sư muội Pin – Em Bé được cưng chiều", false));
        found.add(item("p4", P4, false)); // nguồn cũ gắn cờ sai
        List<FbExtractor.RelatedItem> list = SeriesMemory.arrange(found, null, "p3", P3);
        assertEquals("p4", list.get(0).id);
        assertTrue(list.get(0).isNextPart);
        assertFalse(list.get(1).isNextPart);
        assertEquals("p4", SeriesMemory.pickNext(list, "p3").id);
    }

    @Test
    public void dashesAndBracketsInPrefixTitleStillMatch() {
        String t3 = "P3 - Phim Hay (Thuyết Minh) | Chuyện Xưa";
        String t4 = "P4: Phim Hay (Thuyết Minh) | Chuyện Xưa";
        String base = FbExtractor.extractBaseSeriesTitle(t3);
        assertTrue(base, base.startsWith("Phim Hay"));
        assertTrue(FbExtractor.isLikelyNextPart(base, 3, t4));
    }

    @Test
    public void suffixNumberingStillWorks() {
        assertEquals("Phim Hay", FbExtractor.extractBaseSeriesTitle("Phim Hay Tập 3 | Thuyết minh"));
        assertEquals("Phim Hay", FbExtractor.extractBaseSeriesTitle("Phim Hay - Phần 2 #phim"));
        assertEquals("Phim Hay", FbExtractor.extractBaseSeriesTitle("Phim Hay Episode 7"));
        assertEquals(7, FbExtractor.extractPartNumber("Phim Hay Episode 7"));
        assertEquals("Phim Hay", FbExtractor.extractBaseSeriesTitle("Phim Hay P12"));
    }

    @Test
    public void seriesKeyMatchesAcrossPrefixEpisodes() {
        assertEquals(SeriesMemory.keyOf("yt", P3), SeriesMemory.keyOf("yt", P4));
    }

    @Test
    public void prefixEpisodesRememberedAcrossTitles() {
        SeriesMemory m = new SeriesMemory(new Mem());
        List<FbExtractor.RelatedItem> foundOnP3 = new ArrayList<FbExtractor.RelatedItem>();
        foundOnP3.add(item("p4", P4, true));
        foundOnP3.add(item("p5", P4.replace("P4", "P5"), true));
        m.remember("yt", "p3", "https://y/p3", P3, 0);
        m.rememberFound("yt", P3, foundOnP3);

        // Sang P4: lần tìm này không còn thấy P5, nhưng P3 và P5 đã nhớ
        List<FbExtractor.RelatedItem> foundOnP4 = new ArrayList<FbExtractor.RelatedItem>();
        foundOnP4.add(item("x", "Video lạ", false));
        List<FbExtractor.RelatedItem> list = SeriesMemory.arrange(foundOnP4,
                m.episodes("yt", P4), "p4", P4);
        assertEquals("[p5, p3, x]", ids(list).toString());
        assertTrue(list.get(0).isNextPart);
        assertTrue(list.get(1).isPrevPart);
    }

    @Test
    public void rememberedEpisodesOfOtherSeriesAreIgnored() {
        List<SeriesMemory.Ep> other = new ArrayList<SeriesMemory.Ep>();
        other.add(new SeriesMemory.Ep("z9", "https://y/z9", "P9 Một bộ phim khác hoàn toàn nhưng cùng khóa", 0, 9));
        List<FbExtractor.RelatedItem> list = SeriesMemory.arrange(new ArrayList<FbExtractor.RelatedItem>(), other, "p3", P3);
        assertTrue(list.isEmpty());
    }

    // ---------- Khóa series ----------

    @Test
    public void keyIgnoresEpisodeAccentsAndCase() {
        String a = SeriesMemory.keyOf("yt", "Đại Chiến Cổ Tích Tập 1");
        String b = SeriesMemory.keyOf("yt", "ĐẠI CHIẾN CỔ TÍCH - tập 12 | HD");
        assertNotNull(a);
        assertEquals(a, b);
        assertFalse(a.equals(SeriesMemory.keyOf("fb", "Đại Chiến Cổ Tích Tập 1")));
        assertNull(SeriesMemory.keyOf("yt", "Tập 1"));
    }

    // ---------- Bộ nhớ ----------

    @Test
    public void remembersWatchedEpisodesSortedByPart() {
        SeriesMemory m = new SeriesMemory(new Mem());
        m.remember("yt", "b", "https://y/b", "Phim Hay Tập 2", 1000);
        m.remember("yt", "a", "https://y/a", "Phim Hay Tập 1", 2000);
        m.remember("yt", "c", "https://y/c", "Phim Hay Tập 10", 3000);
        List<SeriesMemory.Ep> eps = m.episodes("yt", "Phim hay tập 5");
        assertEquals(3, eps.size());
        assertEquals("a", eps.get(0).id);
        assertEquals("b", eps.get(1).id);
        assertEquals("c", eps.get(2).id);
        assertEquals(3000, eps.get(2).durationMs);
        assertTrue(m.episodes("fb", "Phim Hay Tập 5").isEmpty());
        assertTrue(m.episodes("yt", "Chuyện khác Tập 5").isEmpty());
    }

    @Test
    public void ignoresVideosWithoutEpisodeNumber() {
        Mem mem = new Mem();
        SeriesMemory m = new SeriesMemory(mem);
        m.remember("yt", "a", "https://y/a", "Phim Hay full", 0);
        assertNull(mem.json);
    }

    @Test
    public void sameEpisodeKeepsLatestVersion() {
        SeriesMemory m = new SeriesMemory(new Mem());
        m.remember("yt", "old", "https://y/old", "Phim Hay Tập 2", 0);
        m.remember("yt", "new", "https://y/new", "Phim Hay Tập 2", 0);
        List<SeriesMemory.Ep> eps = m.episodes("yt", "Phim Hay Tập 1");
        assertEquals(1, eps.size());
        assertEquals("new", eps.get(0).id);
    }

    @Test
    public void survivesReload() {
        Mem mem = new Mem();
        new SeriesMemory(mem).remember("yt", "a", "https://y/a", "Phim Hay Tập 4", 5);
        List<SeriesMemory.Ep> eps = new SeriesMemory(mem).episodes("yt", "Phim Hay Tập 1");
        assertEquals(1, eps.size());
        assertEquals("a", eps.get(0).id);
    }

    @Test
    public void brokenStorageDoesNotCrash() {
        Mem mem = new Mem();
        mem.json = "{not json";
        SeriesMemory m = new SeriesMemory(mem);
        assertTrue(m.episodes("yt", "Phim Hay Tập 1").isEmpty());
        m.remember("yt", "a", "https://y/a", "Phim Hay Tập 4", 5);
        assertEquals(1, m.episodes("yt", "Phim Hay Tập 1").size());
    }

    @Test
    public void rememberFoundKeepsOnlySameSeries() {
        SeriesMemory m = new SeriesMemory(new Mem());
        List<FbExtractor.RelatedItem> found = new ArrayList<FbExtractor.RelatedItem>();
        found.add(item("a2", "Phim Hay Tập 2", true));
        found.add(item("a3", "Phim Hay Tập 3", true));
        found.add(item("x", "Video ngẫu nhiên", false));
        found.add(item("n", "Phim Hay full", true));
        m.rememberFound("yt", "Phim Hay Tập 1", found);
        List<SeriesMemory.Ep> eps = m.episodes("yt", "Phim Hay Tập 1");
        assertEquals(2, eps.size());
        assertEquals("a2", eps.get(0).id);
        assertEquals("a3", eps.get(1).id);
    }

    @Test
    public void capsEpisodesAndSeries() {
        SeriesMemory m = new SeriesMemory(new Mem());
        for (int i = 1; i <= SeriesMemory.MAX_EPISODES + 10; i++) {
            m.remember("yt", "id" + i, "https://y/" + i, "Phim Hay Tập " + i, 0);
        }
        assertEquals(SeriesMemory.MAX_EPISODES, m.episodes("yt", "Phim Hay Tập 1").size());
        for (int s = 0; s < SeriesMemory.MAX_SERIES + 5; s++) {
            m.remember("yt", "s" + s, "https://y/s" + s, seriesName(s) + " Tập 1", 0);
        }
        // series cũ nhất bị loại, series mới nhất còn
        assertTrue(m.episodes("yt", "Phim Hay Tập 1").isEmpty());
        assertTrue(m.episodes("yt", seriesName(0) + " Tập 1").isEmpty());
        assertEquals(1, m.episodes("yt", seriesName(SeriesMemory.MAX_SERIES + 4) + " Tập 1").size());
    }

    private static String seriesName(int s) {
        return "Series" + (char) ('a' + s / 26) + (char) ('a' + s % 26) + " moi";
    }

    // ---------- Gộp & sắp xếp ----------

    @Test
    public void movingFromEp1ToEp2KeepsLaterEpisodes() {
        SeriesMemory m = new SeriesMemory(new Mem());
        // Tập 1: lần tìm thấy 2,3,4,5 nên được nhớ
        List<FbExtractor.RelatedItem> foundForEp1 = new ArrayList<FbExtractor.RelatedItem>();
        foundForEp1.add(item("e2", "Phim Hay Tập 2", true));
        foundForEp1.add(item("e3", "Phim Hay Tập 3", true));
        foundForEp1.add(item("e4", "Phim Hay Tập 4", true));
        foundForEp1.add(item("e5", "Phim Hay Tập 5", true));
        m.rememberFound("yt", "Phim Hay Tập 1", foundForEp1);

        // Sang tập 2: lần tìm này chỉ thấy tập 3 và video lạ
        List<FbExtractor.RelatedItem> foundForEp2 = new ArrayList<FbExtractor.RelatedItem>();
        foundForEp2.add(item("x1", "Video lạ 1", false));
        foundForEp2.add(item("e3", "Phim Hay Tập 3", true));
        foundForEp2.add(item("x2", "Video lạ 2", false));
        m.rememberFound("yt", "Phim Hay Tập 2", foundForEp2);

        List<FbExtractor.RelatedItem> list = SeriesMemory.arrange(foundForEp2,
                m.episodes("yt", "Phim Hay Tập 2"), "e2", "Phim Hay Tập 2");
        assertEquals("[e3, e4, e5, x1, x2]", ids(list).toString());
        assertTrue(list.get(0).isNextPart);
        assertTrue(list.get(1).isNextPart);
        assertFalse(list.get(3).isNextPart);
        assertEquals("e3", SeriesMemory.pickNext(list, "e2").id);
    }

    @Test
    public void earlierEpisodesLabelledAndNotPickedAsNext() {
        SeriesMemory m = new SeriesMemory(new Mem());
        m.remember("yt", "e1", "https://y/e1", "Phim Hay Tập 1", 0);
        List<FbExtractor.RelatedItem> found = new ArrayList<FbExtractor.RelatedItem>();
        found.add(item("e2", "Phim Hay Tập 2", false)); // cờ sai từ nguồn cũ
        found.add(item("e4", "Phim Hay Tập 4", true));
        found.add(item("x", "Video lạ", false));
        List<FbExtractor.RelatedItem> list = SeriesMemory.arrange(found,
                m.episodes("yt", "Phim Hay Tập 3"), "e3", "Phim Hay Tập 3");
        // Đang xem tập 3: tập 4 là phần tiếp; tập 1, 2 là tập trước; video lạ cuối
        assertEquals("[e4, e1, e2, x]", ids(list).toString());
        assertTrue(list.get(0).isNextPart);
        assertTrue(list.get(1).isPrevPart && !list.get(1).isNextPart);
        assertTrue(list.get(2).isPrevPart && !list.get(2).isNextPart);
        assertFalse(list.get(3).isPrevPart || list.get(3).isNextPart);
        assertEquals("e4", SeriesMemory.pickNext(list, "e3").id);
    }

    @Test
    public void lastEpisodeFallsBackToUnrelatedNotPrevious() {
        List<FbExtractor.RelatedItem> found = new ArrayList<FbExtractor.RelatedItem>();
        found.add(item("e1", "Phim Hay Tập 1", false));
        found.add(item("x", "Video lạ", false));
        List<FbExtractor.RelatedItem> list = SeriesMemory.arrange(found, null, "e5", "Phim Hay Tập 5");
        assertEquals("[e1, x]", ids(list).toString());
        assertEquals("x", SeriesMemory.pickNext(list, "e5").id);
    }

    @Test
    public void onlyPreviousEpisodesMeansNoNext() {
        List<FbExtractor.RelatedItem> found = new ArrayList<FbExtractor.RelatedItem>();
        found.add(item("e1", "Phim Hay Tập 1", false));
        List<FbExtractor.RelatedItem> list = SeriesMemory.arrange(found, null, "e5", "Phim Hay Tập 5");
        assertNull(SeriesMemory.pickNext(list, "e5"));
    }

    @Test
    public void foundVersionBeatsRememberedOneOfSamePart() {
        SeriesMemory m = new SeriesMemory(new Mem());
        m.remember("yt", "oldE3", "https://y/oldE3", "Phim Hay Tập 3", 0);
        List<FbExtractor.RelatedItem> found = new ArrayList<FbExtractor.RelatedItem>();
        found.add(item("newE3", "Phim Hay Tập 3", true));
        List<FbExtractor.RelatedItem> list = SeriesMemory.arrange(found,
                m.episodes("yt", "Phim Hay Tập 1"), "e1", "Phim Hay Tập 1");
        assertEquals("[newE3]", ids(list).toString());
    }

    @Test
    public void currentVideoNeverListed() {
        SeriesMemory m = new SeriesMemory(new Mem());
        m.remember("yt", "e2", "https://y/e2", "Phim Hay Tập 2", 0);
        List<FbExtractor.RelatedItem> found = new ArrayList<FbExtractor.RelatedItem>();
        found.add(item("e2", "Phim Hay Tập 2", false));
        List<FbExtractor.RelatedItem> list = SeriesMemory.arrange(found,
                m.episodes("yt", "Phim Hay Tập 2"), "e2", "Phim Hay Tập 2");
        assertTrue(list.isEmpty());
    }

    @Test
    public void nextPartsAscendByNumberEvenIfFoundOutOfOrder() {
        List<FbExtractor.RelatedItem> found = new ArrayList<FbExtractor.RelatedItem>();
        found.add(item("e9", "Phim Hay Tập 9", true));
        found.add(item("e4", "Phim Hay Tập 4", true));
        found.add(item("e10", "Phim Hay Tập 10", true));
        found.add(item("full", "Phim Hay full", true));
        List<FbExtractor.RelatedItem> list = SeriesMemory.arrange(found, null, "e3", "Phim Hay Tập 3");
        assertEquals("[e4, e9, e10, full]", ids(list).toString());
        assertEquals("e4", SeriesMemory.pickNext(list, "e3").id);
    }

    @Test
    public void listIsCapped() {
        List<FbExtractor.RelatedItem> found = new ArrayList<FbExtractor.RelatedItem>();
        for (int i = 0; i < 60; i++) found.add(item("x" + i, "Video lạ " + i, false));
        List<FbExtractor.RelatedItem> list = SeriesMemory.arrange(found, null, "e1", "Phim Hay Tập 1");
        assertEquals(SeriesMemory.MAX_LIST, list.size());
    }

    @Test
    public void emptyInputsAreSafe() {
        assertTrue(SeriesMemory.arrange(null, null, null, null).isEmpty());
        assertNull(SeriesMemory.pickNext(null, "a"));
        assertNull(SeriesMemory.pickNext(new ArrayList<FbExtractor.RelatedItem>(), "a"));
    }
}
