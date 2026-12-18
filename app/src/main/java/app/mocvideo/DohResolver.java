package app.mocvideo;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Phân giải tên miền qua DNS-over-HTTPS (RFC 8484, gói nhị phân POST). Có bộ nhớ đệm theo TTL.
 * Địa chỉ máy chủ DoH nên là số IP (ví dụ https://1.1.1.1/dns-query) để không phải hỏi DNS thường trước.
 */
final class DohResolver implements DohProxy.Resolver {

    /** Gửi một gói DNS tới máy chủ DoH và trả gói trả lời. Tách riêng để kiểm thử không cần mạng. */
    interface Transport {
        byte[] post(String url, byte[] body) throws IOException;
    }

    /** Đường truyền thật: HTTPS POST application/dns-message. */
    static final class HttpTransport implements Transport {
        private static final int MAX_RESPONSE = 64 * 1024;

        @Override
        public byte[] post(String url, byte[] body) throws IOException {
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            try {
                c.setRequestMethod("POST");
                c.setConnectTimeout(6000);
                c.setReadTimeout(8000);
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/dns-message");
                c.setRequestProperty("Accept", "application/dns-message");
                c.setFixedLengthStreamingMode(body.length);
                c.getOutputStream().write(body);
                int code = c.getResponseCode();
                if (code != 200) throw new IOException("Máy chủ DoH trả mã " + code);
                InputStream in = c.getInputStream();
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    if (out.size() > MAX_RESPONSE) throw new IOException("Trả lời DoH quá lớn");
                }
                return out.toByteArray();
            } finally {
                c.disconnect();
            }
        }
    }

    private static final int MAX_CACHE = 512;
    private static final long MIN_TTL_MS = 20 * 1000L;
    private static final long MAX_TTL_MS = 5 * 60 * 1000L;

    private static final class Entry {
        final List<InetAddress> addresses;
        final long expires;

        Entry(List<InetAddress> addresses, long expires) {
            this.addresses = addresses;
            this.expires = expires;
        }
    }

    private final String url;
    private final Transport transport;
    private final Map<String, Entry> cache = new HashMap<String, Entry>();

    DohResolver(String url, Transport transport) {
        this.url = url;
        this.transport = transport;
    }

    String url() {
        return url;
    }

    /** Số IP viết thẳng (v4 hoặc v6) thì dùng luôn, không hỏi DNS. */
    static boolean isIpLiteral(String host) {
        if (host == null || host.isEmpty()) return false;
        if (host.indexOf(':') >= 0) return true;
        String[] parts = host.split("\\.", -1);
        if (parts.length != 4) return false;
        for (String p : parts) {
            if (p.isEmpty() || p.length() > 3) return false;
            for (int i = 0; i < p.length(); i++) {
                if (p.charAt(i) < '0' || p.charAt(i) > '9') return false;
            }
            if (Integer.parseInt(p) > 255) return false;
        }
        return true;
    }

    @Override
    public List<InetAddress> resolve(String host) throws IOException {
        String key = host.toLowerCase(Locale.ROOT);
        if (isIpLiteral(key)) return Collections.singletonList(InetAddress.getByName(key));
        long now = System.currentTimeMillis();
        synchronized (cache) {
            Entry e = cache.get(key);
            if (e != null && e.expires > now) return e.addresses;
        }
        // Thử IPv4 trước (nhanh, chắc ăn); không có thì mới hỏi IPv6.
        DnsWire.Answer answer = ask(key, DnsWire.TYPE_A);
        if (answer.addresses.isEmpty()) answer = ask(key, DnsWire.TYPE_AAAA);
        if (answer.addresses.isEmpty()) throw new IOException("Không tìm thấy địa chỉ của " + host);
        long ttl = ttlMillis(answer.ttlSeconds);
        List<InetAddress> result = Collections.unmodifiableList(new ArrayList<InetAddress>(answer.addresses));
        synchronized (cache) {
            if (cache.size() >= MAX_CACHE) cache.clear(); // đơn giản: đầy thì dọn hết
            cache.put(key, new Entry(result, now + ttl));
        }
        return result;
    }

    /** TTL (giây) → thời gian nhớ (mili giây), kẹp trong khoảng 20 giây đến 5 phút. */
    static long ttlMillis(long ttlSeconds) {
        return Math.max(MIN_TTL_MS, Math.min(MAX_TTL_MS, ttlSeconds * 1000L));
    }

    private DnsWire.Answer ask(String host, int type) throws IOException {
        byte[] reply = transport.post(url, DnsWire.buildQuery(host, type));
        DnsWire.Answer answer = DnsWire.parseResponse(reply);
        if (answer.rcode != 0 && answer.rcode != 3) throw new IOException("DNS báo lỗi mã " + answer.rcode); // 3 = không có tên này
        return answer;
    }
}
