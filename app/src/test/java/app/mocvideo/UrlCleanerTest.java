package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class UrlCleanerTest {

    @Test
    public void removesUtmParameters() {
        assertEquals("https://a.com/p", UrlCleaner.clean("https://a.com/p?utm_source=fb&utm_medium=cpc&utm_campaign=x"));
        assertEquals("https://a.com/p?id=7", UrlCleaner.clean("https://a.com/p?utm_source=fb&id=7"));
        assertEquals("https://a.com/p?id=7", UrlCleaner.clean("https://a.com/p?id=7&utm_term=abc"));
        assertEquals("https://a.com/p?a=1&b=2", UrlCleaner.clean("https://a.com/p?a=1&utm_content=z&b=2"));
        assertEquals("https://a.com/p", UrlCleaner.clean("https://a.com/p?UTM_Source=fb"));
    }

    @Test
    public void removesKnownClickIds() {
        String[] names = {"fbclid", "gclid", "gclsrc", "dclid", "gbraid", "wbraid", "msclkid", "mc_eid", "mc_cid", "igshid", "igsh",
                "yclid", "_ga", "_gl", "ref_src", "mibextid", "zarsrc", "__tn__", "twclid", "ttclid"};
        for (String n : names) {
            assertEquals(n, "https://a.com/x?k=1", UrlCleaner.clean("https://a.com/x?" + n + "=ABC123&k=1"));
        }
    }

    @Test
    public void removesFacebookBracketedTrackers() {
        assertEquals("https://www.facebook.com/story.php?id=5",
                UrlCleaner.clean("https://www.facebook.com/story.php?id=5&__cft__[0]=AZab&__tn__=%2CO%2CP-R"));
        assertEquals("https://www.facebook.com/p/1", UrlCleaner.clean("https://www.facebook.com/p/1?__xts__%5B0%5D=68&mibextid=abc"));
    }

    @Test
    public void keepsOtherParametersUntouched() {
        assertNull(UrlCleaner.clean("https://a.com/search?q=utm_source&page=2"));
        assertNull(UrlCleaner.clean("https://a.com/p?utm=1&source=2&click=3"));
        assertNull(UrlCleaner.clean("https://a.com/p?x=1&ref=home&id=9"));
    }

    @Test
    public void keepsOrderEncodingAndFragment() {
        assertEquals("https://a.com/p?q=xin%20ch%C3%A0o+b&z=%2F#frag?utm_source=keep",
                UrlCleaner.clean("https://a.com/p?q=xin%20ch%C3%A0o+b&fbclid=1&z=%2F#frag?utm_source=keep"));
        assertEquals("https://a.com/p#top", UrlCleaner.clean("https://a.com/p?utm_source=x#top"));
        assertNull(UrlCleaner.clean("https://a.com/p#a?utm_source=x"));
    }

    @Test
    public void dropsQuestionMarkWhenNothingLeft() {
        assertEquals("https://a.com/", UrlCleaner.clean("https://a.com/?fbclid=1"));
        assertEquals("https://a.com", UrlCleaner.clean("https://a.com?fbclid=1"));
    }

    @Test
    public void parameterWithoutValueIsRemovedToo() {
        assertEquals("https://a.com/p?id=1", UrlCleaner.clean("https://a.com/p?fbclid&id=1"));
        assertEquals("https://a.com/p?id=1", UrlCleaner.clean("https://a.com/p?utm_source=&id=1"));
    }

    @Test
    public void emptySegmentsAreDroppedOnlyWhenSomethingWasRemoved() {
        assertEquals("https://a.com/p?a=1&b=2", UrlCleaner.clean("https://a.com/p?a=1&&fbclid=1&b=2"));
        assertNull(UrlCleaner.clean("https://a.com/p?a=1&&b=2"));
    }

    @Test
    public void youtubeOnlyParameters() {
        assertEquals("https://youtu.be/abc?t=30", UrlCleaner.clean("https://youtu.be/abc?si=XYZ&t=30"));
        assertEquals("https://www.youtube.com/watch?v=abc", UrlCleaner.clean("https://www.youtube.com/watch?v=abc&feature=share&si=Q"));
        assertEquals("https://m.youtube.com/watch?v=abc", UrlCleaner.clean("https://m.youtube.com/watch?v=abc&pp=ygUD&ab_channel=Foo"));
        assertEquals("https://music.youtube.com/watch?v=abc", UrlCleaner.clean("https://music.youtube.com/watch?si=1&v=abc"));
        // trang khác: si, feature, pp là tham số thường
        assertNull(UrlCleaner.clean("https://a.com/p?si=1&feature=2&pp=3&ab_channel=4"));
        assertNull(UrlCleaner.clean("https://notyoutube.com/p?si=1"));
        assertNull(UrlCleaner.clean("https://youtube.com.evil.net/p?si=1"));
        assertNull(UrlCleaner.clean("https://evil.net/p?x=youtube.com&si=1"));
    }

    @Test
    public void userInfoAndPortDoNotConfuseHostDetection() {
        assertEquals("https://www.youtube.com:443/watch?v=1", UrlCleaner.clean("https://www.youtube.com:443/watch?si=1&v=1"));
        assertNull(UrlCleaner.clean("https://www.youtube.com@evil.net/watch?si=1"));
        assertEquals("https://u:p@www.youtube.com/watch?v=1", UrlCleaner.clean("https://u:p@www.youtube.com/watch?si=1&v=1"));
    }

    @Test
    public void onlyHttpAndHttpsAreTouched() {
        assertNull(UrlCleaner.clean(null));
        assertNull(UrlCleaner.clean(""));
        assertNull(UrlCleaner.clean("tel:+84123?utm_source=x"));
        assertNull(UrlCleaner.clean("intent://x?utm_source=1"));
        assertNull(UrlCleaner.clean("javascript:alert('?utm_source=1')"));
        assertNull(UrlCleaner.clean("about:blank?utm_source=1"));
        assertEquals("http://a.com/p", UrlCleaner.clean("http://a.com/p?utm_source=1"));
        assertEquals("HTTPS://a.com/p", UrlCleaner.clean("HTTPS://a.com/p?utm_source=1"));
    }

    @Test
    public void noQueryMeansNothingToDo() {
        assertNull(UrlCleaner.clean("https://a.com/p"));
        assertNull(UrlCleaner.clean("https://a.com/p?"));
        assertNull(UrlCleaner.clean("https://a.com/p?#x"));
    }

    @Test
    public void cleaningIsIdempotent() {
        String once = UrlCleaner.clean("https://a.com/p?utm_source=x&fbclid=2&id=3#h");
        assertEquals("https://a.com/p?id=3#h", once);
        assertNull(UrlCleaner.clean(once));
    }

    @Test
    public void lastAtSignMarksTheEndOfUserInfo() {
        assertEquals("https://u@v@www.youtube.com/watch?v=2", UrlCleaner.clean("https://u@v@www.youtube.com/watch?si=1&v=2"));
        assertNull(UrlCleaner.clean("https://www.youtube.com@u@evil.net/watch?si=1"));
    }
}
