package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

public class BackgroundTipsTest {

    @Test
    public void detectsXiaomiFamily() {
        assertEquals(BackgroundTips.Brand.XIAOMI, BackgroundTips.detect("Xiaomi", "Redmi"));
        assertEquals(BackgroundTips.Brand.XIAOMI, BackgroundTips.detect("Xiaomi", "POCO"));
        assertEquals(BackgroundTips.Brand.XIAOMI, BackgroundTips.detect("XIAOMI", "xiaomi"));
        assertEquals(BackgroundTips.Brand.XIAOMI, BackgroundTips.detect(null, "redmi"));
    }

    @Test
    public void detectsOtherBrands() {
        assertEquals(BackgroundTips.Brand.SAMSUNG, BackgroundTips.detect("samsung", "samsung"));
        assertEquals(BackgroundTips.Brand.OPPO, BackgroundTips.detect("OPPO", "realme"));
        assertEquals(BackgroundTips.Brand.OPPO, BackgroundTips.detect("realme", "realme"));
        assertEquals(BackgroundTips.Brand.OPPO, BackgroundTips.detect("OnePlus", "OnePlus"));
        assertEquals(BackgroundTips.Brand.VIVO, BackgroundTips.detect("vivo", "vivo"));
        assertEquals(BackgroundTips.Brand.VIVO, BackgroundTips.detect("vivo", "iQOO"));
        assertEquals(BackgroundTips.Brand.HUAWEI, BackgroundTips.detect("HUAWEI", "HONOR"));
        assertEquals(BackgroundTips.Brand.HUAWEI, BackgroundTips.detect("HONOR", "HONOR"));
    }

    @Test
    public void unknownOrMissingIsOther() {
        assertEquals(BackgroundTips.Brand.OTHER, BackgroundTips.detect("Google", "google"));
        assertEquals(BackgroundTips.Brand.OTHER, BackgroundTips.detect("motorola", "motorola"));
        assertEquals(BackgroundTips.Brand.OTHER, BackgroundTips.detect(null, null));
        assertEquals(BackgroundTips.Brand.OTHER, BackgroundTips.detect("", ""));
    }

    @Test
    public void everyBrandHasThreeOrFourNonBlankSteps() {
        for (BackgroundTips.Brand b : BackgroundTips.Brand.values()) {
            List<String> steps = BackgroundTips.steps(b);
            assertTrue(b + " số bước", steps.size() >= 3 && steps.size() <= 4);
            for (String s : steps) assertTrue(b + " bước trống", s != null && !s.trim().isEmpty());
        }
    }

    @Test
    public void dialogStepsAreAShortPrefixOfAllSteps() {
        for (BackgroundTips.Brand b : BackgroundTips.Brand.values()) {
            List<String> all = BackgroundTips.steps(b);
            List<String> shortList = BackgroundTips.dialogSteps(b);
            assertEquals(Math.min(BackgroundTips.DIALOG_STEPS, all.size()), shortList.size());
            assertEquals(all.subList(0, shortList.size()), shortList);
        }
    }

    @Test
    public void xiaomiGuideHasFourStepsAndDialogShowsThree() {
        assertEquals(4, BackgroundTips.steps(BackgroundTips.Brand.XIAOMI).size());
        assertEquals(3, BackgroundTips.dialogSteps(BackgroundTips.Brand.XIAOMI).size());
    }

    @Test
    public void stepsReturnFreshCopies() {
        List<String> a = BackgroundTips.steps(BackgroundTips.Brand.OTHER);
        a.clear();
        assertEquals(3, BackgroundTips.steps(BackgroundTips.Brand.OTHER).size());
    }

    @Test
    public void brandNameNullOnlyForOther() {
        for (BackgroundTips.Brand b : BackgroundTips.Brand.values()) {
            if (b == BackgroundTips.Brand.OTHER) assertNull(BackgroundTips.brandName(b));
            else assertTrue(!BackgroundTips.brandName(b).isEmpty());
        }
    }

    @Test
    public void introMentionsBrandWhenKnown() {
        assertTrue(BackgroundTips.intro(BackgroundTips.Brand.XIAOMI).contains("Xiaomi, Redmi hoặc POCO"));
        assertFalse(BackgroundTips.intro(BackgroundTips.Brand.OTHER).contains("máy null"));
        assertTrue(BackgroundTips.intro(BackgroundTips.Brand.OTHER).endsWith(":"));
        assertTrue(BackgroundTips.intro(BackgroundTips.Brand.SAMSUNG).endsWith(":"));
    }

    @Test
    public void freshInstallWhenTimesNearlyEqual() {
        assertTrue(BackgroundTips.isFreshInstall(1_000_000L, 1_000_000L));
        assertTrue(BackgroundTips.isFreshInstall(1_000_000L, 1_003_000L));
        assertTrue(BackgroundTips.isFreshInstall(1_000_000L, 1_000_000L + BackgroundTips.FRESH_INSTALL_WINDOW_MS));
    }

    @Test
    public void notFreshWhenUpdatedLaterOrTimesInvalid() {
        assertFalse(BackgroundTips.isFreshInstall(1_000_000L, 1_000_000L + BackgroundTips.FRESH_INSTALL_WINDOW_MS + 1));
        assertFalse(BackgroundTips.isFreshInstall(1_000_000L, 90_000_000L));
        assertFalse(BackgroundTips.isFreshInstall(0, 0));
        assertFalse(BackgroundTips.isFreshInstall(-5, 10));
        assertFalse(BackgroundTips.isFreshInstall(2_000_000L, 1_000_000L));
    }
}
