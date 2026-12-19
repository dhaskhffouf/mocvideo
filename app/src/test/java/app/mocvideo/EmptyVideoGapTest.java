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
}
