package app.mocvideo;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class EmptyVideoGapTest {

    @Test
    public void emptyElementWhileAPositionIsKnownIsAGap() {
        assertTrue(EmptyVideoGap.isEmpty(0, 0, 567_700, 2_588_000));
    }

    @Test
    public void realSampleIsNeverAGap() {
        assertFalse(EmptyVideoGap.isEmpty(568_300, 2_588_000, 567_700, 2_588_000));
        assertFalse(EmptyVideoGap.isEmpty(0, 2_588_000, 567_700, 2_588_000)); // về đầu video là thật (lặp lại, tua về 0)
        assertFalse(EmptyVideoGap.isEmpty(3000, 0, 567_700, 2_588_000));       // có vị trí thì không coi là trống
    }

    @Test
    public void nothingKnownYetMeansNoGuard() {
        assertFalse(EmptyVideoGap.isEmpty(0, 0, 0, 0));          // video vừa mở
        assertFalse(EmptyVideoGap.isEmpty(0, 0, 473_500, 0));    // chưa biết thời lượng
        assertFalse(EmptyVideoGap.isEmpty(0, 0, 0, 2_588_000));  // chưa biết vị trí
    }

    @Test
    public void elementResetToZeroWithDurationStillKnownIsAGap() {
        // log bản 21 lúc 14:49:59: 0:00, thời lượng 3:41:49 còn nguyên, readyState 0; app đang ở 10:53
        assertTrue(EmptyVideoGap.isEmpty(0, 13_309_000, 0, 653_000, 13_309_000));
        assertTrue(EmptyVideoGap.isEmpty(0, 13_309_000, 0, 653_000, 0)); // chưa biết thời lượng cũng vẫn nhận ra
    }

    @Test
    public void goingBackToTheStartForRealIsNeverAGap() {
        assertFalse(EmptyVideoGap.isEmpty(0, 13_309_000, 4, 653_000, 13_309_000)); // lặp lại hay tua về 0: có dữ liệu
        assertFalse(EmptyVideoGap.isEmpty(0, 13_309_000, 1, 653_000, 13_309_000)); // vừa tua về 0, mới có metadata
        assertFalse(EmptyVideoGap.isEmpty(0, 13_309_000, -1, 653_000, 13_309_000)); // không biết readyState: như cũ
    }

    @Test
    public void resetNeedsAKnownPositionAndARealZero() {
        assertFalse(EmptyVideoGap.isEmpty(0, 13_309_000, 0, 0, 13_309_000));      // chưa biết vị trí: video vừa mở từ đầu
        assertFalse(EmptyVideoGap.isEmpty(5_000, 13_309_000, 0, 653_000, 13_309_000)); // có vị trí thật thì không coi là trống
    }

    @Test
    public void openingAtASavedPositionHoldsThatPositionUntilDataArrives() {
        // mở video ở mốc đã lưu 0:58: vài lần thăm dò đầu readyState 0, vị trí 0:00; app giữ 0:58 thay vì ghi 0:00 đè
        assertTrue(EmptyVideoGap.isEmpty(0, 0, 0, 58_000, 0));
        assertFalse(EmptyVideoGap.isEmpty(58_300, 13_309_000, 4, 58_000, 0)); // có dữ liệu thật thì nhận vị trí thật
    }
}
