package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.FileOutputStream;
import java.util.TimeZone;

import org.junit.Test;

public class DiagLogTest {
    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");

    @Test
    public void emptyLogDumpsNothing() {
        DiagLog log = new DiagLog(3);
        assertEquals(0, log.size());
        assertEquals("", log.dump(UTC));
    }

    @Test
    public void newestLineComesFirst() {
        DiagLog log = new DiagLog(5);
        log.add(0L, "một");
        log.add(61_000L, "hai");
        assertEquals(2, log.size());
        assertEquals("00:01:01 hai\n00:00:00 một", log.dump(UTC));
    }

    @Test
    public void oldestLinesDropWhenFull() {
        DiagLog log = new DiagLog(3);
        for (int i = 1; i <= 5; i++) log.add(i * 1000L, "d" + i);
        assertEquals(3, log.size());
        assertEquals("00:00:05 d5\n00:00:04 d4\n00:00:03 d3", log.dump(UTC));
    }

    @Test
    public void exactlyFullKeepsEverything() {
        DiagLog log = new DiagLog(3);
        log.add(1000L, "a");
        log.add(2000L, "b");
        log.add(3000L, "c");
        assertEquals(3, log.size());
        assertEquals("00:00:03 c\n00:00:02 b\n00:00:01 a", log.dump(UTC));
    }

    @Test
    public void clearEmptiesAndRestarts() {
        DiagLog log = new DiagLog(2);
        log.add(1000L, "a");
        log.add(2000L, "b");
        log.add(3000L, "c");
        log.clear();
        assertEquals(0, log.size());
        assertEquals("", log.dump(UTC));
        log.add(4000L, "d");
        assertEquals("00:00:04 d", log.dump(UTC));
    }

    @Test
    public void nullTextIgnored() {
        DiagLog log = new DiagLog(2);
        log.add(1000L, null);
        assertEquals(0, log.size());
    }

    @Test
    public void zoneIsApplied() {
        DiagLog log = new DiagLog(2);
        log.add(0L, "x");
        assertEquals("07:00:00 x", log.dump(TimeZone.getTimeZone("GMT+07:00")));
    }

    @Test
    public void capacityBelowOneBecomesOne() {
        DiagLog log = new DiagLog(0);
        log.add(1000L, "a");
        log.add(2000L, "b");
        assertEquals(1, log.size());
        assertEquals("00:00:02 b", log.dump(UTC));
    }

    @Test
    public void wrapsManyTimes() {
        DiagLog log = new DiagLog(4);
        for (int i = 0; i < 23; i++) log.add(i * 1000L, "n" + i);
        assertEquals("00:00:22 n22\n00:00:21 n21\n00:00:20 n20\n00:00:19 n19", log.dump(UTC));
    }

    // ---- lưu file, để app bị tắt hẳn rồi mở lại vẫn còn nhật ký

    private static File tempFile() throws Exception {
        File f = File.createTempFile("diaglog", ".txt");
        f.deleteOnExit();
        return f;
    }

    @Test
    public void linesSurviveRestart() throws Exception {
        File f = tempFile();
        DiagLog first = new DiagLog(5);
        assertEquals(0, first.attach(f));
        first.add(1000L, "một");
        first.add(2000L, "hai");
        DiagLog second = new DiagLog(5); // tiến trình mới
        assertEquals(2, second.attach(f));
        assertEquals("00:00:02 hai\n00:00:01 một", second.dump(UTC));
    }

    @Test
    public void attachTwiceIsIgnored() throws Exception {
        File f = tempFile();
        DiagLog log = new DiagLog(5);
        assertEquals(0, log.attach(f));
        log.add(1000L, "a");
        assertEquals(-1, log.attach(f)); // màn hình dựng lại: không nạp trùng
        assertEquals(1, log.size());
        DiagLog again = new DiagLog(5);
        again.attach(f);
        assertEquals(1, again.size());
    }

    @Test
    public void newLinesAppendAfterRestart() throws Exception {
        File f = tempFile();
        DiagLog first = new DiagLog(5);
        first.attach(f);
        first.add(1000L, "cũ");
        DiagLog second = new DiagLog(5);
        second.attach(f);
        second.add(2000L, "mới");
        DiagLog third = new DiagLog(5);
        assertEquals(2, third.attach(f));
        assertEquals("00:00:02 mới\n00:00:01 cũ", third.dump(UTC));
    }

    @Test
    public void restoredLogKeepsOnlyNewestWhenFileHasMore() throws Exception {
        File f = tempFile();
        DiagLog big = new DiagLog(10);
        big.attach(f);
        for (int i = 1; i <= 6; i++) big.add(i * 1000L, "d" + i);
        DiagLog small = new DiagLog(3);
        assertEquals(6, small.attach(f));
        assertEquals(3, small.size());
        assertEquals("00:00:06 d6\n00:00:05 d5\n00:00:04 d4", small.dump(UTC));
    }

    @Test
    public void clearAlsoEmptiesFile() throws Exception {
        File f = tempFile();
        DiagLog log = new DiagLog(5);
        log.attach(f);
        log.add(1000L, "a");
        log.clear();
        assertEquals(0, f.length());
        DiagLog next = new DiagLog(5);
        assertEquals(0, next.attach(f));
        assertEquals("", next.dump(UTC));
        log.add(2000L, "b");
        DiagLog after = new DiagLog(5);
        assertEquals(1, after.attach(f));
        assertEquals("00:00:02 b", after.dump(UTC));
    }

    @Test
    public void newlinesAndBackslashesRoundTrip() throws Exception {
        File f = tempFile();
        DiagLog log = new DiagLog(3);
        log.attach(f);
        log.add(1000L, "hai\ndòng\\n và \\");
        DiagLog next = new DiagLog(3);
        next.attach(f);
        assertEquals("00:00:01 hai\ndòng\\n và \\", next.dump(UTC));
    }

    @Test
    public void escapeAndUnescapeAreInverse() {
        String[] samples = {"", "abc", "a\nb", "a\\nb", "\\", "\r\n", "kết thúc \\"};
        for (String s : samples) assertEquals(s, DiagLog.unescape(DiagLog.escape(s)));
        assertFalse(DiagLog.escape("a\nb\rc").contains("\n"));
    }

    @Test
    public void badRowsInFileAreSkipped() throws Exception {
        File f = tempFile();
        FileOutputStream out = new FileOutputStream(f);
        out.write("không có tab\nabc\tnội dung hỏng giờ\n\t\n2000\ttốt\n".getBytes("UTF-8"));
        out.close();
        DiagLog log = new DiagLog(5);
        assertEquals(1, log.attach(f));
        assertEquals("00:00:02 tốt", log.dump(UTC));
    }

    @Test
    public void unwritableFileDoesNotBreakLog() throws Exception {
        File dir = File.createTempFile("diagdir", "");
        assertTrue(dir.delete());
        assertTrue(dir.mkdir());
        dir.deleteOnExit();
        DiagLog log = new DiagLog(3);
        log.attach(dir); // là thư mục, không ghi được
        log.add(1000L, "vẫn giữ trong bộ nhớ");
        assertEquals("00:00:01 vẫn giữ trong bộ nhớ", log.dump(UTC));
        log.clear();
        assertEquals(0, log.size());
    }

    @Test
    public void bigFileIsRewrittenCompact() throws Exception {
        File f = tempFile();
        DiagLog log = new DiagLog(3);
        log.attach(f);
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < 1900; i++) line.append('x');
        for (int i = 0; i < 100; i++) log.add(i * 1000L, line.toString()); // ~190 KB đã ghi qua
        assertTrue("file phải được thu gọn: " + f.length(), f.length() <= DiagLog.MAX_FILE_BYTES);
        DiagLog next = new DiagLog(3);
        assertTrue(next.attach(f) >= 1);
        assertTrue(next.dump(UTC).startsWith("00:01:39 xxx"));
    }

    @Test
    public void veryLongLineIsCutInFile() throws Exception {
        File f = tempFile();
        DiagLog log = new DiagLog(2);
        log.attach(f);
        StringBuilder huge = new StringBuilder();
        for (int i = 0; i < 5000; i++) huge.append('y');
        log.add(1000L, huge.toString());
        assertEquals(5000 + "00:00:01 ".length(), log.dump(UTC).length()); // bộ nhớ giữ nguyên
        assertTrue(f.length() < 2100);
    }

    @Test
    public void attachNullIsIgnored() {
        DiagLog log = new DiagLog(2);
        assertEquals(-1, log.attach(null));
        log.add(1000L, "a");
        assertEquals(1, log.size());
    }
}
