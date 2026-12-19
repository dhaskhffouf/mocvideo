package app.mocvideo;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class YtAdCutTest {
    @Test
    public void scriptCutsExactlyTheThreeAdKeys() {
        assertTrue(YtAdCut.KEYS.length == 3);
        for (String k : YtAdCut.KEYS) assertTrue(k, YtAdCut.JS.contains("'" + k + "'"));
        assertTrue(YtAdCut.JS.contains("var KEYS = ['adPlacements', 'playerAds', 'adSlots'];"));
    }

    @Test
    public void scriptHooksAssignmentJsonParseAndResponseJson() {
        assertTrue(YtAdCut.JS.contains("'ytInitialPlayerResponse'"));
        assertTrue(YtAdCut.JS.contains("JSON.parse = "));
        assertTrue(YtAdCut.JS.contains("Response.prototype.json = "));
        assertTrue(YtAdCut.JS.contains("window.__mocCutOn"));
        assertTrue(YtAdCut.JS.contains("window.__mocCut"));
    }

    @Test
    public void scriptDoesNotTouchPrivateOrNetworkThings() {
        for (String banned : new String[] {"document.cookie", "localStorage", "sessionStorage", "XMLHttpRequest", "fetch(", "location", ".play(", ".pause(", ".click(", "currentTime", "console."}) {
            assertFalse(banned, YtAdCut.JS.contains(banned));
        }
    }
}
