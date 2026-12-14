package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LibraryFilterTest {

    @Test
    public void finishedFromNinetyFivePercent() {
        assertTrue(LibraryFilter.isFinished(950, 1000));
        assertTrue(LibraryFilter.isFinished(1000, 1000));
        assertTrue(LibraryFilter.isFinished(1200, 1000));
        assertFalse(LibraryFilter.isFinished(949, 1000));
        assertFalse(LibraryFilter.isFinished(0, 1000));
    }

    @Test
    public void unknownDurationIsNeverFinished() {
        assertFalse(LibraryFilter.isFinished(5000, 0));
        assertFalse(LibraryFilter.isFinished(0, 0));
        assertFalse(LibraryFilter.isFinished(5000, -1));
    }

    @Test
    public void modesPartitionTheLibrary() {
        int[][] videos = {{0, 1000}, {500, 1000}, {950, 1000}, {1000, 1000}, {300, 0}};
        int all = 0, unfinished = 0, finished = 0;
        for (int[] v : videos) {
            if (LibraryFilter.matches(LibraryFilter.ALL, v[0], v[1])) all++;
            boolean u = LibraryFilter.matches(LibraryFilter.UNFINISHED, v[0], v[1]);
            boolean f = LibraryFilter.matches(LibraryFilter.FINISHED, v[0], v[1]);
            assertTrue("mỗi video thuộc đúng một nhóm", u != f);
            if (u) unfinished++;
            if (f) finished++;
        }
        assertEquals(5, all);
        assertEquals(3, unfinished);
        assertEquals(2, finished);
    }
}
