package app.mocvideo;

import static app.mocvideo.NavGuard.Tap.IMAGE_LINK;
import static app.mocvideo.NavGuard.Tap.LINK;
import static app.mocvideo.NavGuard.Tap.NONE;
import static app.mocvideo.NavGuard.Tap.OTHER;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class NavGuardTest {
    private static final String PAGE = "www.phimhay.example";

    @Test
    public void siteOfKeepsTheRegistrableDomain() {
        assertEquals("vnexpress.net", NavGuard.siteOf("m.vnexpress.net"));
        assertEquals("vnexpress.net", NavGuard.siteOf("vnexpress.net"));
        assertEquals("b.com.vn", NavGuard.siteOf("a.b.com.vn"));
        assertEquals("dantri.com.vn", NavGuard.siteOf("www.dantri.com.vn"));
        assertEquals("example.co.uk", NavGuard.siteOf("shop.example.co.uk"));
        assertEquals("example.com", NavGuard.siteOf("WWW.Example.com:8080"));
        assertEquals("example.com", NavGuard.siteOf("www.example.com."));
        assertEquals("192.168.1.1", NavGuard.siteOf("192.168.1.1"));
        assertEquals("localhost", NavGuard.siteOf("localhost"));
        assertEquals("", NavGuard.siteOf(null));
        assertEquals("", NavGuard.siteOf(""));
    }

    @Test
    public void sameSiteComparesRegistrableDomains() {
        assertTrue(NavGuard.sameSite("m.example.com", "www.example.com"));
        assertTrue(NavGuard.sameSite("example.com", "cdn.example.com"));
        assertFalse(NavGuard.sameSite("example.com", "example.org"));
        assertFalse(NavGuard.sameSite("example.com", "notexample.com"));
        assertFalse(NavGuard.sameSite("a.com.vn", "b.com.vn")); // com.vn là phần đuôi, không phải cùng site
        assertFalse(NavGuard.sameSite("", ""));
        assertFalse(NavGuard.sameSite(null, "example.com"));
    }

    @Test
    public void recognisesSearchEngines() {
        assertTrue(NavGuard.isSearchEngine("www.google.com"));
        assertTrue(NavGuard.isSearchEngine("google.com.vn"));
        assertTrue(NavGuard.isSearchEngine("duckduckgo.com"));
        assertTrue(NavGuard.isSearchEngine("www.bing.com"));
        assertFalse(NavGuard.isSearchEngine("notgoogle.com"));
        assertFalse(NavGuard.isSearchEngine("googleusercontent.com"));
        assertFalse(NavGuard.isSearchEngine(PAGE));
        assertFalse(NavGuard.isSearchEngine(""));
    }

    @Test
    public void tapOnEmptyAreaThatJumpsToAnotherSiteIsBlocked() {
        // lớp phủ trong suốt bắt click rồi mở quảng cáo
        assertFalse(NavGuard.allow("ads.other.test", PAGE, false, true, OTHER, null, false));
        assertFalse(NavGuard.allow("ads.other.test", PAGE, true, true, OTHER, null, false));
        assertFalse(NavGuard.allow("ads.other.test", PAGE, false, true, NONE, null, false));
    }

    @Test
    public void realLinkToAnotherSiteIsAllowed() {
        assertTrue(NavGuard.allow("news.other.test", PAGE, false, true, LINK, "news.other.test", false));
        assertTrue(NavGuard.allow("news.other.test", PAGE, true, true, LINK, "www.other.test", false));
        assertTrue(NavGuard.allow("news.other.test", PAGE, true, true, IMAGE_LINK, null, false));
    }

    @Test
    public void linkThatGoesSomewhereElseThanItShowsIsBlocked() {
        // liên kết ghi một nơi nhưng mã trang chuyển người dùng sang nơi khác
        assertFalse(NavGuard.allow("ads.other.test", PAGE, false, true, LINK, "news.example.test", false));
        assertFalse(NavGuard.allow("ads.other.test", PAGE, true, true, LINK, null, false));
        assertFalse(NavGuard.allow("ads.other.test", PAGE, true, true, LINK, "", false));
    }

    @Test
    public void adHostsAreAlwaysBlocked() {
        assertFalse(NavGuard.allow("ads.other.test", PAGE, false, true, LINK, "ads.other.test", true));
        assertFalse(NavGuard.allow("ads.other.test", PAGE, false, false, NONE, null, true));
        assertFalse(NavGuard.allow("ads.other.test", PAGE, true, true, IMAGE_LINK, null, true));
        assertFalse(NavGuard.allow("ads.example.test", PAGE, false, true, OTHER, null, true));
    }

    @Test
    public void sameSiteNavigationIsAlwaysFine() {
        assertTrue(NavGuard.allow("m.phimhay.example", PAGE, false, true, OTHER, null, false));
        assertTrue(NavGuard.allow("phimhay.example", PAGE, true, true, NONE, null, false));
    }

    @Test
    public void pageDrivenRedirectsWithoutTapPassUnlessAd() {
        assertTrue(NavGuard.allow("login.other.test", PAGE, false, false, NONE, null, false));
        assertTrue(NavGuard.allow("www.phimhay.example", "phimhay.example", false, false, NONE, null, false));
    }

    @Test
    public void popupWithoutTapIsBlocked() {
        assertFalse(NavGuard.allow("news.other.test", PAGE, true, false, NONE, null, false));
        assertFalse(NavGuard.allow(PAGE, PAGE, true, false, NONE, null, false));
    }

    @Test
    public void searchResultsAndLoginProvidersAreTrusted() {
        assertTrue(NavGuard.allow("some.site.test", "duckduckgo.com", false, true, OTHER, null, false));
        assertTrue(NavGuard.allow("some.site.test", "www.google.com.vn", true, true, NONE, null, false));
        assertTrue(NavGuard.allow("accounts.google.com", PAGE, false, true, OTHER, null, false));
        assertTrue(NavGuard.allow("www.facebook.com", PAGE, true, true, OTHER, null, false));
        // nhưng tên miền quảng cáo thì kể cả từ trang tìm kiếm cũng chặn
        assertFalse(NavGuard.allow("ads.other.test", "duckduckgo.com", false, true, LINK, "ads.other.test", true));
    }

    @Test
    public void emptyTargetIsBlocked() {
        assertFalse(NavGuard.allow(null, PAGE, false, true, LINK, "x.test", false));
        assertFalse(NavGuard.allow("", PAGE, false, true, LINK, "x.test", false));
    }
}
