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

    @Test
    public void cuesAreRecordedBeforeAnythingIsDeletedAndWrappedInTryCatch() {
        String js = YtAdCut.JS;
        int note = js.indexOf("function note(o)");
        int call = js.indexOf("note(o);");
        int delete = js.indexOf("delete o[k]");
        assertTrue(js, note > 0 && call > note && delete > call);
        String body = js.substring(note, js.indexOf("function prune(o)"));
        assertTrue(body, body.contains("try {") && body.contains("} catch (e) {}"));
        assertTrue(js, js.contains("window.__mocCues = {}"));
    }

    @Test
    public void onlyNumbersAreStoredNeverTitlesOrLinks() {
        String js = YtAdCut.JS;
        int note = js.indexOf("function note(o)");
        String body = js.substring(note, js.indexOf("function prune(o)"));
        assertTrue(body, body.contains("parseInt(t, 10)"));
        assertTrue(body, body.contains("list.push(ms)"));
        assertTrue(body, !body.contains("title") && !body.contains("url"));
    }
}
