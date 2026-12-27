package app.mocvideo;

/**
 * Nội dung hướng dẫn cử chỉ khi xem video, chia thành các trang, và việc chuyển trang.
 * Không dùng gì của Android nên kiểm thử được bằng JUnit; phần giao diện nằm ở GestureGuideDialog.
 */
final class GestureGuide {
    /** Một vùng của bản đồ ba vùng: tên, và tác dụng khi vuốt lên hoặc xuống. */
    static final class Zone {
        final String name, up, down;

        Zone(String name, String up, String down) {
            this.name = name;
            this.up = up;
            this.down = down;
        }
    }

    /** Hình minh họa cho một cử chỉ: mũi tên hai đầu theo hướng vuốt, hoặc vòng chạm. */
    static final int ICON_NONE = 0, ICON_VERTICAL = 1, ICON_HORIZONTAL = 2, ICON_PINCH_OUT = 3,
            ICON_PINCH_IN = 4, ICON_TAP = 5;

    /** Một dòng hướng dẫn: cử chỉ, tác dụng của nó, và hình minh họa. */
    static final class Row {
        final String gesture, effect;
        final int icon;

        Row(String gesture, String effect, int icon) {
            this.gesture = gesture;
            this.effect = effect;
            this.icon = icon;
        }
    }

    static final class Page {
        final String title;
        /** Ba vùng trái, giữa, phải (độ rộng 30%, 40%, 30%); null nếu trang không có bản đồ. */
        final Zone[] zones;
        final Row[] rows;
        final String note;

        Page(String title, Zone[] zones, Row[] rows, String note) {
            this.title = title;
            this.zones = zones;
            this.rows = rows;
            this.note = note;
        }
    }

    /** Độ rộng của ba vùng vuốt dọc, theo đúng cách khung video nhận cử chỉ. */
    static final float[] ZONE_WEIGHTS = {3f, 4f, 3f};

    private static final Page[] PAGES = {
            new Page("Độ sáng, âm lượng, toàn màn hình",
                    new Zone[]{
                            new Zone("Độ sáng", "Sáng hơn", "Tối hơn"),
                            new Zone("Toàn màn hình", "Vào toàn màn hình", "Thoát"),
                            new Zone("Âm lượng", "To hơn", "Nhỏ hơn")},
                    new Row[0],
                    "Đặt ngón vào đúng vùng rồi vuốt lên hoặc xuống. Đã tối nhất thì nhấc tay, vuốt xuống thêm một lần nữa ở vùng Độ sáng để về Tự động (theo độ sáng của máy). Sát mép trên màn hình không nhận vuốt, để kéo thanh thông báo không chỉnh nhầm."),
            new Page("Tua và tăng tốc", null,
                    new Row[]{
                            new Row("Chạm đúp bên trái hoặc phải", "Tua lùi hoặc tới 10 giây, chạm thêm để tua tiếp", ICON_TAP),
                            new Row("Kéo ngang", "Tua theo ngón tay", ICON_HORIZONTAL),
                            new Row("Giữ ngón yên", "Phát nhanh 2x, thả ra thì về tốc độ cũ", ICON_TAP),
                            new Row("Chạm giữa màn hình", "Hiện hoặc ẩn các nút điều khiển", ICON_TAP)},
                    null),
            new Page("Phóng to và thu nhỏ hình", null,
                    new Row[]{
                            new Row("Hai ngón banh ra", "Phóng to cho hình lấp đầy màn hình", ICON_PINCH_OUT),
                            new Row("Hai ngón chụm lại", "Thu về vừa khung gốc, không cắt hình", ICON_PINCH_IN)},
                    "Dùng khi xem toàn màn hình.")
    };

    private GestureGuide() {
    }

    /** Hộp rộng từ 560dp thì xếp các dòng thành hai cột cho vừa chiều cao màn hình ngang. */
    static int columns(int widthDp) {
        return widthDp >= 560 ? 2 : 1;
    }

    /** Chia các dòng thành từng nhóm `columns` dòng đứng cạnh nhau; nhóm cuối có thể ngắn hơn. */
    static Row[][] chunk(Row[] rows, int columns) {
        int per = Math.max(1, columns);
        Row[][] groups = new Row[(rows.length + per - 1) / per][];
        for (int g = 0; g < groups.length; g++) {
            int from = g * per;
            int to = Math.min(rows.length, from + per);
            Row[] group = new Row[to - from];
            System.arraycopy(rows, from, group, 0, group.length);
            groups[g] = group;
        }
        return groups;
    }

    static int count() {
        return PAGES.length;
    }

    static Page page(int index) {
        return PAGES[Math.max(0, Math.min(PAGES.length - 1, index))];
    }

    static boolean isFirst(int index) {
        return index <= 0;
    }

    static boolean isLast(int index) {
        return index >= PAGES.length - 1;
    }

    static int next(int index) {
        return Math.min(PAGES.length - 1, index + 1);
    }

    static int prev(int index) {
        return Math.max(0, index - 1);
    }
}
