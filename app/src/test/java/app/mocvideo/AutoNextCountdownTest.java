package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AutoNextCountdownTest {
    @Test
    public void countsOnlyWhenWatchingAndEnabled() {
        assertTrue(AutoNextCountdown.shouldCount(true, true, false, false));
        assertFalse(AutoNextCountdown.shouldCount(false, true, false, false));
        assertFalse(AutoNextCountdown.shouldCount(true, false, false, false)); // app không hiện
        assertFalse(AutoNextCountdown.shouldCount(true, true, true, false)); // chạy nền
        assertFalse(AutoNextCountdown.shouldCount(true, true, false, true)); // khung nhỏ
    }

    @Test
    public void labelShowsSecondsAndShortensLongTitles() {
        assertEquals("Tự phát Phim X Tập 6 sau 5s", AutoNextCountdown.label("Phim X Tập 6", 5));
        assertEquals("Tự phát tập tiếp theo sau 3s", AutoNextCountdown.label("", 3));
        assertEquals("Tự phát tập tiếp theo sau 0s", AutoNextCountdown.label(null, -1));
        String longTitle = "Một tiêu đề phim dài lê thê đến mức không thể nào vừa trên thanh đếm ngược được";
        assertTrue(AutoNextCountdown.label(longTitle, 2).contains("…"));
    }
}
