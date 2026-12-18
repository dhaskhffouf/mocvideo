package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AbpFilterTest {

    private static AbpFilter f(String... lines) {
        StringBuilder sb = new StringBuilder("[Adblock Plus 2.0]\n! Version: 123\n");
        for (String l : lines) sb.append(l).append('\n');
        return AbpFilter.parse(sb.toString());
    }

    private static boolean blocks(AbpFilter f, String url, String page, int type) {
        String host = url.replaceFirst("^[a-z]+://", "").replaceFirst("[/?#:].*$", "");
        return f.blocks(url, host, page, type);
    }

    private static boolean blocks(AbpFilter f, String url, String page) {
        return blocks(f, url, page, AbpFilter.T_SCRIPT);
    }

    // ---------------------------------------------------------------- thông tin và đọc danh sách

    @Test
    public void emptyAndNullInputsBlockNothing() {
        assertFalse(AbpFilter.parse(null).blocks("https://a.com/x", "a.com", "b.com", AbpFilter.T_SCRIPT));
        assertFalse(AbpFilter.parse("").blocks("https://a.com/x", "a.com", "b.com", AbpFilter.T_SCRIPT));
        assertEquals("", AbpFilter.parse("").cosmeticCss("a.com"));
        assertEquals(0, AbpFilter.parse("").totalRuleCount());
    }

    @Test
    public void headerVersionAndCounts() {
        AbpFilter x = f("||ads.example.com^", "@@||ok.example.com^", "example.com##.ad", "/re.*gex/", "||a.com^$popup");
        assertTrue(x.headerOk());
        assertEquals("123", x.version());
        assertEquals(1, x.networkRuleCount());
        assertEquals(1, x.allowRuleCount());
        assertEquals(1, x.cosmeticRuleCount());
        assertEquals(2, x.skippedCount()); // biểu thức chính quy và popup
        assertEquals(3, x.totalRuleCount());
    }

    @Test
    public void healthyNeedsHeaderAndEnoughRules() {
        StringBuilder many = new StringBuilder("[Adblock Plus 2.0]\n");
        for (int i = 0; i < AbpFilter.MIN_RULES; i++) many.append("||h").append(i).append(".example.com^\n");
        assertTrue(AbpFilter.parse(many.toString()).isHealthy());
        // thiếu một quy tắc
        StringBuilder less = new StringBuilder("[Adblock Plus 2.0]\n");
        for (int i = 0; i < AbpFilter.MIN_RULES - 1; i++) less.append("||h").append(i).append(".example.com^\n");
        assertFalse(AbpFilter.parse(less.toString()).isHealthy());
        // đủ quy tắc nhưng không có dòng tiêu đề (ví dụ trang HTML báo lỗi)
        assertFalse(AbpFilter.parse(many.toString().replace("[Adblock Plus 2.0]", "<html>")).isHealthy());
    }

    @Test
    public void headerAcceptsBomAndWindowsLineEndings() {
        AbpFilter x = AbpFilter.parse("\uFEFF[Adblock Plus 2.0]\r\n||ads.example.com^\r\nexample.com##.ad\r\n");
        assertTrue(x.headerOk());
        assertEquals(1, x.networkRuleCount());
        assertEquals(1, x.cosmeticRuleCount());
        assertTrue(blocks(x, "https://ads.example.com/a.js", "site.com"));
    }

    @Test
    public void commentsAndBlankLinesAreIgnored() {
        AbpFilter x = f("! comment ||ads.example.com^", "", "   ", "[Adblock Plus 2.0]");
        assertEquals(0, x.totalRuleCount());
        assertEquals(0, x.skippedCount());
    }

    // ---------------------------------------------------------------- mẫu ||

    @Test
    public void hostAnchorMatchesHostAndSubdomains() {
        AbpFilter x = f("||ads.example.com^");
        assertTrue(blocks(x, "https://ads.example.com/a.js", "site.com"));
        assertTrue(blocks(x, "https://sub.ads.example.com/a.js", "site.com"));
        assertTrue(blocks(x, "http://ads.example.com", "site.com"));
        assertTrue(blocks(x, "https://ads.example.com:8080/a.js", "site.com"));
        assertFalse(blocks(x, "https://example.com/a.js", "site.com"));
        assertFalse(blocks(x, "https://badads.example.com/a.js", "site.com"));
        assertFalse(blocks(x, "https://ads.example.com.evil.net/a.js", "site.com"));
        assertFalse(blocks(x, "https://site.com/?u=ads.example.com", "site.com"));
    }

    @Test
    public void hostAnchorWithPath() {
        AbpFilter x = f("||cdn.example.com/images/banner/");
        assertTrue(blocks(x, "https://cdn.example.com/images/banner/1.png", "a.com", AbpFilter.T_IMAGE));
        assertFalse(blocks(x, "https://cdn.example.com/images/logo.png", "a.com", AbpFilter.T_IMAGE));
        assertFalse(blocks(x, "https://other.com/cdn.example.com/images/banner/1.png", "a.com", AbpFilter.T_IMAGE));
    }

    @Test
    public void hostAnchorWithStarAfterHost() {
        AbpFilter x = f("||ghien.lat^*.gif$image");
        assertTrue(blocks(x, "https://ghien.lat/a/b/c.gif", "p.com", AbpFilter.T_IMAGE));
        assertFalse(blocks(x, "https://ghien.lat/a/b/c.png", "p.com", AbpFilter.T_IMAGE));
        assertFalse(blocks(x, "https://ghien.lat/a/c.gif", "p.com", AbpFilter.T_SCRIPT));
    }

    @Test
    public void hostAnchorWithoutSeparatorStillNeedsWholeLabel() {
        AbpFilter x = f("||nhipcau.vn/*gafin$script");
        assertTrue(blocks(x, "https://nhipcau.vn/js/gafin.js", "p.com"));
        assertTrue(blocks(x, "https://www.nhipcau.vn/a/gafin", "p.com"));
        assertFalse(blocks(x, "https://xnhipcau.vn/js/gafin.js", "p.com"));
    }

    @Test
    public void starRightAfterHostDoesNotFreezeTheHostLabel() {
        AbpFilter x = f("||foo.bar*x");
        assertTrue(blocks(x, "https://foo.barz.com/x", "p.com"));
        assertTrue(blocks(x, "https://foo.bar/x", "p.com"));
        assertTrue(blocks(x, "https://www.foo.barzzz.net/aax", "p.com"));
        assertFalse(blocks(x, "https://foo.bar.com/y", "p.com"));
    }

    @Test
    public void hostAnchorWithIpAndPort() {
        AbpFilter x = f("||203.0.113.5^");
        assertTrue(blocks(x, "http://203.0.113.5/a.js", "p.com"));
        assertTrue(blocks(x, "http://203.0.113.5:8080/a.js", "p.com"));
        assertFalse(blocks(x, "http://1203.0.113.5/a.js", "p.com"));
    }

    // ---------------------------------------------------------------- mẫu thường, |, ^, *

    @Test
    public void plainSubstringPattern() {
        AbpFilter x = f("/ads/popup_");
        assertTrue(blocks(x, "https://a.com/ads/popup_1.js", "b.com"));
        assertTrue(blocks(x, "https://a.com/x/ads/popup_big", "b.com"));
        assertFalse(blocks(x, "https://a.com/ads/popup", "b.com"));
    }

    @Test
    public void wildcardInTheMiddle() {
        AbpFilter x = f("/ads/*.gif");
        assertTrue(blocks(x, "https://a.com/ads/banner.gif", "b.com", AbpFilter.T_IMAGE));
        assertTrue(blocks(x, "https://a.com/ads/x/y/banner.gif", "b.com", AbpFilter.T_IMAGE));
        assertFalse(blocks(x, "https://a.com/ads/banner.png", "b.com", AbpFilter.T_IMAGE));
        assertFalse(blocks(x, "https://a.com/other/banner.gif", "b.com", AbpFilter.T_IMAGE));
    }

    @Test
    public void startAnchor() {
        AbpFilter x = f("|https://track.example.com/");
        assertTrue(blocks(x, "https://track.example.com/p.gif", "b.com", AbpFilter.T_IMAGE));
        assertFalse(blocks(x, "http://track.example.com/p.gif", "b.com", AbpFilter.T_IMAGE));
        assertFalse(blocks(x, "https://a.com/?u=https://track.example.com/", "b.com", AbpFilter.T_IMAGE));
    }

    @Test
    public void endAnchor() {
        AbpFilter x = f("/banner.swf|");
        assertTrue(blocks(x, "https://a.com/x/banner.swf", "b.com", AbpFilter.T_OTHER));
        assertFalse(blocks(x, "https://a.com/x/banner.swf?v=1", "b.com", AbpFilter.T_OTHER));
        assertFalse(blocks(x, "https://a.com/x/banner.swf/more", "b.com", AbpFilter.T_OTHER));
    }

    @Test
    public void bothAnchors() {
        AbpFilter x = f("|https://a.com/x|");
        assertTrue(blocks(x, "https://a.com/x", "b.com"));
        assertFalse(blocks(x, "https://a.com/x/", "b.com"));
        assertFalse(blocks(x, "https://a.com/xy", "b.com"));
    }

    @Test
    public void separatorMatchesSymbolsAndEnd() {
        AbpFilter x = f("||example.com^");
        assertTrue(blocks(x, "https://example.com/", "b.com"));
        assertTrue(blocks(x, "https://example.com?x=1", "b.com"));
        assertTrue(blocks(x, "https://example.com", "b.com"));
        assertFalse(blocks(x, "https://example.company/", "b.com"));
        assertFalse(blocks(x, "https://example.com-x.net/", "b.com"));
        AbpFilter y = f("/ad^");
        assertTrue(blocks(y, "https://a.com/ad", "b.com"));
        assertTrue(blocks(y, "https://a.com/ad/x", "b.com"));
        assertTrue(blocks(y, "https://a.com/ad?x=1", "b.com"));
        assertFalse(blocks(y, "https://a.com/add", "b.com"));
        assertFalse(blocks(y, "https://a.com/ad_x", "b.com"));
        assertFalse(blocks(y, "https://a.com/ad-x", "b.com"));
        assertFalse(blocks(y, "https://a.com/ad.js", "b.com"));
        assertFalse(blocks(y, "https://a.com/ad%20x", "b.com"));
    }

    @Test
    public void matchingIsCaseInsensitive() {
        AbpFilter x = f("||ADS.Example.com/Banner");
        assertTrue(blocks(x, "https://Ads.EXAMPLE.com/BANNER.js", "b.com"));
    }

    @Test
    public void leadingStarCancelsAnchorAndTrailingStarIsIgnored() {
        AbpFilter x = f("|*/ads/*");
        assertTrue(blocks(x, "https://a.com/ads/x", "b.com"));
        AbpFilter y = f("||*ads.example.com^");
        assertTrue(blocks(y, "https://xads.example.com/p", "b.com"));
    }

    @Test
    public void manyStarsDoNotBlowUp() {
        AbpFilter x = f("/a*a*a*a*a*a*a*b/");
        StringBuilder u = new StringBuilder("https://x.com/");
        for (int i = 0; i < 400; i++) u.append('a');
        long t0 = System.nanoTime();
        assertFalse(blocks(x, u.toString(), "b.com"));
        assertTrue("khớp quá chậm", (System.nanoTime() - t0) / 1000000 < 2000);
    }

    // ---------------------------------------------------------------- tùy chọn

    @Test
    public void typeOptionRestrictsRule() {
        AbpFilter x = f("||cdn.example.com^$image");
        assertTrue(blocks(x, "https://cdn.example.com/a", "b.com", AbpFilter.T_IMAGE));
        assertFalse(blocks(x, "https://cdn.example.com/a", "b.com", AbpFilter.T_SCRIPT));
        assertFalse(blocks(x, "https://cdn.example.com/a", "b.com", AbpFilter.T_XHR));
    }

    @Test
    public void severalTypes() {
        AbpFilter x = f("||cdn.example.com^$script,image");
        assertTrue(blocks(x, "https://cdn.example.com/a", "b.com", AbpFilter.T_IMAGE));
        assertTrue(blocks(x, "https://cdn.example.com/a", "b.com", AbpFilter.T_SCRIPT));
        assertFalse(blocks(x, "https://cdn.example.com/a", "b.com", AbpFilter.T_STYLESHEET));
    }

    @Test
    public void negatedType() {
        AbpFilter x = f("||cdn.example.com^$~image");
        assertTrue(blocks(x, "https://cdn.example.com/a", "b.com", AbpFilter.T_SCRIPT));
        assertFalse(blocks(x, "https://cdn.example.com/a", "b.com", AbpFilter.T_IMAGE));
    }

    @Test
    public void typeAliases() {
        assertTrue(blocks(f("||a.example.com^$xhr"), "https://a.example.com/x", "b.com", AbpFilter.T_XHR));
        assertTrue(blocks(f("||a.example.com^$css"), "https://a.example.com/x", "b.com", AbpFilter.T_STYLESHEET));
        assertTrue(blocks(f("||a.example.com^$frame"), "https://a.example.com/x", "b.com", AbpFilter.T_SUBDOCUMENT));
        assertTrue(blocks(f("||a.example.com^$media"), "https://a.example.com/x", "b.com", AbpFilter.T_MEDIA));
        assertTrue(blocks(f("||a.example.com^$font"), "https://a.example.com/x", "b.com", AbpFilter.T_FONT));
        assertTrue(blocks(f("||a.example.com^$ping"), "https://a.example.com/x", "b.com", AbpFilter.T_OTHER));
    }

    @Test
    public void unknownGuessedTypeMatchesOnlyIfAnyBitOverlaps() {
        AbpFilter x = f("||a.example.com^$script");
        int guess = AbpFilter.T_SCRIPT | AbpFilter.T_XHR | AbpFilter.T_OTHER;
        assertTrue(blocks(x, "https://a.example.com/x", "b.com", guess));
        AbpFilter y = f("||a.example.com^$image");
        assertFalse(blocks(y, "https://a.example.com/x", "b.com", guess));
        AbpFilter z = f("||a.example.com^$~script");
        assertTrue("còn bit khác nên vẫn khớp", blocks(z, "https://a.example.com/x", "b.com", guess));
    }

    @Test
    public void thirdPartyOption() {
        AbpFilter x = f("||t.example.com^$third-party");
        assertTrue(blocks(x, "https://t.example.com/a.js", "site.com"));
        assertFalse(blocks(x, "https://t.example.com/a.js", "example.com"));
        assertFalse(blocks(x, "https://t.example.com/a.js", "www.example.com"));
        assertFalse("không biết trang nào thì không đoán", blocks(x, "https://t.example.com/a.js", ""));
        AbpFilter y = f("||t.example.com^$~third-party");
        assertFalse(blocks(y, "https://t.example.com/a.js", "site.com"));
        assertTrue(blocks(y, "https://t.example.com/a.js", "example.com"));
        assertFalse(blocks(y, "https://t.example.com/a.js", ""));
    }

    @Test
    public void firstPartyAliasesAndThreeP() {
        assertTrue(blocks(f("||t.example.com^$3p"), "https://t.example.com/a.js", "site.com"));
        assertTrue(blocks(f("||t.example.com^$1p"), "https://t.example.com/a.js", "example.com"));
        assertFalse(blocks(f("||t.example.com^$1p"), "https://t.example.com/a.js", "site.com"));
        assertTrue(blocks(f("||t.example.com^$~1p"), "https://t.example.com/a.js", "site.com"));
    }

    @Test
    public void thirdPartyUsesRegistrableDomain() {
        AbpFilter x = f("||cdn.news.com.vn^$third-party");
        assertFalse(blocks(x, "https://cdn.news.com.vn/a.js", "www.news.com.vn"));
        assertTrue(blocks(x, "https://cdn.news.com.vn/a.js", "other.com.vn"));
        assertEquals("example.com", AbpFilter.baseDomain("a.b.example.com"));
        assertEquals("news.com.vn", AbpFilter.baseDomain("www.news.com.vn"));
        assertEquals("bbc.co.uk", AbpFilter.baseDomain("m.bbc.co.uk"));
        assertEquals("example.com", AbpFilter.baseDomain("example.com"));
        assertEquals("localhost", AbpFilter.baseDomain("localhost"));
        assertEquals("192.168.1.5", AbpFilter.baseDomain("192.168.1.5"));
        assertEquals("example.com", AbpFilter.baseDomain("example.com."));
        assertEquals("", AbpFilter.baseDomain(null));
        assertTrue(AbpFilter.sameSite("a.example.com", "b.example.com"));
        assertFalse(AbpFilter.sameSite("a.example.com", "example.org"));
    }

    @Test
    public void domainOptionIncludeAndExclude() {
        AbpFilter x = f("/ads/*$script,domain=a.com|b.com");
        assertTrue(blocks(x, "https://cdn.net/ads/x.js", "a.com"));
        assertTrue(blocks(x, "https://cdn.net/ads/x.js", "www.b.com"));
        assertFalse(blocks(x, "https://cdn.net/ads/x.js", "c.com"));
        assertFalse(blocks(x, "https://cdn.net/ads/x.js", "xa.com"));
        assertFalse("không biết trang nào thì không áp dụng", blocks(x, "https://cdn.net/ads/x.js", ""));
        AbpFilter y = f("/ads/*$script,domain=~a.com|~b.com");
        assertFalse(blocks(y, "https://cdn.net/ads/x.js", "a.com"));
        assertFalse(blocks(y, "https://cdn.net/ads/x.js", "sub.b.com"));
        assertTrue(blocks(y, "https://cdn.net/ads/x.js", "c.com"));
        assertTrue(blocks(y, "https://cdn.net/ads/x.js", ""));
        AbpFilter z = f("/ads/*$script,domain=a.com|~sub.a.com");
        assertTrue(blocks(z, "https://cdn.net/ads/x.js", "a.com"));
        assertFalse(blocks(z, "https://cdn.net/ads/x.js", "sub.a.com"));
        assertFalse(blocks(z, "https://cdn.net/ads/x.js", "x.sub.a.com"));
    }

    @Test
    public void domainWildcardTld() {
        AbpFilter x = f("/ads/*$script,domain=film.*");
        assertTrue(blocks(x, "https://cdn.net/ads/x.js", "film.com"));
        assertTrue(blocks(x, "https://cdn.net/ads/x.js", "www.film.vn"));
        assertFalse(blocks(x, "https://cdn.net/ads/x.js", "myfilm.com"));
    }

    @Test
    public void emptyPatternWithDomainBlocksTypeOnThatSite() {
        AbpFilter x = f("$script,domain=a.com");
        assertTrue(blocks(x, "https://cdn.net/x.js", "a.com"));
        assertFalse(blocks(x, "https://cdn.net/x.js", "b.com"));
        assertFalse(blocks(x, "https://cdn.net/x.png", "a.com", AbpFilter.T_IMAGE));
    }

    @Test
    public void emptyUnrestrictedRuleIsRejected() {
        AbpFilter x = f("$important", "*", "$~third-party", "||", "|", "$script", "$third-party", "$script,domain=~a.com", "||$image");
        assertEquals(0, x.networkRuleCount());
        assertEquals(9, x.skippedCount());
        assertFalse(blocks(x, "https://a.com/x", "b.com"));
        assertFalse(blocks(x, "https://a.com/x", "b.com", AbpFilter.T_IMAGE));
        assertFalse(blocks(x, "https://a.com/x", "a.com"));
    }

    @Test
    public void unsupportedOptionsSkipTheWholeRule() {
        AbpFilter x = f("||a.example.com^$popup", "||b.example.com^$csp=script-src 'none'", "||c.example.com^$rewrite=abp-resource:blank-js",
                "||d.example.com^$redirect=noopjs", "||e.example.com^$removeparam=utm", "||f.example.com^$match-case",
                "||g.example.com^$denyallow=x.com", "||h.example.com^$script,badopt");
        assertEquals(0, x.networkRuleCount());
        assertEquals(8, x.skippedCount());
        assertFalse(blocks(x, "https://a.example.com/x", "p.com"));
        assertFalse(blocks(x, "https://h.example.com/x", "p.com"));
    }

    @Test
    public void regexRulesAreSkipped() {
        AbpFilter x = f("/^https:\\/\\/[a-z]{3,}\\.com\\/$/$xmlhttprequest,third-party", "/ads/", "/banner\\d+/");
        assertEquals(0, x.networkRuleCount());
        assertEquals(3, x.skippedCount());
    }

    @Test
    public void dollarInsidePatternIsNotAnOptionSeparator() {
        AbpFilter x = f("/x$y/z");
        assertEquals(1, x.networkRuleCount());
        assertTrue(blocks(x, "https://a.com/x$y/z", "b.com"));
    }

    // ---------------------------------------------------------------- ngoại lệ và important

    @Test
    public void exceptionOverridesBlock() {
        AbpFilter x = f("||ads.example.com^", "@@||ads.example.com/ok/");
        assertTrue(blocks(x, "https://ads.example.com/bad.js", "p.com"));
        assertFalse(blocks(x, "https://ads.example.com/ok/a.js", "p.com"));
    }

    @Test
    public void exceptionRespectsItsOwnOptions() {
        AbpFilter x = f("||ads.example.com^", "@@||ads.example.com^$script,domain=good.com");
        assertFalse(blocks(x, "https://ads.example.com/a.js", "good.com", AbpFilter.T_SCRIPT));
        assertTrue(blocks(x, "https://ads.example.com/a.js", "good.com", AbpFilter.T_IMAGE));
        assertTrue(blocks(x, "https://ads.example.com/a.js", "bad.com", AbpFilter.T_SCRIPT));
    }

    @Test
    public void importantBeatsException() {
        AbpFilter x = f("||ads.example.com^$important", "@@||ads.example.com^");
        assertTrue(blocks(x, "https://ads.example.com/a.js", "p.com"));
    }

    @Test
    public void importantRuleFoundEvenIfAnotherMatchesFirst() {
        AbpFilter x = f("||ads.example.com^", "||ads.example.com/a.js$important", "@@||ads.example.com^");
        assertTrue(blocks(x, "https://ads.example.com/a.js", "p.com"));
        assertFalse(blocks(x, "https://ads.example.com/b.js", "p.com"));
    }

    @Test
    public void documentExceptionWhitelistsWholeSite() {
        AbpFilter x = f("||ads.example.com^", "example.org##.ad", "@@||example.org^$document");
        assertFalse(blocks(x, "https://ads.example.com/a.js", "example.org"));
        assertFalse(blocks(x, "https://ads.example.com/a.js", "www.example.org"));
        assertTrue(blocks(x, "https://ads.example.com/a.js", "other.org"));
        assertEquals("", x.cosmeticCss("example.org"));
    }

    @Test
    public void mainFrameIsNeverBlocked() {
        AbpFilter x = f("||ads.example.com^");
        assertFalse(blocks(x, "https://ads.example.com/", "ads.example.com", AbpFilter.T_DOCUMENT));
    }

    @Test
    public void nullAndEmptyArgumentsAreSafe() {
        AbpFilter x = f("||ads.example.com^");
        assertFalse(x.blocks(null, "ads.example.com", "p.com", AbpFilter.T_SCRIPT));
        assertFalse(x.blocks("https://ads.example.com/a", null, "p.com", AbpFilter.T_SCRIPT));
        assertFalse(x.blocks("https://ads.example.com/a", "", "p.com", AbpFilter.T_SCRIPT));
        assertTrue(x.blocks("https://ads.example.com/a", "ads.example.com", null, AbpFilter.T_SCRIPT));
    }

    // ---------------------------------------------------------------- đoán loại tài nguyên

    @Test
    public void guessTypeFromExtension() {
        assertEquals(AbpFilter.T_SCRIPT, AbpFilter.guessType("https://a.com/x.js?v=2", null, false));
        assertEquals(AbpFilter.T_SCRIPT, AbpFilter.guessType("https://a.com/x.mjs", "*/*", false));
        assertEquals(AbpFilter.T_STYLESHEET, AbpFilter.guessType("https://a.com/x.css#h", "*/*", false));
        assertEquals(AbpFilter.T_IMAGE, AbpFilter.guessType("https://a.com/x.PNG", null, false));
        assertEquals(AbpFilter.T_IMAGE, AbpFilter.guessType("https://a.com/x.webp", null, false));
        assertEquals(AbpFilter.T_FONT, AbpFilter.guessType("https://a.com/x.woff2", null, false));
        assertEquals(AbpFilter.T_MEDIA, AbpFilter.guessType("https://a.com/x.mp4", null, false));
        assertEquals(AbpFilter.T_MEDIA, AbpFilter.guessType("https://a.com/x.m3u8", null, false));
        assertEquals(AbpFilter.T_SUBDOCUMENT, AbpFilter.guessType("https://a.com/x.html", null, false));
        assertEquals(AbpFilter.T_XHR | AbpFilter.T_OTHER, AbpFilter.guessType("https://a.com/x.json", null, false));
    }

    @Test
    public void guessTypeFromAcceptWhenNoExtension() {
        assertEquals(AbpFilter.T_IMAGE, AbpFilter.guessType("https://a.com/pixel?id=1", "image/avif,image/webp,*/*;q=0.8", false));
        assertEquals(AbpFilter.T_SUBDOCUMENT, AbpFilter.guessType("https://a.com/frame", "text/html,application/xhtml+xml", false));
        assertEquals(AbpFilter.T_STYLESHEET, AbpFilter.guessType("https://a.com/style", "text/css,*/*;q=0.1", false));
        assertEquals(AbpFilter.T_SCRIPT, AbpFilter.guessType("https://a.com/lib", "application/javascript", false));
        assertEquals(AbpFilter.T_MEDIA, AbpFilter.guessType("https://a.com/v", "video/mp4", false));
        assertEquals(AbpFilter.T_FONT, AbpFilter.guessType("https://a.com/f", "font/woff2", false));
    }

    @Test
    public void guessTypeUnknownAndMainFrame() {
        int unknown = AbpFilter.T_SCRIPT | AbpFilter.T_XHR | AbpFilter.T_OTHER;
        assertEquals(unknown, AbpFilter.guessType("https://a.com/api/get", "*/*", false));
        assertEquals(unknown, AbpFilter.guessType("https://a.com/api/get", null, false));
        assertEquals(unknown, AbpFilter.guessType(null, null, false));
        assertEquals(AbpFilter.T_DOCUMENT, AbpFilter.guessType("https://a.com/x.js", "*/*", true));
        // dấu chấm ở tên miền hay ở thư mục trên không phải đuôi tệp
        assertEquals(unknown, AbpFilter.guessType("https://a.com/dir.v2/get", "*/*", false));
        assertEquals(unknown, AbpFilter.guessType("https://a.com", "*/*", false));
    }

    // ---------------------------------------------------------------- ẩn phần tử

    @Test
    public void genericCosmeticRule() {
        AbpFilter x = f("##.ad-banner", "###top-ad");
        String css = x.cosmeticCss("any.com");
        assertTrue(css.contains(".ad-banner{display:none!important}"));
        assertTrue(css.contains("#top-ad{display:none!important}"));
        assertEquals(2, x.cosmeticRuleCount());
    }

    @Test
    public void domainSpecificCosmeticRule() {
        AbpFilter x = f("a.com,b.org##.promo", "c.net###box");
        assertTrue(x.cosmeticCss("a.com").contains(".promo{display:none!important}"));
        assertTrue(x.cosmeticCss("www.a.com").contains(".promo{"));
        assertTrue(x.cosmeticCss("b.org").contains(".promo{"));
        assertEquals("", x.cosmeticCss("other.com"));
        assertEquals("", x.cosmeticCss("xa.com"));
        assertTrue(x.cosmeticCss("c.net").contains("#box{"));
        assertFalse(x.cosmeticCss("c.net").contains(".promo"));
    }

    @Test
    public void cosmeticRuleWithExcludedDomain() {
        AbpFilter x = f("~good.com##.ad", "a.com,~sub.a.com##.promo");
        assertTrue(x.cosmeticCss("other.com").contains(".ad{"));
        assertEquals("", x.cosmeticCss("good.com"));
        assertEquals("", x.cosmeticCss("www.good.com"));
        assertTrue(x.cosmeticCss("a.com").contains(".promo{"));
        assertFalse(x.cosmeticCss("sub.a.com").contains(".promo"));
        assertTrue(x.cosmeticCss("sub.a.com").contains(".ad{"));
    }

    @Test
    public void cosmeticExceptions() {
        AbpFilter x = f("##.ad-space", "##.keep-hidden", "good.com#@#.ad-space", "a.com##.only", "#@#.only");
        String good = x.cosmeticCss("good.com");
        assertFalse(good.contains(".ad-space"));
        assertTrue(good.contains(".keep-hidden"));
        assertTrue(x.cosmeticCss("other.com").contains(".ad-space"));
        assertEquals("", x.cosmeticCss("a.com").replace(".ad-space{display:none!important}\n", "").replace(".keep-hidden{display:none!important}\n", ""));
    }

    @Test
    public void genericHideException() {
        AbpFilter x = f("##.ad", "a.com##.promo", "@@||a.com^$generichide");
        String css = x.cosmeticCss("a.com");
        assertFalse(css.contains(".ad{"));
        assertTrue("quy tắc riêng cho trang vẫn dùng", css.contains(".promo{"));
        assertTrue(x.cosmeticCss("b.com").contains(".ad{"));
        assertFalse(x.cosmeticCss("www.a.com").contains(".ad{"));
    }

    @Test
    public void elemHideExceptionTurnsAllCosmeticOff() {
        AbpFilter x = f("##.ad", "a.com##.promo", "@@||a.com^$elemhide");
        assertEquals("", x.cosmeticCss("a.com"));
        assertTrue(x.cosmeticCss("b.com").contains(".ad{"));
    }

    @Test
    public void extendedSelectorsAreSkipped() {
        AbpFilter x = f("a.com##div:-abp-has(.x)", "a.com##div:has-text(Quảng cáo)", "a.com##div:xpath(//a)",
                "a.com##.x:matches-css(width: 1px)", "a.com#?#div:-abp-contains(x)", "a.com#$#body { overflow: auto }",
                "a.com#%#//scriptlet('abort-on-property-read', 'x')", "a.com##.y:style(color:red)", "a.com##.z:contains(a)");
        assertEquals(0, x.cosmeticRuleCount());
        assertEquals(9, x.skippedCount());
        assertEquals("", x.cosmeticCss("a.com"));
    }

    @Test
    public void standardPseudoClassesAreKept() {
        AbpFilter x = f("a.com##div:not(.keep) > .ad", "a.com##li:nth-child(2)", "a.com##a[href^=\"http://x.com/\"]",
                "a.com##div:has(> .sponsor)");
        assertEquals(4, x.cosmeticRuleCount());
        String css = x.cosmeticCss("a.com");
        assertTrue(css.contains("div:not(.keep) > .ad{display:none!important}"));
        assertTrue(css.contains("a[href^=\"http://x.com/\"]{"));
        assertTrue(css.contains("div:has(> .sponsor){"));
    }

    @Test
    public void selectorsThatCouldBreakOutOfTheRuleAreSkipped() {
        AbpFilter x = f("a.com##.x{color:red}", "a.com##.y}body{display:none", "a.com##.z/*", "a.com##<script>");
        assertEquals(0, x.cosmeticRuleCount());
        assertEquals(4, x.skippedCount());
    }

    @Test
    public void eachSelectorIsItsOwnRuleSoOneBadOneDoesNotBreakOthers() {
        AbpFilter x = f("a.com##.ok1", "a.com##div[", "a.com##.ok2");
        String css = x.cosmeticCss("a.com");
        assertEquals(3, css.split("\n").length);
        assertTrue(css.contains(".ok1{display:none!important}\n"));
        assertTrue(css.contains("div[{display:none!important}\n"));
        assertTrue(css.contains(".ok2{display:none!important}\n"));
    }

    @Test
    public void duplicateSelectorsAppearOnce() {
        AbpFilter x = f("##.ad", "a.com##.ad", "a.com,b.com##.ad");
        assertEquals(1, x.cosmeticCss("a.com").split("\n").length);
    }

    @Test
    public void cosmeticDomainWildcardTld() {
        AbpFilter x = f("film.*##.pop");
        assertTrue(x.cosmeticCss("film.com").contains(".pop{"));
        assertTrue(x.cosmeticCss("www.film.vn").contains(".pop{"));
        assertEquals("", x.cosmeticCss("myfilm.com"));
    }

    @Test
    public void hashInsideNetworkRuleIsNotCosmetic() {
        AbpFilter x = f("||example.com/page#/ads");
        assertEquals(1, x.networkRuleCount());
        assertEquals(0, x.cosmeticRuleCount());
        AbpFilter y = f("/path/##/foo");
        assertEquals(0, y.cosmeticRuleCount());
    }

    @Test
    public void cosmeticCssHandlesBadHostAndCase() {
        AbpFilter x = f("A.com##.ad");
        assertEquals("", x.cosmeticCss(null));
        assertEquals("", x.cosmeticCss(""));
        assertTrue(x.cosmeticCss("WWW.A.COM").contains(".ad{"));
    }

    @Test
    public void braceInSelectorSkipsEvenWhenAlone() {
        AbpFilter x = f("a.com##.x{", "a.com##.y}");
        assertEquals(0, x.cosmeticRuleCount());
        assertEquals(2, x.skippedCount());
    }

    @Test
    public void unsupportedOptionVariantsAreSkipped() {
        AbpFilter x = f("||a.example.com^$~important", "||b.example.com^$generichide", "||c.example.com^$elemhide",
                "||d.example.com^$document", "||e.example.com^$script=1", "||f.example.com^$~domain=x.com");
        assertEquals(0, x.networkRuleCount());
        assertEquals(6, x.skippedCount());
        assertFalse(blocks(x, "https://b.example.com/x", "p.com"));
        assertFalse(blocks(x, "https://c.example.com/x", "p.com"));
        assertFalse(blocks(x, "https://d.example.com/x", "p.com"));
    }

    @Test
    public void exceptionOnHostWithoutDotIsSkipped() {
        AbpFilter x = f("@@||localhost^$generichide", "@@||example.^$document");
        assertEquals(0, x.allowRuleCount());
        assertEquals(2, x.skippedCount());
    }

    @Test
    public void trailingStarCancelsRightAnchor() {
        AbpFilter x = f("/foo*|");
        assertTrue(blocks(x, "https://a.com/foobar/baz", "p.com"));
        AbpFilter y = f("|https://a.com/x*|");
        assertTrue(blocks(y, "https://a.com/xyz/1", "p.com"));
    }

    @Test
    public void pipeInTheMiddleOfPatternIsNotGuessed() {
        AbpFilter x = f("/a|b");
        assertEquals(0, x.networkRuleCount());
        assertEquals(1, x.skippedCount());
    }

    @Test
    public void domainOptionWithOnlyStarDoesNothingAndDoesNotCrash() {
        AbpFilter x = f("/ads/*$script,domain=*", "/ads/*$script,domain=.*");
        assertFalse(blocks(x, "https://cdn.net/ads/x.js", "a.com"));
        assertFalse(blocks(x, "https://cdn.net/ads/x.js", ""));
    }

    @Test
    public void hostAnchorStartsOnlyAtLabelBoundaryForNonIndexedRules() {
        AbpFilter x = f("||ads*.example.com^");
        assertTrue(blocks(x, "https://ads1.example.com/a", "p.com"));
        assertTrue(blocks(x, "https://www.ads1.example.com/a", "p.com"));
        assertFalse(blocks(x, "https://badads1.example.com/a", "p.com"));
    }

    @Test
    public void hostAnchorDoesNotLookIntoTheQueryString() {
        AbpFilter x = f("||tracker*.net^");
        assertTrue(blocks(x, "https://tracker1.net/p", "p.com"));
        assertFalse(blocks(x, "https://site.com?u=x.tracker1.net/p", "p.com"));
        assertFalse(blocks(x, "https://site.com#x.tracker1.net/p", "p.com"));
    }

    @Test
    public void hostAnchorWithEndAnchorOnly() {
        AbpFilter x = f("||example.com/x|");
        assertTrue(blocks(x, "https://example.com/x", "p.com"));
        assertTrue(blocks(x, "https://www.example.com/x", "p.com"));
        assertFalse(blocks(x, "https://example.com/x/y", "p.com"));
        assertFalse(blocks(x, "https://example.com/x?1", "p.com"));
    }

    @Test
    public void baseDomainEdgeCases() {
        assertEquals("com.vn", AbpFilter.baseDomain("com.vn"));
        assertEquals("net.org", AbpFilter.baseDomain("shop.net.org"));
        assertEquals("a.vn", AbpFilter.baseDomain("a.vn"));
        assertEquals("shop.com.vn", AbpFilter.baseDomain("x.shop.com.vn"));
    }

    @Test
    public void acceptHeaderPrefersHtmlOverImageForFrames() {
        assertEquals(AbpFilter.T_SUBDOCUMENT, AbpFilter.guessType("https://a.com/f",
                "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8", false));
    }

    // ---------------------------------------------------------------- kiểm tra bản tải về

    private static String listOf(int rules, boolean header) {
        StringBuilder sb = new StringBuilder(header ? "[Adblock Plus 2.0]\n" : "<html>404</html>\n");
        for (int i = 0; i < rules; i++) sb.append("||h").append(i).append(".example.com^\n");
        return sb.toString();
    }

    @Test
    public void parseCheckedAcceptsFullList() throws Exception {
        AbpFilter x = AbpFilter.parseChecked(listOf(AbpFilter.MIN_RULES, true));
        assertEquals(AbpFilter.MIN_RULES, x.totalRuleCount());
    }

    @Test(expected = java.io.IOException.class)
    public void parseCheckedRejectsTooFewRules() throws Exception {
        AbpFilter.parseChecked(listOf(AbpFilter.MIN_RULES - 1, true));
    }

    @Test(expected = java.io.IOException.class)
    public void parseCheckedRejectsErrorPage() throws Exception {
        AbpFilter.parseChecked(listOf(AbpFilter.MIN_RULES + 50, false));
    }

    @Test(expected = java.io.IOException.class)
    public void parseCheckedRejectsEmpty() throws Exception {
        AbpFilter.parseChecked("");
    }

    // ---------------------------------------------------------------- JS

    @Test
    public void jsQuoteEscapesEverythingDangerous() {
        assertEquals("'abc'", AbpFilter.jsQuote("abc"));
        assertEquals("'a\\'b'", AbpFilter.jsQuote("a'b"));
        assertEquals("'a\\\\b'", AbpFilter.jsQuote("a\\b"));
        assertEquals("'a\\nb\\rc'", AbpFilter.jsQuote("a\nb\rc"));
        assertEquals("'\\u2028\\u2029'", AbpFilter.jsQuote("\u2028\u2029"));
        assertEquals("'\\x3c/script>'", AbpFilter.jsQuote("</script>"));
        assertEquals("'\\x00\\x1f'", AbpFilter.jsQuote("\u0000\u001f"));
        assertEquals("'\"q\" \u00e0'", AbpFilter.jsQuote("\"q\" \u00e0"));
        assertEquals("''", AbpFilter.jsQuote(""));
    }

    @Test
    public void cosmeticJsIsEmptyWithoutRules() {
        assertEquals("", f("a.com##.ad").cosmeticJs("b.com"));
    }

    @Test
    public void cosmeticJsEmbedsQuotedCss() {
        String js = f("a.com##a[title='x']").cosmeticJs("a.com");
        assertTrue(js.startsWith("(function(){"));
        assertTrue(js.contains("__mocAbpCss"));
        assertTrue(js.contains("a[title=\\'x\\']{display:none!important}\\n"));
        assertFalse(js.contains("\n"));
    }
}
