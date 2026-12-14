package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SkipIntroTest {

    private static final class Mem implements SkipIntro.Storage {
        String json;
        int saves;

        @Override
        public String load() {
            return json;
        }

        @Override
        public void save(String value) {
            json = value;
            saves++;
        }
    }

    private static final String TAIL = "Cuộc sống của Sư muội Pin – Em Bé được cưng chiều";

    private static String ep(int n) {
        return "Phim Mới Siêu Hài hước P" + n + ": " + TAIL;
    }

    @Test
    public void episodesOfTheSameFilmShareTheStartPointWhereverTheNumberIs() {
        SkipIntro s = new SkipIntro(new Mem());
        assertEquals(SkipIntro.SAVED, s.set(ep(3), 83000));
        assertEquals(83000, s.startFor(ep(4)));
        assertEquals(83000, s.startFor("Phim Mới Siêu Hài hước : " + TAIL));
        assertEquals(83000, s.startFor(TAIL + " P9 #xemgihomnay"));
    }

    @Test
    public void otherFilmsAreNotAffected() {
        SkipIntro s = new SkipIntro(new Mem());
        s.set(ep(3), 83000);
        assertEquals(0, s.startFor("Phim Mới Siêu Hài hước P3: Ông chủ tiệm bánh bao"));
        assertEquals(0, s.startFor("Review Phim hay : Vua và hoàng hậu núi Cương Thành"));
        assertEquals(0, s.startFor(null));
        assertEquals(0, s.startFor(""));
    }

    @Test
    public void weakMatchDoesNotSkip() {
        SkipIntro s = new SkipIntro(new Mem());
        s.set(ep(3), 83000);
        // tiêu đề đặt khác hẳn, chỉ chung vài từ tên phim: khớp yếu nên không nhảy
        assertEquals(0, s.startFor("P4 Bộ này xem phải nói là đã luôn hài quặn ruột luôn á các SẾP | Sư muội Pin"));
    }

    @Test
    public void settingAgainReplacesTheOldPoint() {
        Mem mem = new Mem();
        SkipIntro s = new SkipIntro(mem);
        s.set(ep(3), 83000);
        s.set(ep(5), 91000);
        assertEquals(1, s.size());
        assertEquals(91000, s.startFor(ep(7)));
    }

    @Test
    public void clearRemovesThePointForTheWholeFilm() {
        SkipIntro s = new SkipIntro(new Mem());
        s.set(ep(3), 83000);
        assertTrue(s.clear(ep(8)));
        assertEquals(0, s.startFor(ep(3)));
        assertFalse(s.clear(ep(3)));
    }

    @Test
    public void rejectsUnrecognisableTitlesAndPointsAtTheVeryStart() {
        SkipIntro s = new SkipIntro(new Mem());
        assertEquals(SkipIntro.UNKNOWN_SERIES, s.set("Tập 5", 60000));
        assertEquals(SkipIntro.UNKNOWN_SERIES, s.set(null, 60000));
        assertEquals(SkipIntro.TOO_EARLY, s.set(ep(3), 1200));
        assertEquals(0, s.size());
    }

    @Test
    public void survivesRestart() {
        Mem mem = new Mem();
        new SkipIntro(mem).set(ep(3), 83000);
        SkipIntro again = new SkipIntro(mem);
        assertEquals(83000, again.startFor(ep(6)));
    }

    @Test
    public void corruptStorageStartsEmpty() {
        Mem mem = new Mem();
        mem.json = "{không phải json";
        SkipIntro s = new SkipIntro(mem);
        assertEquals(0, s.size());
        assertEquals(SkipIntro.SAVED, s.set(ep(3), 83000));
    }

    @Test
    public void listIsBounded() {
        SkipIntro s = new SkipIntro(new Mem());
        for (int i = 0; i < SkipIntro.MAX + 20; i++) {
            s.set("pa" + i + " pb" + i + " pc" + i + " pd" + i, 60000);
        }
        assertTrue(s.size() <= SkipIntro.MAX);
    }

    @Test
    public void skipTargetOnlyWhenStartingFromTheBeginning() {
        assertEquals(83000, SkipIntro.skipTarget(83000, 0, 3600000));
        assertEquals(83000, SkipIntro.skipTarget(83000, 1500, 3600000));
        // đã xem dở thì cứ tiếp tục chỗ cũ
        assertEquals(0, SkipIntro.skipTarget(83000, 20000, 3600000));
        assertEquals(0, SkipIntro.skipTarget(83000, 1501, 3600000));
        // điểm bắt đầu quá gần cuối video, hoặc quá sớm: bỏ qua
        assertEquals(0, SkipIntro.skipTarget(83000, 0, 90000));
        assertEquals(83000, SkipIntro.skipTarget(83000, 0, 0));      // chưa biết thời lượng thì vẫn nhảy
        assertEquals(0, SkipIntro.skipTarget(0, 0, 3600000));
    }
}
