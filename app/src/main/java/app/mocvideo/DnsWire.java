package app.mocvideo;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;

/**
 * Dựng và đọc gói tin DNS (RFC 1035) cho DNS qua HTTPS. Chỉ Java chuẩn để kiểm thử được ngoài điện thoại.
 * Chỉ cần hai loại bản ghi: A (IPv4) và AAAA (IPv6).
 */
final class DnsWire {
    static final int TYPE_A = 1;
    static final int TYPE_AAAA = 28;
    private static final int CLASS_IN = 1;
    private static final Charset ASCII = Charset.forName("US-ASCII");

    /** Kết quả đọc một gói trả lời. */
    static final class Answer {
        final int rcode;
        final List<InetAddress> addresses;
        /** TTL nhỏ nhất của các địa chỉ, giây. 0 nếu không có địa chỉ nào. */
        final long ttlSeconds;

        Answer(int rcode, List<InetAddress> addresses, long ttlSeconds) {
            this.rcode = rcode;
            this.addresses = addresses;
            this.ttlSeconds = ttlSeconds;
        }
    }

    private DnsWire() {
    }

    /** Gói hỏi một tên miền (id = 0 theo khuyến nghị của RFC 8484, cờ RD bật). */
    static byte[] buildQuery(String host, int type) {
        if (host == null) throw new IllegalArgumentException("Tên miền trống");
        String name = host.endsWith(".") ? host.substring(0, host.length() - 1) : host;
        if (name.isEmpty() || name.length() > 253) throw new IllegalArgumentException("Tên miền không hợp lệ: " + host);
        ByteArrayOutputStream out = new ByteArrayOutputStream(32 + name.length());
        out.write(0);
        out.write(0); // id
        out.write(0x01);
        out.write(0x00); // cờ: RD
        out.write(0);
        out.write(1); // 1 câu hỏi
        out.write(0);
        out.write(0); // 0 trả lời
        out.write(0);
        out.write(0); // 0 quyền
        out.write(0);
        out.write(0); // 0 bổ sung
        for (String label : name.split("\\.", -1)) {
            if (label.isEmpty() || label.length() > 63) throw new IllegalArgumentException("Tên miền không hợp lệ: " + host);
            for (int i = 0; i < label.length(); i++) {
                char c = label.charAt(i);
                if (c < 0x21 || c > 0x7e) throw new IllegalArgumentException("Tên miền không hợp lệ: " + host); // phải là ASCII (tên có dấu đã là punycode)
            }
            byte[] bytes = label.getBytes(ASCII);
            out.write(bytes.length);
            out.write(bytes, 0, bytes.length);
        }
        out.write(0);
        out.write(type >> 8);
        out.write(type & 0xff);
        out.write(CLASS_IN >> 8);
        out.write(CLASS_IN & 0xff);
        return out.toByteArray();
    }

    /** Đọc gói trả lời, lấy các địa chỉ A/AAAA (kể cả khi đi qua CNAME). Dữ liệu hỏng thì ném IOException. */
    static Answer parseResponse(byte[] d) throws IOException {
        if (d == null || d.length < 12) throw new IOException("Gói DNS quá ngắn");
        int flags = u16(d, 2);
        if ((flags & 0x8000) == 0) throw new IOException("Không phải gói trả lời DNS");
        int rcode = flags & 0x0f;
        int questions = u16(d, 4);
        int answers = u16(d, 6);
        int pos = 12;
        for (int i = 0; i < questions; i++) {
            pos = skipName(d, pos);
            pos = need(d, pos, 4);
        }
        List<InetAddress> found = new ArrayList<InetAddress>();
        long minTtl = Long.MAX_VALUE;
        for (int i = 0; i < answers; i++) {
            pos = skipName(d, pos);
            int headerEnd = need(d, pos, 10);
            int type = u16(d, pos);
            int cls = u16(d, pos + 2);
            long ttl = ((long) u16(d, pos + 4) << 16) | u16(d, pos + 6);
            int len = u16(d, pos + 8);
            pos = headerEnd;
            int end = need(d, pos, len);
            if (cls == CLASS_IN && ((type == TYPE_A && len == 4) || (type == TYPE_AAAA && len == 16))) {
                byte[] raw = new byte[len];
                System.arraycopy(d, pos, raw, 0, len);
                found.add(InetAddress.getByAddress(raw));
                if (ttl < minTtl) minTtl = ttl;
            }
            pos = end;
        }
        return new Answer(rcode, found, found.isEmpty() ? 0 : minTtl);
    }

    private static int u16(byte[] d, int pos) {
        return ((d[pos] & 0xff) << 8) | (d[pos + 1] & 0xff);
    }

    /** pos + n, hoặc ném lỗi nếu vượt quá dữ liệu. */
    private static int need(byte[] d, int pos, int n) throws IOException {
        if (pos < 0 || n < 0 || pos + n > d.length) throw new IOException("Gói DNS bị cắt");
        return pos + n;
    }

    /** Bỏ qua một tên (kể cả dạng nén con trỏ), trả về vị trí ngay sau tên. Không đi theo con trỏ nên không bị vòng lặp. */
    private static int skipName(byte[] d, int pos) throws IOException {
        while (true) {
            if (pos >= d.length) throw new IOException("Gói DNS bị cắt");
            int len = d[pos] & 0xff;
            if (len == 0) return pos + 1;
            if ((len & 0xc0) == 0xc0) return need(d, pos, 2);
            if ((len & 0xc0) != 0) throw new IOException("Nhãn DNS không hợp lệ");
            pos = need(d, pos + 1, len);
        }
    }
}
