package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

public class DohResolverTest {

    private static void u16(ByteArrayOutputStream o, int v) {
        o.write(v >> 8);
        o.write(v & 0xff);
    }

    /** Gói trả lời cho câu hỏi q: rcode và danh sách địa chỉ (4 hoặc 16 byte). */
    private static byte[] reply(byte[] q, int rcode, int ttl, byte[]... addresses) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        u16(o, 0);
        u16(o, 0x8180 | rcode);
        u16(o, 1);
        u16(o, addresses.length);
        u16(o, 0);
        u16(o, 0);
        o.write(q, 12, q.length - 12); // chép lại câu hỏi
        for (byte[] a : addresses) {
            o.write(0xc0);
            o.write(0x0c);
            u16(o, a.length == 4 ? 1 : 28);
            u16(o, 1);
            u16(o, 0);
            u16(o, ttl);
            u16(o, a.length);
            o.write(a, 0, a.length);
        }
        return o.toByteArray();
    }

    private static int typeOf(byte[] q) {
        return ((q[q.length - 4] & 0xff) << 8) | (q[q.length - 3] & 0xff);
    }

    private static final class Fake implements DohResolver.Transport {
        final List<String> urls = new ArrayList<String>();
        final List<Integer> types = new ArrayList<Integer>();
        byte[] v4;
        byte[] v6;
        int rcode;
        boolean fail;

        @Override
        public byte[] post(String url, byte[] body) throws IOException {
            urls.add(url);
            types.add(typeOf(body));
            if (fail) throw new IOException("mạng hỏng");
            if (typeOf(body) == 1) return v4 == null ? reply(body, rcode, 100) : reply(body, rcode, 100, v4);
            return v6 == null ? reply(body, rcode, 100) : reply(body, rcode, 100, v6);
        }
    }

    @Test
    public void resolvesIpv4AndCaches() throws Exception {
        Fake t = new Fake();
        t.v4 = new byte[]{1, 2, 3, 4};
        DohResolver r = new DohResolver("https://1.1.1.1/dns-query", t);
        assertEquals("1.2.3.4", r.resolve("Example.COM").get(0).getHostAddress());
        assertEquals("1.2.3.4", r.resolve("example.com").get(0).getHostAddress());
        assertEquals(1, t.urls.size()); // lần hai lấy từ bộ nhớ đệm, không hỏi lại
        assertEquals("https://1.1.1.1/dns-query", t.urls.get(0));
        assertEquals(Integer.valueOf(1), t.types.get(0));
    }

    @Test
    public void fallsBackToIpv6WhenNoIpv4() throws Exception {
        Fake t = new Fake();
        byte[] v6 = new byte[16];
        v6[15] = 1;
        t.v6 = v6;
        DohResolver r = new DohResolver("https://x/dns-query", t);
        List<InetAddress> got = r.resolve("v6only.test");
        assertEquals(1, got.size());
        assertTrue(got.get(0) instanceof java.net.Inet6Address);
        assertEquals(2, t.types.size());
        assertEquals(Integer.valueOf(28), t.types.get(1));
    }

    @Test
    public void nxdomainIsAnError() {
        Fake t = new Fake();
        t.rcode = 3;
        DohResolver r = new DohResolver("https://x/dns-query", t);
        try {
            r.resolve("no-such.test");
            fail();
        } catch (IOException expected) {
            assertTrue(expected.getMessage(), expected.getMessage().contains("Không tìm thấy"));
        }
        assertEquals(2, t.types.size()); // NXDOMAIN không phải lỗi máy chủ: vẫn thử IPv6 rồi mới báo không có
    }

    @Test
    public void ttlIsClamped() {
        assertEquals(20000L, DohResolver.ttlMillis(0));
        assertEquals(20000L, DohResolver.ttlMillis(1));
        assertEquals(100000L, DohResolver.ttlMillis(100));
        assertEquals(300000L, DohResolver.ttlMillis(300));
        assertEquals(300000L, DohResolver.ttlMillis(86400));
    }

    @Test
    public void serverFailureIsAnErrorAndNotCached() throws Exception {
        Fake t = new Fake();
        t.rcode = 2;
        DohResolver r = new DohResolver("https://x/dns-query", t);
        try {
            r.resolve("a.test");
            fail();
        } catch (IOException expected) {
            // đúng
        }
        t.rcode = 0;
        t.v4 = new byte[]{5, 6, 7, 8};
        assertEquals("5.6.7.8", r.resolve("a.test").get(0).getHostAddress());
    }

    @Test
    public void transportErrorPropagates() {
        Fake t = new Fake();
        t.fail = true;
        DohResolver r = new DohResolver("https://x/dns-query", t);
        try {
            r.resolve("a.test");
            fail();
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("mạng hỏng"));
        }
    }

    @Test
    public void ipLiteralsSkipDns() throws Exception {
        Fake t = new Fake();
        t.fail = true; // nếu có hỏi là lỗi ngay
        DohResolver r = new DohResolver("https://x/dns-query", t);
        assertEquals("8.8.4.4", r.resolve("8.8.4.4").get(0).getHostAddress());
        assertEquals("0:0:0:0:0:0:0:1", r.resolve("::1").get(0).getHostAddress());
        assertEquals(0, t.urls.size());
    }

    @Test
    public void ipLiteralDetection() {
        assertTrue(DohResolver.isIpLiteral("1.1.1.1"));
        assertTrue(DohResolver.isIpLiteral("255.255.255.255"));
        assertTrue(DohResolver.isIpLiteral("2606:4700::1111"));
        assertFalse(DohResolver.isIpLiteral("256.1.1.1"));
        assertFalse(DohResolver.isIpLiteral("1.1.1"));
        assertFalse(DohResolver.isIpLiteral("1.1.1.1.1"));
        assertFalse(DohResolver.isIpLiteral("a.b.c.d"));
        assertFalse(DohResolver.isIpLiteral("1.1.1.x"));
        assertFalse(DohResolver.isIpLiteral("example.com"));
        assertFalse(DohResolver.isIpLiteral(""));
        assertFalse(DohResolver.isIpLiteral(null));
        assertFalse(DohResolver.isIpLiteral("1..1.1"));
    }
}
