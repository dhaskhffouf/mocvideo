package app.mocvideo;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Danh sách tab của tab Web. Chỉ giữ số hiệu, tiêu đề, địa chỉ và tab đang chọn (không đụng tới WebView
 * hay Android) nên kiểm thử được. Tối đa {@link #MAX_TABS} tab cho đỡ tốn bộ nhớ; tab cuối cùng không đóng được.
 */
final class TabSet {
    static final int MAX_TABS = 6;
    /** Độ dài tối đa của nhãn trên hàng tab (kể cả dấu …). */
    static final int LABEL_MAX = 14;
    static final String NEW_TAB_LABEL = "Tab mới";
    static final int NO_TAB = -1;

    private static final class Entry {
        final int id;
        final int opener;
        String title = "";
        String url = "";

        Entry(int id, int opener) {
            this.id = id;
            this.opener = opener;
        }
    }

    private final List<Entry> entries = new ArrayList<Entry>();
    private int nextId = 1;
    private int active = NO_TAB;

    boolean isFull() {
        return entries.size() >= MAX_TABS;
    }

    int size() {
        return entries.size();
    }

    int activeId() {
        return active;
    }

    /** Số hiệu của tab ở vị trí index (từ trái sang phải), hoặc NO_TAB nếu vị trí không có. */
    int idAt(int index) {
        return index >= 0 && index < entries.size() ? entries.get(index).id : NO_TAB;
    }

    int indexOf(int id) {
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).id == id) return i;
        }
        return -1;
    }

    boolean contains(int id) {
        return indexOf(id) >= 0;
    }

    /**
     * Thêm một tab ở cuối và chọn luôn tab đó. opener là tab đã mở ra nó (NO_TAB nếu bấm nút Tab mới), để khi đóng
     * thì quay lại đúng tab đó. Trả về số hiệu tab mới, hoặc NO_TAB nếu đã đủ {@link #MAX_TABS} tab.
     */
    int add(int opener) {
        if (isFull()) return NO_TAB;
        Entry e = new Entry(nextId++, opener);
        entries.add(e);
        active = e.id;
        return e.id;
    }

    boolean select(int id) {
        if (!contains(id)) return false;
        active = id;
        return true;
    }

    /**
     * Đóng một tab. Trả về số hiệu tab đang chọn sau khi đóng, hoặc NO_TAB nếu không đóng được (không có tab
     * đó, hoặc đó là tab duy nhất). Đóng tab đang chọn thì về tab đã mở ra nó nếu còn, không thì sang tab kế bên
     * (tab sau, hoặc tab trước nếu nó ở cuối). Đóng tab khác thì tab đang chọn giữ nguyên.
     */
    int close(int id) {
        int index = indexOf(id);
        if (index < 0 || entries.size() <= 1) return NO_TAB;
        Entry closed = entries.remove(index);
        if (id != active) return active;
        if (closed.opener != NO_TAB && contains(closed.opener)) {
            active = closed.opener;
        } else {
            active = entries.get(Math.min(index, entries.size() - 1)).id;
        }
        return active;
    }

    void setTitle(int id, String title) {
        int i = indexOf(id);
        if (i >= 0) entries.get(i).title = title == null ? "" : title.trim();
    }

    void setUrl(int id, String url) {
        int i = indexOf(id);
        if (i >= 0) entries.get(i).url = url == null ? "" : url.trim();
    }

    String title(int id) {
        int i = indexOf(id);
        return i < 0 ? "" : entries.get(i).title;
    }

    String url(int id) {
        int i = indexOf(id);
        return i < 0 ? "" : entries.get(i).url;
    }

    /** Nhãn ngắn của tab trên hàng tab. */
    String label(int id) {
        return shortLabel(title(id), url(id));
    }

    /** Tiêu đề trang; chưa có thì tên miền (bỏ www.); chưa có gì thì "Tab mới". Dài quá thì cắt và thêm …. */
    static String shortLabel(String title, String url) {
        String t = title == null ? "" : title.trim();
        if (t.isEmpty()) t = hostOf(url);
        if (t.isEmpty()) return NEW_TAB_LABEL;
        if (t.length() > LABEL_MAX) t = t.substring(0, LABEL_MAX - 1).trim() + "…";
        return t;
    }

    private static String hostOf(String url) {
        if (url == null || url.trim().isEmpty()) return "";
        try {
            String host = new URI(url.trim()).getHost();
            if (host == null) return "";
            host = host.toLowerCase(Locale.ROOT);
            return host.startsWith("www.") ? host.substring(4) : host;
        } catch (Exception e) {
            return "";
        }
    }
}
