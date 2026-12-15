package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HomePageTest {
    @Test
    public void defaultsToSearchEngineHome() {
        assertEquals(HomePage.DUCKDUCKGO, HomePage.urlFor(null, false));
        assertEquals(HomePage.DUCKDUCKGO, HomePage.urlFor("", false));
        assertEquals(HomePage.GOOGLE, HomePage.urlFor(null, true));
    }

    @Test
    public void customHomeWinsOverEngine() {
        assertEquals("https://vnexpress.net/", HomePage.urlFor("https://vnexpress.net/", false));
        assertEquals("https://vnexpress.net/", HomePage.urlFor("  https://vnexpress.net/  ", true));
    }

    @Test
    public void unusableCustomHomeFallsBackToEngine() {
        assertEquals(HomePage.DUCKDUCKGO, HomePage.urlFor("javascript:alert(1)", false));
        assertEquals(HomePage.GOOGLE, HomePage.urlFor("file:///sdcard/a.html", true));
        assertEquals(HomePage.DUCKDUCKGO, HomePage.urlFor("http://example.com/", false));
    }

    @Test
    public void onlyHttpsWithHostIsUsable() {
        assertTrue(HomePage.isUsable("https://example.com"));
        assertTrue(HomePage.isUsable("HTTPS://Example.com/a?b=c#d"));
        assertFalse(HomePage.isUsable(null));
        assertFalse(HomePage.isUsable(""));
        assertFalse(HomePage.isUsable("http://example.com"));
        assertFalse(HomePage.isUsable("https://"));
        assertFalse(HomePage.isUsable("https:///path"));
        assertFalse(HomePage.isUsable("data:text/html,<b>x</b>"));
        assertFalse(HomePage.isUsable("about:blank"));
        assertFalse(HomePage.isUsable("intent://x#Intent;end"));
    }

    @Test
    public void whitespaceAndControlCharactersAreRejected() {
        assertFalse(HomePage.isUsable("https://exa mple.com"));
        assertFalse(HomePage.isUsable("https://example.com/\nfoo"));
        assertFalse(HomePage.isUsable("https://example.com/\u007f"));
    }

    @Test
    public void tooLongIsRejected() {
        StringBuilder sb = new StringBuilder("https://example.com/");
        while (sb.length() <= HomePage.MAX_URL) sb.append('a');
        assertFalse(HomePage.isUsable(sb.toString()));
    }

    @Test
    public void toStoreTrimsAndRejects() {
        assertEquals("https://example.com/x", HomePage.toStore(" https://example.com/x "));
        assertNull(HomePage.toStore("about:blank"));
        assertNull(HomePage.toStore(null));
        assertNull(HomePage.toStore("http://example.com"));
    }
}
