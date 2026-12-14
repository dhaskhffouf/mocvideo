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

    @Test
    public void everyRowHasAnIllustration() {
        for (int i = 0; i < GestureGuide.count(); i++) {
            for (GestureGuide.Row row : GestureGuide.page(i).rows) {
                assertTrue("thiếu hình cho: " + row.gesture, row.icon != GestureGuide.ICON_NONE);
            }
        }
    }

    @Test
    public void swipeAndPinchRowsUseTheMatchingArrows() {
        GestureGuide.Row[] swipe = GestureGuide.page(1).rows;
        assertEquals(GestureGuide.ICON_HORIZONTAL, find(swipe, "Kéo ngang").icon);
        assertEquals(GestureGuide.ICON_TAP, find(swipe, "Giữ ngón yên").icon);
        GestureGuide.Row[] pinch = GestureGuide.page(2).rows;
        assertEquals(GestureGuide.ICON_PINCH_OUT, find(pinch, "banh ra").icon);
        assertEquals(GestureGuide.ICON_PINCH_IN, find(pinch, "chụm lại").icon);
    }

    private static GestureGuide.Row find(GestureGuide.Row[] rows, String part) {
        for (GestureGuide.Row row : rows) if (row.gesture.contains(part)) return row;
        throw new AssertionError("không thấy dòng: " + part);
    }

    @Test
    public void wideDialogUsesTwoColumns() {
        assertEquals(2, GestureGuide.columns(648));
        assertEquals(2, GestureGuide.columns(560));
        assertEquals(1, GestureGuide.columns(559));
        assertEquals(1, GestureGuide.columns(360));
    }

    @Test
    public void chunkGroupsRowsSideBySide() {
        GestureGuide.Row[] rows = GestureGuide.page(1).rows;   // 4 dòng
        GestureGuide.Row[][] two = GestureGuide.chunk(rows, 2);
        assertEquals(2, two.length);
        assertEquals(2, two[0].length);
        assertEquals(rows[2], two[1][0]);
        assertEquals(rows[3], two[1][1]);
        assertEquals(4, GestureGuide.chunk(rows, 1).length);

        GestureGuide.Row[][] odd = GestureGuide.chunk(new GestureGuide.Row[]{rows[0], rows[1], rows[2]}, 2);
        assertEquals(2, odd.length);
        assertEquals(1, odd[1].length);
        assertEquals(0, GestureGuide.chunk(new GestureGuide.Row[0], 2).length);
        assertEquals(1, GestureGuide.chunk(GestureGuide.page(2).rows, 2).length);   // hai dòng phóng/thu nằm cùng hàng
    }
}
