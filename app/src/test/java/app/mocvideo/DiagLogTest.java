package app.mocvideo;

import static org.junit.Assert.assertEquals;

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
}
