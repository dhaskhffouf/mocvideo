package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PauseBlockLogTest {
    private static final String STACK = "RQa.pause (base.js:5588:326) < Object.pauseVideo (base.js:6073:510)";
    private static final String STATE = " | trang: vs=visible focus=0 | app: ở trước";

    @Test
    public void firstBlockOnAPageIsLoggedInFull() {
        PauseBlockLog p = new PauseBlockLog();
        String line = p.next(1000, 2, STACK, "", STATE);
        assertEquals("Đã chặn lệnh dừng từ YouTube (lần 2): " + STACK + STATE, line);
    }

    @Test
    public void nothingNewMeansNoLine() {
        PauseBlockLog p = new PauseBlockLog();
        assertNull(p.next(1000, 0, "", "", ""));
        assertNotNull(p.next(1000, 1, STACK, "", STATE));
        assertNull(p.next(1100, 1, STACK, "", STATE));
    }

    @Test
    public void burstIsCollapsedIntoOneLinePerGap() {
        PauseBlockLog p = new PauseBlockLog();
        assertNotNull(p.next(0, 2, STACK, "", STATE));
        int lines = 0;
        for (int i = 3; i <= 40; i++) { // 38 lệnh trong khoảng 4,5 s như log 11:36:15
            if (p.next(i * 120L, i, STACK, "", STATE) != null) lines++;
        }
        assertEquals(0, lines);
        String agg = p.next(5200, 41, STACK, "", STATE);
        assertNotNull(agg);
        assertTrue(agg, agg.startsWith("Đã chặn 39 lệnh dừng từ YouTube trong 5,2 s (tổng 41 lần"));
        assertTrue(agg, agg.endsWith(STATE));
        assertTrue(agg, !agg.contains("base.js")); // không lặp lại chuỗi gọi
    }

    @Test
    public void changedStackIsLoggedInFullOnceTheGapPassed() {
        PauseBlockLog p = new PauseBlockLog();
        p.next(0, 1, STACK, "", STATE);
        assertNull(p.next(1000, 2, "Khac.pause (base.js:1:1)", "", STATE)); // chưa đủ khoảng cách
        String line = p.next(5100, 3, "Khac.pause (base.js:1:1)", "", STATE);
        assertTrue(line, line.startsWith("Đã chặn lệnh dừng từ YouTube (lần 3): Khac.pause"));
    }

    @Test
    public void dialogIsAlwaysLoggedImmediately() {
        PauseBlockLog p = new PauseBlockLog();
        p.next(0, 1, STACK, "", STATE);
        String line = p.next(500, 2, STACK, "Bạn vẫn đang xem chứ?", STATE);
        assertEquals("Đã chặn lệnh dừng từ YouTube (lần 2): " + STACK + " | hộp thoại: Bạn vẫn đang xem chứ?" + STATE, line);
    }

    @Test
    public void pageReloadStartsOver() {
        PauseBlockLog p = new PauseBlockLog();
        p.next(0, 30, STACK, "", STATE);
        String line = p.next(1000, 2, STACK, "", STATE); // đếm lại từ đầu
        assertEquals("Đã chặn lệnh dừng từ YouTube (lần 2): " + STACK + STATE, line);
    }

    @Test
    public void explicitResetStartsOver() {
        PauseBlockLog p = new PauseBlockLog();
        p.next(0, 5, STACK, "", STATE);
        p.reset();
        assertNotNull(p.next(100, 5, STACK, "", STATE));
    }

    @Test
    public void nullsAreTreatedAsEmpty() {
        PauseBlockLog p = new PauseBlockLog();
        assertEquals("Đã chặn lệnh dừng từ YouTube (lần 1): ", p.next(0, 1, null, null, null));
    }
}
