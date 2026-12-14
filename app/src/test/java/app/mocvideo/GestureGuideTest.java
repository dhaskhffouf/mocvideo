package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GestureGuideTest {

    @Test
    public void hasThreePages() {
        assertEquals(3, GestureGuide.count());
    }

    @Test
    public void firstPageHasTheThreeZoneMapMatchingTheTouchZones() {
        GestureGuide.Page page = GestureGuide.page(0);
        assertNotNull(page.zones);
        assertEquals(3, page.zones.length);
        assertEquals("Độ sáng", page.zones[0].name);
        assertEquals("Âm lượng", page.zones[2].name);
        assertEquals(3, GestureGuide.ZONE_WEIGHTS.length);
        assertEquals(10f, GestureGuide.ZONE_WEIGHTS[0] + GestureGuide.ZONE_WEIGHTS[1] + GestureGuide.ZONE_WEIGHTS[2], 0.001f);
    }

    @Test
    public void otherPagesHaveRowsAndNoMap() {
        for (int i = 1; i < GestureGuide.count(); i++) {
            assertNull(GestureGuide.page(i).zones);
            assertTrue(GestureGuide.page(i).rows.length > 0);
        }
    }

    @Test
    public void everyPageTextIsFilledIn() {
        for (int i = 0; i < GestureGuide.count(); i++) {
            GestureGuide.Page page = GestureGuide.page(i);
            assertFalse(page.title.trim().isEmpty());
            for (GestureGuide.Row row : page.rows) {
                assertFalse(row.gesture.trim().isEmpty());
                assertFalse(row.effect.trim().isEmpty());
            }
            if (page.zones != null) {
                for (GestureGuide.Zone zone : page.zones) {
                    assertFalse(zone.name.trim().isEmpty());
                    assertFalse(zone.up.trim().isEmpty());
                    assertFalse(zone.down.trim().isEmpty());
                }
            }
        }
    }

    @Test
    public void allGesturesAreCoveredSomewhere() {
        StringBuilder all = new StringBuilder();
        for (int i = 0; i < GestureGuide.count(); i++) {
            GestureGuide.Page page = GestureGuide.page(i);
            all.append(page.title).append(' ');
            if (page.note != null) all.append(page.note).append(' ');
            if (page.zones != null) {
                for (GestureGuide.Zone zone : page.zones) all.append(zone.name).append(' ');
            }
            for (GestureGuide.Row row : page.rows) all.append(row.gesture).append(' ').append(row.effect).append(' ');
        }
        String text = all.toString();
        assertTrue(text.contains("Độ sáng"));
        assertTrue(text.contains("Âm lượng"));
        assertTrue(text.contains("toàn màn hình"));
        assertTrue(text.contains("Chạm đúp"));
        assertTrue(text.contains("Kéo ngang"));
        assertTrue(text.contains("2x"));
        assertTrue(text.contains("banh ra"));
        assertTrue(text.contains("chụm lại"));
    }

    @Test
    public void navigationStaysInsideThePages() {
        assertTrue(GestureGuide.isFirst(0));
        assertFalse(GestureGuide.isFirst(1));
        assertEquals(0, GestureGuide.prev(0));
        assertEquals(1, GestureGuide.next(0));
        int last = GestureGuide.count() - 1;
        assertTrue(GestureGuide.isLast(last));
        assertFalse(GestureGuide.isLast(last - 1));
        assertEquals(last, GestureGuide.next(last));
        assertEquals(last - 1, GestureGuide.prev(last));
    }

    @Test
    public void outOfRangePageIndexIsClamped() {
        assertEquals(GestureGuide.page(0), GestureGuide.page(-5));
        assertEquals(GestureGuide.page(GestureGuide.count() - 1), GestureGuide.page(99));
    }
}
