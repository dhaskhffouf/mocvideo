package app.mocvideo;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Arrays;
import java.util.Locale;

/**
 * Chặn quảng cáo cho tab Web: danh sách tên miền quảng cáo/theo dõi (chặn từ lúc trang gửi yêu cầu)
 * và CSS ẩn các khung quảng cáo còn sót.
 *
 * Danh sách có hàng trăm nghìn tên miền nên chỉ giữ mã băm 64 bit đã sắp xếp và bỏ trùng (vài MB bộ nhớ),
 * tra bằng tìm nhị phân.
 */
final class AdBlocker {
    /** Các nguồn danh sách (MIT, riêng 1Hosts là MPL-2.0), gộp lại thành một. Đều là dạng hosts. */
    static final String[] UPDATE_URLS = {
            "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts",
            "https://raw.githubusercontent.com/bigdargon/hostsVN/master/hosts",
            "https://raw.githubusercontent.com/badmojr/1Hosts/master/Lite/hosts.txt",
            "https://raw.githubusercontent.com/anudeepND/blacklist/master/adservers.txt"};
    private static final String FILE = "adhosts.txt";

    /** Danh sách ABPVN (quảng cáo web Việt, giấy phép GPLv3): tải khi chạy app, không đóng gói vào app. */
    static final String ABP_URL = "https://raw.githubusercontent.com/abpvn/abpvn/master/filter/abpvn.txt";
    private static final String ABP_FILE = "abpvn.txt";
    private static final long ABP_MAX_BYTES = 2L * 1024 * 1024;
    /** Tự tải lại danh sách ABPVN khi bản đang có cũ hơn mức này (danh sách tự đặt hạn dùng 1 ngày). */
    static final long ABP_REFRESH_MS = 24L * 60 * 60 * 1000;
    /** Danh sách tải về ít hơn mức này thì coi là hỏng (ví dụ trang báo lỗi) và bỏ qua. */
    static final int MIN_ENTRIES = 10000;
    private static final long MAX_DOWNLOAD_BYTES = 32L * 1024 * 1024;

    /** CSS ẩn các khung quảng cáo phổ biến. Không chứa dấu nháy đơn và xuống dòng vì được nhúng vào chuỗi JS. */
    static final String COSMETIC_CSS =
            "ins.adsbygoogle,.adsbygoogle,[id^=\"google_ads_\"],[id^=\"div-gpt-ad\"],[id^=\"gpt-ad\"],"
                    + "iframe[id^=\"google_ads_iframe\"],iframe[src*=\"doubleclick.net\"],iframe[src*=\"googlesyndication.com\"],"
                    + "[data-ad-slot],[data-ad-client],[data-ad-unit],.google-auto-placed,"
                    + ".ad-slot,.ad-banner,.ad-container,.ad-wrapper,.ads-container,.adsbox,.advertisement,.advert-container,"
                    + "[id*=\"taboola\"],[class*=\"taboola\"],[id^=\"outbrain\"],.OUTBRAIN,"
                    + "a[href*=\"doubleclick.net/\"],a[href*=\"googleadservices.com/\"],"
                    + "[aria-label=\"Advertisement\"],[aria-label=\"Quảng cáo\"]";

    /** Script chèn CSS trên vào trang; chạy nhiều lần cũng chỉ chèn một lần cho mỗi trang. */
    static final String COSMETIC_JS =
            "(function(){if(window.__mocAdCss)return;window.__mocAdCss=1;"
                    + "var s=document.createElement('style');s.textContent='" + COSMETIC_CSS + "{display:none!important}';"
                    + "(document.head||document.documentElement).appendChild(s);})();";

    private volatile long[] hashes = new long[0];
    private volatile AbpFilter abp = AbpFilter.parse(null);
    private volatile long abpTime;

    int size() {
        return hashes.length;
    }

    /** Nạp danh sách: bản đã cập nhật nếu có và hợp lệ, không thì bản đóng gói sẵn. Gọi ở luồng nền. */
    void load(Context context) {
        long[] list = null;
        File updated = new File(context.getFilesDir(), FILE);
        if (updated.isFile()) {
            try {
                list = parse(new FileInputStream(updated));
            } catch (Exception ignored) {
                list = null;
            }
            if (list != null && list.length < MIN_ENTRIES) list = null;
        }
        if (list == null) {
            try {
                list = parse(context.getAssets().open(FILE));
            } catch (Exception e) {
                list = new long[0];
            }
        }
        hashes = list;
    }

    /** Tải bản mới từ GitHub (gộp các nguồn), kiểm tra rồi mới thay. Trả về số tên miền. Gọi ở luồng nền. */
    int update(Context context) throws IOException {
        File tmp = new File(context.getFilesDir(), FILE + ".tmp");
        try {
            long total = 0;
            OutputStream out = new FileOutputStream(tmp);
            try {
                for (String address : UPDATE_URLS) {
                    HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
                    c.setConnectTimeout(15000);
                    c.setReadTimeout(30000);
                    try {
                        int code = c.getResponseCode();
                        if (code != 200) throw new IOException("GitHub trả về mã " + code);
                        InputStream in = c.getInputStream();
                        try {
                            byte[] chunk = new byte[16384];
                            int n;
                            while ((n = in.read(chunk)) > 0) {
                                total += n;
                                if (total > MAX_DOWNLOAD_BYTES) throw new IOException("File tải về quá lớn");
                                out.write(chunk, 0, n);
                            }
                            out.write('\n');
                        } finally {
                            in.close();
                        }
                    } finally {
                        c.disconnect();
                    }
                }
            } finally {
                out.close();
            }
            long[] list = parse(new FileInputStream(tmp));
            if (list.length < MIN_ENTRIES) throw new IOException("Danh sách tải về chỉ có " + list.length + " mục, bỏ qua");
            File dest = new File(context.getFilesDir(), FILE);
            if (!tmp.renameTo(dest)) throw new IOException("Không lưu được danh sách mới");
            hashes = list;
            return list.length;
        } finally {
            if (tmp.exists()) tmp.delete();
        }
    }

    // ---------------------------------------------------------------- ABPVN

    /** Bộ lọc ABPVN đang dùng (rỗng nếu chưa tải được lần nào). */
    AbpFilter abp() {
        return abp;
    }

    /** Lần cuối tải ABPVN thành công, tính bằng mili giây (0 nếu chưa có). */
    long abpTime() {
        return abpTime;
    }

    /** Có nên tải lại ABPVN: chưa có bản nào, bản đã cũ từ 1 ngày, hoặc đồng hồ máy bị lùi quá xa so với lần tải. */
    static boolean abpRefreshDue(long lastTimeMs, long nowMs) {
        if (lastTimeMs <= 0) return true;
        long age = nowMs - lastTimeMs;
        return age >= ABP_REFRESH_MS || age < -ABP_REFRESH_MS;
    }

    /** Nạp bản ABPVN đã tải từ lần trước (nếu có và hợp lệ). Gọi ở luồng nền. */
    void loadAbp(Context context) {
        File f = new File(context.getFilesDir(), ABP_FILE);
        if (!f.isFile()) return;
        try {
            AbpFilter parsed = AbpFilter.parseChecked(readText(new FileInputStream(f), ABP_MAX_BYTES));
            abp = parsed;
            abpTime = f.lastModified();
        } catch (Exception ignored) {
            // bản lưu hỏng thì thôi, dùng bộ lọc rỗng cho đến lần tải sau
        }
    }

    /** Tải bản ABPVN mới từ GitHub, kiểm tra rồi mới thay. Trả về số quy tắc. Gọi ở luồng nền. */
    int updateAbp(Context context) throws IOException {
        File tmp = new File(context.getFilesDir(), ABP_FILE + ".tmp");
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(ABP_URL).openConnection();
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            String text;
            try {
                int code = c.getResponseCode();
                if (code != 200) throw new IOException("GitHub trả về mã " + code);
                text = readText(c.getInputStream(), ABP_MAX_BYTES);
            } finally {
                c.disconnect();
            }
            AbpFilter parsed = AbpFilter.parseChecked(text);
            OutputStream out = new FileOutputStream(tmp);
            try {
                out.write(text.getBytes("UTF-8"));
            } finally {
                out.close();
            }
            File dest = new File(context.getFilesDir(), ABP_FILE);
            if (!tmp.renameTo(dest)) throw new IOException("Không lưu được danh sách mới");
            abp = parsed;
            abpTime = dest.lastModified();
            return parsed.totalRuleCount();
        } finally {
            if (tmp.exists()) tmp.delete();
        }
    }

    /** Đọc hết luồng thành chuỗi UTF-8, quá giới hạn byte thì báo lỗi. */
    static String readText(InputStream in, long maxBytes) throws IOException {
        try {
            java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream(1 << 16);
            byte[] chunk = new byte[16384];
            long total = 0;
            int n;
            while ((n = in.read(chunk)) > 0) {
                total += n;
                if (total > maxBytes) throw new IOException("File tải về quá lớn");
                buf.write(chunk, 0, n);
            }
            return new String(buf.toByteArray(), "UTF-8");
        } finally {
            in.close();
        }
    }

    /** Tên miền (hoặc tên miền mẹ của nó) có trong danh sách chặn không. */
    boolean isBlockedHost(String host) {
        long[] h = hashes;
        if (h.length == 0 || host == null || host.isEmpty()) return false;
        host = host.toLowerCase(Locale.ROOT);
        while (true) {
            if (Arrays.binarySearch(h, hash(host)) >= 0) return true;
            int dot = host.indexOf('.');
            if (dot < 0 || host.indexOf('.', dot + 1) < 0) return false; // chỉ còn đuôi miền thì thôi
            host = host.substring(dot + 1);
        }
    }

    // ---------------------------------------------------------------- đọc danh sách

    static long[] parse(InputStream in) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(in, "UTF-8"), 1 << 16);
        long[] buf = new long[1 << 17];
        int n = 0;
        try {
            String line;
            while ((line = reader.readLine()) != null) {
                String d = domainOf(line);
                if (d == null) continue;
                if (n == buf.length) buf = Arrays.copyOf(buf, n * 2);
                buf[n++] = hash(d);
            }
        } finally {
            reader.close();
        }
        long[] out = Arrays.copyOf(buf, n);
        Arrays.sort(out);
        int kept = 0; // các nguồn trùng nhau rất nhiều: bỏ mã băm lặp cho đỡ tốn bộ nhớ
        for (int i = 0; i < out.length; i++) {
            if (i == 0 || out[i] != out[i - 1]) out[kept++] = out[i];
        }
        return kept == out.length ? out : Arrays.copyOf(out, kept);
    }

    /** Một dòng là "tenmien" hoặc "0.0.0.0 tenmien" (định dạng hosts). Trả null nếu không dùng được. */
    static String domainOf(String line) {
        int comment = line.indexOf('#');
        if (comment >= 0) line = line.substring(0, comment);
        line = line.trim();
        if (line.isEmpty()) return null;
        int sp = firstSpace(line);
        if (sp > 0) {
            String ip = line.substring(0, sp);
            if (!ip.equals("0.0.0.0") && !ip.equals("127.0.0.1")) return null;
            line = line.substring(sp).trim();
            sp = firstSpace(line);
            if (sp > 0) line = line.substring(0, sp);
        }
        line = line.toLowerCase(Locale.ROOT);
        if (line.indexOf('.') < 0) return null; // localhost, broadcasthost, local...
        boolean onlyDigitsAndDots = true;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            boolean ok = (ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9') || ch == '.' || ch == '-' || ch == '_';
            if (!ok) return null;
            if (!((ch >= '0' && ch <= '9') || ch == '.')) onlyDigitsAndDots = false;
        }
        if (onlyDigitsAndDots) return null; // địa chỉ IP, ví dụ 0.0.0.0
        return line;
    }

    private static int firstSpace(String s) {
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == ' ' || ch == '\t') return i;
        }
        return -1;
    }

    /** FNV-1a 64 bit trên chuỗi chữ thường. */
    static long hash(String s) {
        long h = 0xcbf29ce484222325L;
        for (int i = 0; i < s.length(); i++) {
            h ^= s.charAt(i);
            h *= 0x100000001b3L;
        }
        return h;
    }
}
