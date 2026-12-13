package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

/** Các tập cùng một bộ phim phải nhận ra được và xếp đúng thứ tự tập dù số tập nằm ở chỗ khác nhau trong tiêu đề. */
public class SeriesOrderTest {

    private static final String TAIL = "Cuộc sống của Sư muội Pin – Em Bé được cưng chiều";
    private static final String NO_NUMBER = "Phim Mới Siêu Hài hước : " + TAIL;

    private static FbExtractor.RelatedItem item(String id, String title) {
        // cờ isNextPart do nguồn cũ tính (sai khi số tập nằm lệch chỗ), cố ý để false
        return new FbExtractor.RelatedItem(id, "https://www.youtube.com/watch?v=" + id, title, null, 0, false);
    }

    private static String ep(int n) {
        return "Phim Mới Siêu Hài hước P" + n + ": " + TAIL;
    }

    private static List<String> ids(List<FbExtractor.RelatedItem> list) {
        List<String> out = new ArrayList<String>();
        for (FbExtractor.RelatedItem it : list) out.add(it.id);
        return out;
    }

    private static List<FbExtractor.RelatedItem> list(FbExtractor.RelatedItem... items) {
        List<FbExtractor.RelatedItem> out = new ArrayList<FbExtractor.RelatedItem>();
        for (FbExtractor.RelatedItem it : items) out.add(it);
        return out;
    }

    @Test
    public void unnumberedCurrentVideoGetsLaterEpisodesInOrder() {
        // đúng như ảnh: máy chủ trả P6, P5, P4 (giảm dần) lẫn video lạ
        List<FbExtractor.RelatedItem> found = list(
                item("x", "Review Phim hay : Vua và hoàng hậu núi Cương Thành #xemgihomnay"),
                item("e6", ep(6)), item("e5", ep(5)), item("e4", ep(4)));
        List<FbExtractor.RelatedItem> out = SeriesMemory.arrange(found, null, "cur", NO_NUMBER);
        assertEquals("[e4, e5, e6, x]", ids(out).toString());
        assertTrue(out.get(0).isNextPart && out.get(1).isNextPart && out.get(2).isNextPart);
        assertFalse(out.get(3).isNextPart || out.get(3).isPrevPart || out.get(3).weakSeries);
        assertEquals("e4", SeriesMemory.pickNext(out, "cur").id);
    }

    @Test
    public void numberAtTheEndOfCurrentTitleStillMatchesMiddleNumbers() {
        String current = NO_NUMBER + " P7 #xemgihomnay";
        List<FbExtractor.RelatedItem> found = list(item("e4", ep(4)), item("e6", ep(6)), item("e5", ep(5)),
                item("e8", ep(8)));
        List<FbExtractor.RelatedItem> out = SeriesMemory.arrange(found, null, "cur", current);
        // phần tiếp (8) trước, rồi các tập trước 4, 5, 6 theo thứ tự tập
        assertEquals("[e8, e4, e5, e6]", ids(out).toString());
        assertTrue(out.get(0).isNextPart);
        assertTrue(out.get(1).isPrevPart && out.get(2).isPrevPart && out.get(3).isPrevPart);
        assertEquals("e8", SeriesMemory.pickNext(out, "cur").id);
    }

    @Test
    public void differentWordingEpisodeIsOrderedByNumberButNeverAutoPlayed() {
        String weak = "P4 Bộ này xem phải nói là đã luôn 😄 hài quặn ruột luôn á các SẾP like for | Cuộc sống của Sư muội Pin";
        List<FbExtractor.RelatedItem> found = list(item("e6", ep(6)), item("w4", weak), item("e5", ep(5)));
        List<FbExtractor.RelatedItem> out = SeriesMemory.arrange(found, null, "cur", NO_NUMBER);
        assertEquals("[w4, e5, e6]", ids(out).toString());
        assertTrue(out.get(0).weakSeries);
        assertFalse(out.get(0).isNextPart || out.get(0).isPrevPart);   // nhãn vẫn là "Liên quan"
        assertEquals("e5", SeriesMemory.pickNext(out, "cur").id);        // không chọn w4 dù đứng đầu
    }

    @Test
    public void weakEpisodeIsNeverPickedEvenWhenItIsTheOnlyCandidate() {
        String weak = "P4 Bộ này xem phải nói là đã luôn 😄 hài quặn ruột luôn á các SẾP like for | Cuộc sống của Sư muội Pin";
        List<FbExtractor.RelatedItem> out = SeriesMemory.arrange(
                list(item("w4", weak)), null, "cur", NO_NUMBER);
        assertEquals("[w4]", ids(out).toString());
        assertNull(SeriesMemory.pickNext(out, "cur"));
        out = SeriesMemory.arrange(list(item("w4", weak), item("x", "Video lạ hoàn toàn khác")), null, "cur", NO_NUMBER);
        assertEquals("x", SeriesMemory.pickNext(out, "cur").id);
    }

    @Test
    public void weakEpisodeWithSameNumberAsAStrongOneGoesToTheBackOfTheList() {
        String weak5 = "P5 Bộ này xem phải nói là đã luôn 😄 hài quặn ruột luôn á các SẾP like for | Cuộc sống của Sư muội Pin";
        List<FbExtractor.RelatedItem> found = list(item("w5", weak5), item("e5", ep(5)), item("e6", ep(6)));
        List<FbExtractor.RelatedItem> out = SeriesMemory.arrange(found, null, "cur", NO_NUMBER);
        assertEquals("[e5, e6, w5]", ids(out).toString());
        assertFalse(out.get(2).weakSeries);
    }

    @Test
    public void otherFilmOfTheSameChannelStaysAmongOthersInItsOldPlace() {
        List<FbExtractor.RelatedItem> found = list(
                item("a", "Phim Mới Siêu Hài hước P3: Ông chủ tiệm bánh bao"),
                item("e6", ep(6)),
                item("b", "Video lạ khác"));
        List<FbExtractor.RelatedItem> out = SeriesMemory.arrange(found, null, "cur", NO_NUMBER);
        assertEquals("[e6, a, b]", ids(out).toString());
        assertFalse(out.get(1).isNextPart || out.get(1).isPrevPart || out.get(1).weakSeries);
    }

    @Test
    public void numberedCurrentVideoRemembersEpisodesFoundOnlyByKeywords() {
        SeriesMemory m = new SeriesMemory(new SeriesMemoryTest.Mem());
        String current = ep(3);
        // tiêu đề tập 4 không chứa tên gốc "Phim Mới Siêu Hài hước" nên cách cũ bỏ sót, so khớp từ khóa thì nhận ra
        String other = "Sư muội Pin – Em Bé được cưng chiều: Cuộc sống P4 #xemgihomnay";
        assertFalse(FbExtractor.isSameSeries(FbExtractor.extractBaseSeriesTitle(current), other));
        m.rememberFound("yt", current, list(item("e4", other), item("e5", ep(5)),
                item("o", "Review Phim hay P2 : Vua và hoàng hậu núi Cương Thành")));
        List<SeriesMemory.Ep> mem = m.episodes("yt", current);
        assertEquals(2, mem.size());
        assertEquals(4, mem.get(0).part);
        assertEquals(5, mem.get(1).part);
    }
}
