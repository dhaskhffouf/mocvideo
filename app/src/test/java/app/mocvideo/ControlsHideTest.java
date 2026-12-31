package app.mocvideo;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ControlsHideTest {
    @Test
    public void hidesWhilePlaying() {
        assertTrue(ControlsHide.shouldHide(true, true, true, false, false));
    }

    @Test
    public void hidesWhenBufferingMidPlayback() {
        // đệm giữa chừng: đang không phát thật nhưng người dùng vẫn đang xem
        assertTrue(ControlsHide.shouldHide(true, false, true, false, false));
    }

    @Test
    public void keepsVisibleWhenPausedNotReadyDraggingOrPanelOpen() {
        assertFalse(ControlsHide.shouldHide(true, false, false, false, false)); // đã tạm dừng
        assertFalse(ControlsHide.shouldHide(false, true, true, false, false)); // chưa sẵn sàng
        assertFalse(ControlsHide.shouldHide(true, true, true, true, false)); // đang kéo thanh tua
        assertFalse(ControlsHide.shouldHide(true, true, true, false, true)); // bảng tập đang mở
    }

    @Test
    public void schedulesOnlyWhenStartsPlayingWithOverlayShown() {
        assertTrue(ControlsHide.scheduleOnStateChange(false, true, true));
        assertFalse(ControlsHide.scheduleOnStateChange(false, true, false)); // nút đang ẩn
        assertFalse(ControlsHide.scheduleOnStateChange(true, true, true)); // đã phát từ trước: không dời giờ ẩn mãi
        assertFalse(ControlsHide.scheduleOnStateChange(true, false, true)); // vừa dừng
    }
}
