package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SearchEnginesTest {

    private static String repeat(char c, int n) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n; i++) b.append(c);
        return b.toString();
    }

    @Test
    public void validTemplates() {
        assertTrue(SearchEngines.isValidTemplate("https://www.bing.com/search?q=%s"));
        assertTrue(SearchEngines.isValidTemplate("  https://www.bing.com/search?q=%s  "));
        assertTrue(SearchEngines.isValidTemplate("HTTPS://Search.Brave.com/search?q=%s"));
        assertTrue(SearchEngines.isValidTemplate("https://coccoc.com/search?query=%s&x=1"));
        assertTrue(SearchEngines.isValidTemplate("https://searx.example.org:8443/search?q=%s"));
        assertTrue(SearchEngines.isValidTemplate("https://192.168.1.5:8080/search?q=%s"));
        assertTrue(SearchEngines.isValidTemplate("https://a.b/%s"));
        assertTrue(SearchEngines.isValidTemplate("https://a.b/x#%s"));
        assertTrue(SearchEngines.isValidTemplate("https://a.b?q=%s"));
        assertTrue(SearchEngines.isValidTemplate("https://a.b/s?q=%s&q2=%s"));
        assertTrue(SearchEngines.isValidTemplate("https://a.b/a%20b?q=%s"));
    }

    @Test
    public void mustBeHttpsAndHaveHost() {
        assertFalse(SearchEngines.isValidTemplate(null));
        assertFalse(SearchEngines.isValidTemplate(""));
        assertFalse(SearchEngines.isValidTemplate("   "));
        assertFalse(SearchEngines.isValidTemplate("http://www.bing.com/search?q=%s"));
        assertFalse(SearchEngines.isValidTemplate("www.bing.com/search?q=%s"));
        assertFalse(SearchEngines.isValidTemplate("ftp://www.bing.com/search?q=%s"));
        assertFalse(SearchEngines.isValidTemplate("https://"));
        assertFalse(SearchEngines.isValidTemplate("https:///search?q=%s"));
        assertFalse(SearchEngines.isValidTemplate("https://?q=%s"));
        assertFalse(SearchEngines.isValidTemplate("https://#%s"));
        assertFalse(SearchEngines.isValidTemplate("javascript:alert(1)//https://a.b/?q=%s"));
    }

    @Test
    public void placeholderIsRequiredAndMustBeAfterHost() {
        assertFalse(SearchEngines.isValidTemplate("https://www.bing.com/search?q="));
        assertFalse(SearchEngines.isValidTemplate("https://www.bing.com/search?q=%S"));
        assertFalse(SearchEngines.isValidTemplate("https://www.bing.com/search?q={searchTerms}"));
        assertFalse(SearchEngines.isValidTemplate("https://%s.bing.com/search"));
        assertFalse(SearchEngines.isValidTemplate("https://bing.com%s"));
        assertFalse(SearchEngines.isValidTemplate("https://bing.%s/search"));
    }

    @Test
    public void hostMustLookLikeHost() {
        assertFalse(SearchEngines.isValidTemplate("https://localhost/search?q=%s"));
        assertFalse(SearchEngines.isValidTemplate("https://user@bing.com/search?q=%s"));
        assertFalse(SearchEngines.isValidTemplate("https://google.com@evil.com/search?q=%s"));
        assertFalse(SearchEngines.isValidTemplate("https://.bing.com/search?q=%s"));
        assertFalse(SearchEngines.isValidTemplate("https://bing.com./search?q=%s"));
        assertFalse(SearchEngines.isValidTemplate("https://-bing.com/search?q=%s"));
        assertFalse(SearchEngines.isValidTemplate("https://bing-.com/search?q=%s"));
        assertFalse(SearchEngines.isValidTemplate("https://bi..ng.com/search?q=%s"));
        assertFalse(SearchEngines.isValidTemplate("https://bing_x.com/search?q=%s"));
        assertFalse(SearchEngines.isValidTemplate("https://bìng.com/search?q=%s"));
        assertFalse(SearchEngines.isValidTemplate("https://bing.com:/search?q=%s"));
        assertFalse(SearchEngines.isValidTemplate("https://bing.com:80a/search?q=%s"));
        assertFalse(SearchEngines.isValidTemplate("https://bing.com:123456/search?q=%s"));
        assertTrue(SearchEngines.isValidTemplate("https://bing.com:12345/search?q=%s"));
        assertTrue(SearchEngines.isValidTemplate("https://bing.com:9/search?q=%s"));
        assertTrue(SearchEngines.isValidTemplate("https://bing.com:99999/search?q=%s"));
        assertTrue(SearchEngines.isValidTemplate("https://bing.com:0/search?q=%s"));
    }

    @Test
    public void hostCharacterRanges() {
        assertTrue(SearchEngines.isValidTemplate("https://zebra.ZEBRA.com/?q=%s"));
        assertTrue(SearchEngines.isValidTemplate("https://a0.9z.com/?q=%s"));
        assertTrue(SearchEngines.isValidTemplate("https://my-search.example.com/?q=%s"));
        assertTrue(SearchEngines.isValidTemplate("https://a--b.com/?q=%s"));
        assertFalse(SearchEngines.isValidTemplate("https://a`b.com/?q=%s"));
        assertFalse(SearchEngines.isValidTemplate("https://a{b.com/?q=%s"));
        assertFalse(SearchEngines.isValidTemplate("https://a@b.com/?q=%s"));
        assertFalse(SearchEngines.isValidTemplate("https://a[b.com/?q=%s"));
        assertFalse(SearchEngines.isValidTemplate("https://a/b.com"));
    }

    @Test
    public void rejectsWhitespaceAndOddCharacters() {
        assertFalse(SearchEngines.isValidTemplate("https://bing.com/search q?q=%s"));
        assertFalse(SearchEngines.isValidTemplate("https://bing.com/search\tq?q=%s"));
        assertFalse(SearchEngines.isValidTemplate("https://bing.com/search\nq?q=%s"));
        assertFalse(SearchEngines.isValidTemplate("https://bing.com/sear\u0001ch?q=%s"));
        assertFalse(SearchEngines.isValidTemplate("https://bing.com/sear\u007fch?q=%s"));
        assertFalse(SearchEngines.isValidTemplate("https://bing.com/tìm?q=%s"));
        assertFalse(SearchEngines.isValidTemplate("https://bing.com/\"x\"?q=%s"));
        assertFalse(SearchEngines.isValidTemplate("https://bing.com/<x>?q=%s"));
        assertFalse(SearchEngines.isValidTemplate("https://bing.com/<x?q=%s"));
        assertFalse(SearchEngines.isValidTemplate("https://bing.com/x>?q=%s"));
        assertFalse(SearchEngines.isValidTemplate("https://bing.com/\\x?q=%s"));
        // ký tự ASCII cuối cùng được phép
        assertTrue(SearchEngines.isValidTemplate("https://bing.com/x~?q=%s"));
    }

    @Test
    public void lengthLimitIs200AfterTrim() {
        String head = "https://a.bc/?q=%s&k=";
        String ok = head + repeat('x', 200 - head.length());
        assertEquals(200, ok.length());
        assertTrue(SearchEngines.isValidTemplate(ok));
        assertTrue(SearchEngines.isValidTemplate("   " + ok + "   "));
        assertFalse(SearchEngines.isValidTemplate(ok + "x"));
    }

    @Test
    public void builtInEngines() {
        assertEquals("https://www.google.com/search?q=phim", SearchEngines.searchUrl("google", "", "phim"));
        assertEquals("https://duckduckgo.com/?q=phim", SearchEngines.searchUrl("ddg", "", "phim"));
        // mã lạ hoặc rỗng: như các bản trước, dùng DuckDuckGo
        assertEquals("https://duckduckgo.com/?q=phim", SearchEngines.searchUrl("khong-co", "", "phim"));
        assertEquals("https://duckduckgo.com/?q=phim", SearchEngines.searchUrl(null, null, "phim"));
    }

    @Test
    public void queryIsUrlEncoded() {
        assertEquals("https://www.google.com/search?q=phim+h%C3%A0nh+%C4%91%E1%BB%99ng",
                SearchEngines.searchUrl("google", "", "phim hành động"));
        assertEquals("https://duckduckgo.com/?q=a%26b%3Dc%23d%25s",
                SearchEngines.searchUrl("ddg", "", "a&b=c#d%s"));
    }

    @Test
    public void customEngineReplacesEveryPlaceholder() {
        assertEquals("https://www.bing.com/search?q=phim+hay",
                SearchEngines.searchUrl("custom", "https://www.bing.com/search?q=%s", "phim hay"));
        assertEquals("https://a.b/s?q=x+y&q2=x+y",
                SearchEngines.searchUrl("custom", "  https://a.b/s?q=%s&q2=%s ", "x y"));
        // từ khóa chứa "%s" không bị thay lần nữa
        assertEquals("https://a.b/s?q=%25s",
                SearchEngines.searchUrl("custom", "https://a.b/s?q=%s", "%s"));
        // phần %20 có sẵn trong mẫu được giữ nguyên
        assertEquals("https://a.b/a%20b?q=z",
                SearchEngines.searchUrl("custom", "https://a.b/a%20b?q=%s", "z"));
    }

    @Test
    public void brokenCustomFallsBackToDefault() {
        assertEquals("custom hỏng", SearchEngines.DEFAULT_ID, SearchEngines.effectiveId("custom", "http://bing.com/?q=%s"));
        assertEquals(SearchEngines.DEFAULT_ID, SearchEngines.effectiveId("custom", null));
        assertEquals("https://duckduckgo.com/?q=a", SearchEngines.searchUrl("custom", "", "a"));
        assertEquals("https://duckduckgo.com/?q=a", SearchEngines.searchUrl("custom", "https://x.y/", "a"));
        assertEquals(SearchEngines.GOOGLE, SearchEngines.effectiveId("google", "rác"));
        assertEquals(SearchEngines.DUCK, SearchEngines.effectiveId("ddg", "https://a.b/?q=%s"));
        assertEquals(SearchEngines.CUSTOM, SearchEngines.effectiveId("custom", "https://a.b/?q=%s"));
    }

    @Test
    public void labels() {
        assertEquals("Google", SearchEngines.labelFor("google", ""));
        assertEquals("DuckDuckGo", SearchEngines.labelFor("ddg", ""));
        assertEquals("DuckDuckGo", SearchEngines.labelFor("custom", "hỏng"));
        assertEquals("bing.com", SearchEngines.labelFor("custom", "https://www.bing.com/search?q=%s"));
        assertEquals("search.brave.com", SearchEngines.labelFor("custom", "https://Search.Brave.com/search?q=%s"));
        assertEquals("searx.example.org", SearchEngines.labelFor("custom", "https://searx.example.org:8443/search?q=%s"));
        assertEquals("a.b", SearchEngines.labelFor("custom", "https://a.b?q=%s"));
        assertEquals("a.b", SearchEngines.labelFor("custom", "https://a.b#%s"));
        assertEquals("", SearchEngines.hostOf("http://a.b/?q=%s"));
        assertEquals("", SearchEngines.hostOf(null));
        assertEquals("wwwx.com", SearchEngines.hostOf("https://wwwx.com/?q=%s"));
    }
}
