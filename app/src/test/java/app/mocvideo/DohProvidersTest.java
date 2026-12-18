package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.Test;

public class DohProvidersTest {

    @Test
    public void defaultIsCloudflare() {
        assertEquals("cloudflare", DohProviders.DEFAULT_ID);
        assertEquals("https://1.1.1.1/dns-query", DohProviders.byId(DohProviders.DEFAULT_ID).url);
        assertEquals("Cloudflare 1.1.1.1", DohProviders.labelFor("cloudflare", ""));
        assertEquals("https://1.1.1.1/dns-query", DohProviders.all().get(0).url); // mặc định đứng đầu danh sách
    }

    @Test
    public void everyProviderHasUniqueIdAndValidUrl() {
        Set<String> ids = new HashSet<String>();
        for (DohProviders.Provider p : DohProviders.all()) {
            assertTrue(p.id, ids.add(p.id));
            assertTrue(p.url, DohProviders.isValidUrl(p.url));
            assertFalse(p.name.isEmpty());
        }
        assertTrue(ids.size() >= 4);
        assertFalse(ids.contains(DohProviders.CUSTOM));
    }

    @Test
    public void validatesCustomUrls() {
        assertTrue(DohProviders.isValidUrl("https://dns.example.net/dns-query"));
        assertTrue(DohProviders.isValidUrl("  HTTPS://9.9.9.9/dns-query  "));
        assertFalse(DohProviders.isValidUrl("http://dns.example.net/dns-query"));
        assertFalse(DohProviders.isValidUrl("dns.example.net/dns-query"));
        assertFalse(DohProviders.isValidUrl("https://"));
        assertFalse(DohProviders.isValidUrl("https:///dns-query"));
        assertFalse(DohProviders.isValidUrl("https://a b/dns-query"));
        assertFalse(DohProviders.isValidUrl(""));
        assertFalse(DohProviders.isValidUrl(null));
        StringBuilder longUrl = new StringBuilder("https://");
        for (int i = 0; i < 200; i++) longUrl.append('a');
        assertFalse(DohProviders.isValidUrl(longUrl.toString()));
        StringBuilder exact = new StringBuilder("https://");
        while (exact.length() < 200) exact.append('a');
        assertEquals(200, exact.length());
        assertTrue(DohProviders.isValidUrl(exact.toString())); // đúng 200 ký tự thì được
        assertFalse(DohProviders.isValidUrl(exact.toString() + "a")); // 201 thì không
    }

    @Test
    public void urlForPicksSelectionOrFallsBack() {
        assertEquals("https://dns.google/dns-query", DohProviders.urlFor("google", ""));
        assertEquals("https://my.dns/q", DohProviders.urlFor(DohProviders.CUSTOM, " https://my.dns/q "));
        assertEquals("https://1.1.1.1/dns-query", DohProviders.urlFor(DohProviders.CUSTOM, "khong hop le"));
        assertEquals("https://1.1.1.1/dns-query", DohProviders.urlFor("khong-co", ""));
        assertEquals("https://1.1.1.1/dns-query", DohProviders.urlFor(null, null));
    }

    @Test
    public void labels() {
        assertEquals("Tự nhập: my.dns", DohProviders.labelFor(DohProviders.CUSTOM, "https://my.dns/q"));
        assertEquals("Tự nhập: my.dns:8443", DohProviders.labelFor(DohProviders.CUSTOM, "https://my.dns:8443"));
        assertEquals("Cloudflare 1.1.1.1", DohProviders.labelFor(DohProviders.CUSTOM, "hỏng"));
        assertEquals("Google 8.8.8.8", DohProviders.labelFor("google", null));
        assertNull(DohProviders.byId("abc"));
        assertNotNull(DohProviders.byId("quad9"));
    }
}
