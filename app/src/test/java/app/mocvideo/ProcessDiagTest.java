package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.TimeZone;

import org.junit.Test;

public class ProcessDiagTest {
    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");

    @Test
    public void everyKnownReasonHasAName() {
        for (int r = 0; r <= 16; r++) assertFalse("reason " + r, ProcessDiag.reasonName(r, 0).startsWith("lý do số"));
        assertEquals("lý do số 99", ProcessDiag.reasonName(99, 0));
    }

    @Test
    public void lowMemoryAndCrashAreDistinct() {
        assertEquals("hệ thống tắt vì thiếu bộ nhớ", ProcessDiag.reasonName(3, 0));
        assertEquals("app bị lỗi (Java)", ProcessDiag.reasonName(4, 0));
        assertEquals("app bị lỗi (mã gốc, native)", ProcessDiag.reasonName(5, 0));
    }

    @Test
    public void signalShowsKillNumber() {
        assertEquals("bị buộc dừng bằng tín hiệu (SIGKILL)", ProcessDiag.reasonName(2, 9));
        assertEquals("bị buộc dừng bằng tín hiệu (số 11)", ProcessDiag.reasonName(2, 11));
        assertEquals("bị buộc dừng bằng tín hiệu", ProcessDiag.reasonName(2, 0));
    }

    @Test
    public void importanceNames() {
        assertEquals("đang hiển thị trên cùng (100)", ProcessDiag.importanceName(100));
        assertEquals("dịch vụ phát nền đang chạy (foreground service) (125)", ProcessDiag.importanceName(125));
        assertEquals("màn hình tắt, app ở trên cùng (325)", ProcessDiag.importanceName(325));
        assertEquals("màn hình tắt, app ở trên cùng (150)", ProcessDiag.importanceName(150));
        assertEquals("nằm trong nhóm nền (cached) (400)", ProcessDiag.importanceName(400));
        assertEquals("đã biến mất (1000)", ProcessDiag.importanceName(1000));
    }

    @Test
    public void exitLineHasTimeAgoReasonAndMemory() {
        long exit = 1_700_000_000_000L;
        String line = ProcessDiag.exitLine(3, 0, 400, exit, 512 * 1024L, "low mem", exit + 3 * 3600_000L + 12 * 60_000L, UTC);
        assertTrue(line, line.startsWith("[!] Lần chạy trước của app kết thúc lúc 22:13:20 14/11"));
        assertTrue(line, line.contains("(3 giờ 12 phút trước)"));
        assertTrue(line, line.contains("hệ thống tắt vì thiếu bộ nhớ"));
        assertTrue(line, line.contains("nằm trong nhóm nền (cached) (400)"));
        assertTrue(line, line.contains("bộ nhớ app dùng ~512 MB"));
        assertTrue(line, line.endsWith("hệ thống ghi: low mem"));
    }

    @Test
    public void exitLineOmitsUnknownMemoryAndEmptyDescription() {
        String line = ProcessDiag.exitLine(10, 0, 125, 0L, 0L, "  ", 5000L, UTC);
        assertFalse(line, line.contains("bộ nhớ app dùng"));
        assertFalse(line, line.contains("hệ thống ghi"));
        assertTrue(line, line.contains("(5 giây trước)"));
        assertEquals(line, ProcessDiag.exitLine(10, 0, 125, 0L, 0L, null, 5000L, UTC));
    }

    @Test
    public void exitLineCutsLongDescription() {
        StringBuilder d = new StringBuilder();
        for (int i = 0; i < 300; i++) d.append('z');
        String line = ProcessDiag.exitLine(4, 0, 400, 0L, 0L, d.toString(), 1000L, UTC);
        assertTrue(line.length() < 400);
    }

    @Test
    public void agoUnits() {
        assertEquals("0 giây trước", ProcessDiag.ago(-5));
        assertEquals("59 giây trước", ProcessDiag.ago(59_999));
        assertEquals("1 phút trước", ProcessDiag.ago(60_000));
        assertEquals("59 phút trước", ProcessDiag.ago(59 * 60_000L + 59_000));
        assertEquals("1 giờ 0 phút trước", ProcessDiag.ago(3600_000L));
        assertEquals("47 giờ 59 phút trước", ProcessDiag.ago(48 * 3600_000L - 1000));
        assertEquals("2 ngày trước", ProcessDiag.ago(48 * 3600_000L));
    }

    @Test
    public void restartLineSaysCount() {
        assertEquals("App khởi động mới (tiến trình mới); nạp lại 42 dòng nhật ký cũ từ file", ProcessDiag.restartLine(42));
    }

    @Test
    public void trimLevels() {
        assertFalse(ProcessDiag.shouldLogTrim(20));
        for (int l : new int[]{5, 10, 15, 40, 60, 80}) assertTrue("level " + l, ProcessDiag.shouldLogTrim(l));
        assertEquals("app ở cuối danh sách, sắp bị tắt", ProcessDiag.trimName(80));
        assertEquals("mức 33", ProcessDiag.trimName(33));
        String line = ProcessDiag.trimLine(15, true, 120, 256);
        assertEquals("[!] Hệ thống báo thiếu bộ nhớ: máy rất thiếu bộ nhớ, app đang chạy (mức 15) | đang chạy nền | bộ nhớ Java 120/256 MB", line);
        assertTrue(ProcessDiag.trimLine(5, false, 1, 2).contains("đang ở trong app"));
    }

    @Test
    public void destroyLineMarksOnlySystemKill() {
        assertFalse(ProcessDiag.destroyLine(true, false, false, true).startsWith("[!]"));
        assertFalse(ProcessDiag.destroyLine(false, true, false, true).startsWith("[!]"));
        String sys = ProcessDiag.destroyLine(false, false, true, true);
        assertEquals("[!] Màn hình chính bị đóng: do hệ thống hủy (thường vì thiếu bộ nhớ), phát nền sẽ dừng theo | đang chạy nền | video đang phát", sys);
        assertTrue(ProcessDiag.destroyLine(true, false, false, false).contains("video không phát"));
        assertTrue(ProcessDiag.destroyLine(true, false, false, false).contains("do người dùng thoát hoặc app tự đóng"));
    }

    @Test
    public void renderGoneLine() {
        String killed = ProcessDiag.renderGoneLine(false, 0, true);
        assertTrue(killed, killed.startsWith("[!] Tiến trình vẽ của WebView YouTube bị tắt: bị hệ thống tắt"));
        assertTrue(killed, killed.contains("bị hạ ưu tiên"));
        assertTrue(killed, killed.contains("đang chạy nền"));
        assertTrue(killed, killed.endsWith("app chưa xử lý nên sẽ bị tắt theo"));
        String crashed = ProcessDiag.renderGoneLine(true, 2, false);
        assertTrue(crashed, crashed.contains("bị lỗi (crash)"));
        assertTrue(crashed, crashed.contains("quan trọng"));
        assertTrue(crashed, crashed.contains("đang ở trong app"));
        assertEquals("số 7", ProcessDiag.rendererPriorityName(7));
    }
}
