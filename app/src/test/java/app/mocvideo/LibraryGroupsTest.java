package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import org.junit.Test;

public class LibraryGroupsTest {

    private static final String SERIES = "Cuộc sống của Sư muội Pin – Em Bé được cưng chiều";
    private static final String OTHER = "Trọng sinh về làm đại tiểu thư nhà giàu báo thù";

    private static LibraryGroups.Video video(String id, String title, int pos, int dur, long updated) {
        return new LibraryGroups.Video(id, title, pos, dur, updated);
    }

    private static List<LibraryGroups.Group> build(LibraryGroups.Video... videos) {
        List<LibraryGroups.Video> list = new ArrayList<LibraryGroups.Video>();
        Collections.addAll(list, videos);
        return LibraryGroups.build(list);
    }

    @Test
    public void emptyListGivesNoGroups() {
        assertTrue(build().isEmpty());
    }

    @Test
    public void singleVideoStaysAloneAndIsNotASeries() {
        List<LibraryGroups.Group> g = build(video("a", SERIES + " P1", 0, 1000, 5));
        assertEquals(1, g.size());
        assertFalse(g.get(0).isSeries());
    }

    @Test
    public void episodesOfOneFilmFormOneGroupSortedByEpisodeNumber() {
        List<LibraryGroups.Group> g = build(
                video("c", "Phim Mới P3: " + SERIES, 0, 1000, 30),
                video("a", SERIES + " (Tập 1) | Phim Mới", 0, 1000, 20),
                video("b", "P2 " + SERIES, 0, 1000, 10));
        assertEquals(1, g.size());
        assertTrue(g.get(0).isSeries());
        assertEquals("a", g.get(0).episodes.get(0).id);
        assertEquals("b", g.get(0).episodes.get(1).id);
        assertEquals("c", g.get(0).episodes.get(2).id);
    }

    @Test
    public void differentFilmsAreNotMerged() {
        List<LibraryGroups.Group> g = build(
                video("a", SERIES + " P1", 0, 1000, 20),
                video("b", OTHER + " P1", 0, 1000, 10));
        assertEquals(2, g.size());
        assertFalse(g.get(0).isSeries());
        assertFalse(g.get(1).isSeries());
    }

    @Test
    public void groupsFollowTheFirstVideoInTheInputOrder() {
        List<LibraryGroups.Group> g = build(
                video("o1", OTHER + " P5", 0, 1000, 90),
                video("s1", SERIES + " P2", 0, 1000, 80),
                video("o2", OTHER + " P4", 0, 1000, 70),
                video("s2", SERIES + " P1", 0, 1000, 60));
        assertEquals(2, g.size());
        assertEquals("o1", g.get(0).latest.id);
        assertEquals("s1", g.get(1).latest.id);
        assertEquals(2, g.get(0).episodes.size());
        assertEquals(2, g.get(1).episodes.size());
    }

    @Test
    public void latestIsTheMostRecentlyWatchedEpisodeNotTheHighestNumber() {
        List<LibraryGroups.Group> g = build(
                video("e5", SERIES + " P5", 0, 1000, 10),
                video("e2", SERIES + " P2", 0, 1000, 99),
                video("e3", SERIES + " P3", 0, 1000, 50));
        assertEquals("e2", g.get(0).latest.id);
    }

    @Test
    public void episodesWithoutANumberGoAfterNumberedOnesNewestFirst() {
        List<LibraryGroups.Group> g = build(
                video("n1", SERIES, 0, 1000, 40),
                video("e2", SERIES + " P2", 0, 1000, 10),
                video("n2", SERIES + " bản đặc biệt", 0, 1000, 70),
                video("e1", SERIES + " P1", 0, 1000, 20));
        List<LibraryGroups.Video> eps = g.get(0).episodes;
        assertEquals(4, eps.size());
        assertEquals("e1", eps.get(0).id);
        assertEquals("e2", eps.get(1).id);
        assertEquals("n2", eps.get(2).id);
        assertEquals("n1", eps.get(3).id);
    }

    @Test
    public void groupingDoesNotDependOnInputOrder() {
        List<LibraryGroups.Video> all = new ArrayList<LibraryGroups.Video>();
        for (int i = 1; i <= 6; i++) all.add(video("s" + i, i % 2 == 0 ? SERIES + " P" + i : "P" + i + " " + SERIES, 0, 1000, i));
        for (int i = 1; i <= 4; i++) all.add(video("o" + i, OTHER + " tập " + i, 0, 1000, 100 + i));
        Random random = new Random(7);
        for (int round = 0; round < 20; round++) {
            Collections.shuffle(all, random);
            List<LibraryGroups.Group> g = LibraryGroups.build(all);
            assertEquals(2, g.size());
            int sizes = g.get(0).episodes.size() + g.get(1).episodes.size();
            assertEquals(10, sizes);
            assertTrue(g.get(0).episodes.size() == 6 || g.get(0).episodes.size() == 4);
        }
    }

    @Test
    public void keyIsTheSmallestIdAndStableWhenOrderChanges() {
        List<LibraryGroups.Group> a = build(
                video("m2", SERIES + " P2", 0, 1000, 5),
                video("m1", SERIES + " P1", 0, 1000, 3),
                video("m3", SERIES + " P3", 0, 1000, 1));
        List<LibraryGroups.Group> b = build(
                video("m3", SERIES + " P3", 0, 1000, 1),
                video("m1", SERIES + " P1", 0, 1000, 3),
                video("m2", SERIES + " P2", 0, 1000, 5));
        assertEquals("m1", a.get(0).key);
        assertEquals(a.get(0).key, b.get(0).key);
    }

    @Test
    public void finishedCountUsesNinetyFivePercent() {
        List<LibraryGroups.Group> g = build(
                video("a", SERIES + " P1", 960, 1000, 5),
                video("b", SERIES + " P2", 940, 1000, 4),
                video("c", SERIES + " P3", 0, 0, 3));
        assertEquals(1, g.get(0).finishedCount());
    }

    @Test
    public void shortOrEmptyTitlesNeverMerge() {
        List<LibraryGroups.Group> g = build(
                video("a", "Video 1", 0, 1000, 5),
                video("b", "Video 2", 0, 1000, 4),
                video("c", "", 0, 1000, 3));
        assertEquals(3, g.size());
    }
}
