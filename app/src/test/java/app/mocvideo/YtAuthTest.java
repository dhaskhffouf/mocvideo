package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class YtAuthTest {
    @Test
    public void sha1MatchesKnownValues() {
        assertEquals("da39a3ee5e6b4b0d3255bfef95601890afd80709", YtAuth.sha1Hex(""));
        assertEquals("9e5071f149fc514366f78b22d1a169786d40ed32",
                YtAuth.sha1Hex("1700000000 abc123 https://www.youtube.com"));
    }

    @Test
    public void cookieValueFindsExactNameOnly() {
        String c = "VISITOR=v1; __Secure-3PAPISID=third; SAPISID=main; X=SAPISID=fake";
        assertEquals("main", YtAuth.cookieValue(c, "SAPISID"));
        assertEquals("third", YtAuth.cookieValue(c, "__Secure-3PAPISID"));
        assertNull(YtAuth.cookieValue(c, "__Secure-1PAPISID"));
        assertNull(YtAuth.cookieValue(c, "APISID"));
        assertNull(YtAuth.cookieValue(null, "SAPISID"));
        assertNull(YtAuth.cookieValue("SAPISID=1", null));
        assertNull(YtAuth.cookieValue("", "SAPISID"));
    }

    @Test
    public void cookieValueTrimsAndIgnoresEmptyValues() {
        assertNull(YtAuth.cookieValue("SAPISID =v;B=2", "SAPISID"));  // khoảng trắng dính vào tên thì là tên khác
        assertEquals("v", YtAuth.cookieValue("  SAPISID=v ;B=2", "SAPISID"));
        assertEquals("v", YtAuth.cookieValue("SAPISID= v ;B=2", "SAPISID"));
        assertNull(YtAuth.cookieValue("SAPISID=;B=2", "SAPISID"));
        assertNull(YtAuth.cookieValue("SAPISID", "SAPISID"));
        assertEquals("a=b", YtAuth.cookieValue("SAPISID=a=b", "SAPISID"));  // dấu = trong giá trị giữ nguyên
    }

    @Test
    public void authorizationHasThreeSchemesWhenAllCookiesPresent() {
        String c = "SAPISID=abc123; __Secure-1PAPISID=p1value; __Secure-3PAPISID=p3value";
        assertEquals("SAPISIDHASH 1700000000_9e5071f149fc514366f78b22d1a169786d40ed32"
                        + " SAPISID1PHASH 1700000000_d77d61e75d39c7e0ff0e8f0df6183e857e798004"
                        + " SAPISID3PHASH 1700000000_f1831f254cddf11b648825d7e1756a228fd03efa",
                YtAuth.authorization(c, 1700000000L));
    }

    @Test
    public void authorizationFallsBackToThirdPartyCookie() {
        assertEquals("SAPISIDHASH 1700000000_f1831f254cddf11b648825d7e1756a228fd03efa"
                        + " SAPISID3PHASH 1700000000_f1831f254cddf11b648825d7e1756a228fd03efa",
                YtAuth.authorization("__Secure-3PAPISID=p3value", 1700000000L));
    }

    @Test
    public void authorizationOnlyMainWhenNoOthers() {
        assertEquals("SAPISIDHASH 1700000000_9e5071f149fc514366f78b22d1a169786d40ed32",
                YtAuth.authorization("A=1; SAPISID=abc123", 1700000000L));
    }

    @Test
    public void noSigningCookieMeansNoAuthorization() {
        assertNull(YtAuth.authorization(null, 1700000000L));
        assertNull(YtAuth.authorization("", 1700000000L));
        assertNull(YtAuth.authorization("VISITOR_INFO1_LIVE=x; SID=y", 1700000000L));
        assertNull(YtAuth.authorization("__Secure-1PAPISID=p1value", 1700000000L)); // chỉ có 1P thì không ký được
    }

    @Test
    public void specialCharactersInValueAreHashedAsIs() {
        assertEquals("SAPISIDHASH 1700000000_e17f9f665d3ead33622fc9212745857fadac5732",
                YtAuth.authorization("SAPISID=SIDx/y-z_9", 1700000000L));
    }
}
