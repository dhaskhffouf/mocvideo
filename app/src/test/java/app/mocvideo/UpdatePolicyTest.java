package app.mocvideo;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class UpdatePolicyTest {
    private static final long H = 60L * 60 * 1000;

    @Test
    public void newerMinorAndMajorAreDetected() {
        assertTrue(UpdatePolicy.isNewerVersion("v4.6", "4.5"));
        assertTrue(UpdatePolicy.isNewerVersion("v4.6", "v4.5"));
        assertTrue(UpdatePolicy.isNewerVersion("5.0", "v4.9"));
        assertTrue(UpdatePolicy.isNewerVersion("v4.10", "v4.9"));
    }

    @Test
    public void sameOrOlderIsNotNewer() {
        assertFalse(UpdatePolicy.isNewerVersion("v4.5", "4.5"));
        assertFalse(UpdatePolicy.isNewerVersion("V4.5", "v4.5"));
        assertFalse(UpdatePolicy.isNewerVersion("v4.4", "v4.5"));
        assertFalse(UpdatePolicy.isNewerVersion("v3.99", "v4.0"));
    }

    @Test
    public void missingPartsCountAsZero() {
        assertFalse(UpdatePolicy.isNewerVersion("v4", "v4.0"));
        assertTrue(UpdatePolicy.isNewerVersion("v4.0.1", "v4.0"));
    }

    @Test
    public void badInputIsNotNewer() {
        assertFalse(UpdatePolicy.isNewerVersion(null, "4.5"));
        assertFalse(UpdatePolicy.isNewerVersion("", "4.5"));
        assertFalse(UpdatePolicy.isNewerVersion("beta", "4.5"));
        assertTrue(UpdatePolicy.isNewerVersion("v4.6", null));
        UpdatePolicy.isNewerVersion("v99999999999999999999.1", "v1.0");   // số quá lớn không được văng lỗi
    }

    @Test
    public void recheckWaitsForTheInterval() {
        long now = 100 * H;
        assertTrue(UpdatePolicy.shouldRecheck(now, 0, 3 * H));
        assertFalse(UpdatePolicy.shouldRecheck(now, now - H, 3 * H));
        assertFalse(UpdatePolicy.shouldRecheck(now, now - 3 * H + 1, 3 * H));
        assertTrue(UpdatePolicy.shouldRecheck(now, now - 3 * H, 3 * H));
        assertTrue(UpdatePolicy.shouldRecheck(now, now - 50 * H, 3 * H));
    }

    @Test
    public void recheckHandlesClockGoingBack() {
        assertTrue(UpdatePolicy.shouldRecheck(10 * H, 20 * H, 3 * H));
    }

    @Test
    public void defaultIntervalIsThreeHours() {
        assertTrue(UpdatePolicy.RECHECK_INTERVAL_MS == 3 * H);
    }

    @Test
    public void notifyOncePerVersion() {
        assertTrue(UpdatePolicy.shouldNotify("v4.6", null));
        assertTrue(UpdatePolicy.shouldNotify("v4.6", "v4.5"));
        assertFalse(UpdatePolicy.shouldNotify("v4.6", "v4.6"));
        assertFalse(UpdatePolicy.shouldNotify(null, null));
        assertFalse(UpdatePolicy.shouldNotify("", null));
    }
}
