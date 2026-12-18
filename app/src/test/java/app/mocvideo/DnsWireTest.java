package app.mocvideo;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetAddress;

import org.junit.Test;

public class DnsWireTest {

    private static void u16(ByteArrayOutputStream o, int v) {
        o.write(v >> 8);
        o.write(v & 0xff);
    }

    private static void name(ByteArrayOutputStream o, String host) {
        for (String label : host.split("\\.")) {
            o.write(label.length());
            for (char c : label.toCharArray()) o.write(c);
        }
        o.write(0);
    }

    /** Gói trả lời mẫu: hỏi example.com; trả lời tùy hàm answers. */
    private static ByteArrayOutputStream header(int flags, int answers) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        u16(o, 0);
        u16(o, flags);
        u16(o, 1);
        u16(o, answers);
        u16(o, 0);
        u16(o, 0);
        name(o, "example.com");
        u16(o, 1);
        u16(o, 1);
        return o;
    }

    private static void rr(ByteArrayOutputStream o, int type, long ttl, byte[] rdata) {
        rr(o, type, 1, ttl, rdata);
    }

    private static void rr(ByteArrayOutputStream o, int type, int cls, long ttl, byte[] rdata) {
        o.write(0xc0);
        o.write(0x0c); // con trỏ nén tới tên ở câu hỏi
        u16(o, type);
        u16(o, cls);
        u16(o, (int) (ttl >> 16));
        u16(o, (int) (ttl & 0xffff));
        u16(o, rdata.length);
        o.write(rdata, 0, rdata.length);
    }

    private static byte[] sampleWithCname() {
        ByteArrayOutputStream o = header(0x8180, 3);
        ByteArrayOutputStream cname = new ByteArrayOutputStream();
        name(cname, "www.example.com");
        rr(o, 5, 600, cname.toByteArray());
        rr(o, 1, 300, new byte[]{93, (byte) 184, (byte) 216, 34});
        rr(o, 1, 120, new byte[]{93, (byte) 184, (byte) 216, 35});
        return o.toByteArray();
    }

    @Test
    public void queryLayout() {
        byte[] q = DnsWire.buildQuery("example.com", DnsWire.TYPE_A);
        byte[] expected = {0, 0, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0,
                7, 'e', 'x', 'a', 'm', 'p', 'l', 'e', 3, 'c', 'o', 'm', 0, 0, 1, 0, 1};
        assertArrayEquals(expected, q);
    }

    @Test
    public void queryAaaaAndTrailingDot() {
        byte[] q = DnsWire.buildQuery("a.b.", DnsWire.TYPE_AAAA);
        assertEquals(28, q[q.length - 3]);
        assertEquals(1, q[q.length - 1]);
        assertArrayEquals(DnsWire.buildQuery("a.b", DnsWire.TYPE_AAAA), q);
    }

    @Test
    public void queryRejectsBadNames() {
        String[] bad = {"", ".", "a..b", "có.dấu.vn", "a b.com", null,
                "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa.com"};
        for (String b : bad) {
            try {
                DnsWire.buildQuery(b, DnsWire.TYPE_A);
                fail("Phải từ chối: " + b);
            } catch (IllegalArgumentException expected) {
                // đúng
            }
        }
    }

    @Test
    public void parsesAddressesThroughCname() throws Exception {
        DnsWire.Answer a = DnsWire.parseResponse(sampleWithCname());
        assertEquals(0, a.rcode);
        assertEquals(2, a.addresses.size());
        assertEquals("93.184.216.34", a.addresses.get(0).getHostAddress());
        assertEquals("93.184.216.35", a.addresses.get(1).getHostAddress());
        assertEquals(120, a.ttlSeconds); // lấy TTL nhỏ nhất của các địa chỉ, không tính CNAME
    }

    @Test
    public void parsesAaaa() throws Exception {
        ByteArrayOutputStream o = header(0x8180, 1);
        byte[] v6 = new byte[16];
        v6[0] = 0x26;
        v6[1] = 0x06;
        v6[15] = 1;
        rr(o, 28, 60, v6);
        DnsWire.Answer a = DnsWire.parseResponse(o.toByteArray());
        assertEquals(1, a.addresses.size());
        assertTrue(a.addresses.get(0) instanceof java.net.Inet6Address);
        assertEquals(60, a.ttlSeconds);
    }

    @Test
    public void nxdomainHasNoAddresses() throws Exception {
        DnsWire.Answer a = DnsWire.parseResponse(header(0x8183, 0).toByteArray());
        assertEquals(3, a.rcode);
        assertTrue(a.addresses.isEmpty());
        assertEquals(0, a.ttlSeconds);
    }

    @Test
    public void ignoresUnknownTypesAndWrongLengths() throws Exception {
        ByteArrayOutputStream o = header(0x8180, 3);
        rr(o, 16, 10, new byte[]{1, 'x'}); // TXT
        rr(o, 1, 10, new byte[]{1, 2, 3}); // A nhưng dài sai
        rr(o, 1, 99, new byte[]{8, 8, 8, 8});
        DnsWire.Answer a = DnsWire.parseResponse(o.toByteArray());
        assertEquals(1, a.addresses.size());
        assertEquals("8.8.8.8", a.addresses.get(0).getHostAddress());
        assertEquals(99, a.ttlSeconds);
    }

    @Test
    public void rejectsQueriesAndShortData() {
        byte[] query = DnsWire.buildQuery("example.com", DnsWire.TYPE_A);
        try {
            DnsWire.parseResponse(query); // cờ QR = 0
            fail();
        } catch (IOException expected) {
            // đúng
        }
        try {
            DnsWire.parseResponse(new byte[5]);
            fail();
        } catch (IOException expected) {
            // đúng
        }
        try {
            DnsWire.parseResponse(null);
            fail();
        } catch (IOException expected) {
            // đúng
        }
    }

    @Test
    public void everyTruncationEndsInIoExceptionNotAnythingElse() {
        byte[] full = sampleWithCname();
        for (int cut = 0; cut < full.length; cut++) {
            byte[] part = new byte[cut];
            System.arraycopy(full, 0, part, 0, cut);
            try {
                DnsWire.parseResponse(part);
            } catch (IOException expected) {
                // chấp nhận: dữ liệu bị cắt
            } catch (RuntimeException e) {
                fail("Cắt ở " + cut + " ném " + e);
            }
        }
    }

    @Test
    public void garbageNeverCrashesParser() {
        java.util.Random random = new java.util.Random(7);
        for (int i = 0; i < 2000; i++) {
            byte[] junk = new byte[random.nextInt(80)];
            random.nextBytes(junk);
            if (junk.length > 3) junk[2] |= (byte) 0x80; // làm giống gói trả lời để vào sâu hơn
            try {
                DnsWire.parseResponse(junk);
            } catch (IOException expected) {
                // chấp nhận
            } catch (RuntimeException e) {
                fail("Dữ liệu rác làm ném " + e);
            }
        }
    }

    @Test
    public void pointerLoopDoesNotHang() throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        u16(o, 0);
        u16(o, 0x8180);
        u16(o, 1);
        u16(o, 0);
        u16(o, 0);
        u16(o, 0);
        o.write(0xc0);
        o.write(12); // con trỏ trỏ vào chính nó
        u16(o, 1);
        u16(o, 1);
        DnsWire.Answer a = DnsWire.parseResponse(o.toByteArray());
        assertTrue(a.addresses.isEmpty());
        assertEquals(InetAddress.getByName("1.2.3.4").getHostAddress(), "1.2.3.4");
    }
    private static String repeat(char c, int n) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n; i++) b.append(c);
        return b.toString();
    }

    @Test
    public void nameLengthLimits() {
        // 63 + 1 + 63 + 1 + 63 + 1 + 61 = 253 ký tự: dài nhất cho phép
        String l63 = repeat('a', 63);
        String longest = l63 + "." + l63 + "." + l63 + "." + repeat('b', 61);
        assertEquals(253, longest.length());
        DnsWire.buildQuery(longest, DnsWire.TYPE_A);
        try {
            DnsWire.buildQuery(longest + "b", DnsWire.TYPE_A); // 254 ký tự
            fail();
        } catch (IllegalArgumentException expected) {
            // đúng
        }
        DnsWire.buildQuery(l63 + ".com", DnsWire.TYPE_A); // nhãn 63 ký tự được
        try {
            DnsWire.buildQuery(repeat('a', 64) + ".com", DnsWire.TYPE_A); // nhãn 64 ký tự không được
            fail();
        } catch (IllegalArgumentException expected) {
            // đúng
        }
    }

    @Test
    public void controlAndDelCharactersRejected() {
        try {
            DnsWire.buildQuery("a\u007fb.com", DnsWire.TYPE_A);
            fail();
        } catch (IllegalArgumentException expected) {
            // đúng
        }
    }

    @Test
    public void headerOnlyPacketsAtTheBoundary() throws Exception {
        byte[] eleven = new byte[11];
        eleven[2] = (byte) 0x81;
        try {
            DnsWire.parseResponse(eleven);
            fail();
        } catch (IOException expected) {
            // đúng: thiếu 1 byte đầu gói
        }
        byte[] twelve = new byte[12];
        twelve[2] = (byte) 0x81;
        twelve[3] = (byte) 0x80;
        DnsWire.Answer a = DnsWire.parseResponse(twelve);
        assertTrue(a.addresses.isEmpty());
        assertEquals(0, a.rcode);
    }

    @Test
    public void rcodeUsesAllFourBits() throws Exception {
        assertEquals(9, DnsWire.parseResponse(header(0x8189, 0).toByteArray()).rcode);
        assertEquals(15, DnsWire.parseResponse(header(0x818f, 0).toByteArray()).rcode);
    }

    @Test
    public void ignoresNonInternetClass() throws Exception {
        ByteArrayOutputStream o = header(0x8180, 2);
        rr(o, 1, 3, 10, new byte[]{9, 9, 9, 9}); // lớp CH, không phải IN
        rr(o, 1, 1, 10, new byte[]{7, 7, 7, 7});
        DnsWire.Answer a = DnsWire.parseResponse(o.toByteArray());
        assertEquals(1, a.addresses.size());
        assertEquals("7.7.7.7", a.addresses.get(0).getHostAddress());
    }

    @Test
    public void ttlUsesAll32Bits() throws Exception {
        ByteArrayOutputStream o = header(0x8180, 1);
        rr(o, 1, 70000L, new byte[]{1, 1, 1, 1});
        assertEquals(70000L, DnsWire.parseResponse(o.toByteArray()).ttlSeconds);
        ByteArrayOutputStream big = header(0x8180, 1);
        rr(big, 1, 0x12345678L, new byte[]{1, 1, 1, 1});
        assertEquals(0x12345678L, DnsWire.parseResponse(big.toByteArray()).ttlSeconds);
    }

    @Test
    public void truncatedPointerAtEndIsAnError() {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        u16(o, 0);
        u16(o, 0x8180);
        u16(o, 1);
        u16(o, 0);
        u16(o, 0);
        u16(o, 0);
        o.write(0xc0); // con trỏ nén chỉ có 1 byte rồi hết dữ liệu
        try {
            DnsWire.parseResponse(o.toByteArray());
            fail();
        } catch (IOException expected) {
            // đúng
        }
    }

    private static byte[] packetWithFirstLabelByte(int first, int bodyLen) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        u16(o, 0);
        u16(o, 0x8180);
        u16(o, 1);
        u16(o, 0);
        u16(o, 0);
        u16(o, 0);
        o.write(first);
        for (int i = 0; i < bodyLen; i++) o.write('a'); // đủ dữ liệu để nếu coi là độ dài thường thì vẫn đọc được
        o.write(0);
        u16(o, 1);
        u16(o, 1);
        return o.toByteArray();
    }

    @Test
    public void reservedLabelTypesAreRejected() throws Exception {
        try {
            DnsWire.parseResponse(packetWithFirstLabelByte(0x80, 128));
            fail();
        } catch (IOException expected) {
            // đúng: 10xxxxxx là loại nhãn chưa dùng
        }
        try {
            DnsWire.parseResponse(packetWithFirstLabelByte(0x40, 64));
            fail();
        } catch (IOException expected) {
            // đúng: 01xxxxxx cũng vậy
        }
        // đối chứng: nhãn dài 63 hợp lệ thì đọc được
        assertTrue(DnsWire.parseResponse(packetWithFirstLabelByte(63, 63)).addresses.isEmpty());
    }
}
