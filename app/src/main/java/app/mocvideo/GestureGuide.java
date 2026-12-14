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

    /** Một dòng hướng dẫn: cử chỉ và tác dụng của nó. */
    static final class Row {
        final String gesture, effect;

        Row(String gesture, String effect) {
            this.gesture = gesture;
            this.effect = effect;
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
                    "Đặt ngón vào đúng vùng rồi vuốt lên hoặc xuống. Sát mép trên màn hình không nhận vuốt, để kéo thanh thông báo không chỉnh nhầm."),
            new Page("Tua và tăng tốc", null,
                    new Row[]{
                            new Row("Chạm đúp bên trái hoặc phải", "Tua lùi hoặc tới 10 giây, chạm thêm để tua tiếp"),
                            new Row("Kéo ngang", "Tua theo ngón tay"),
                            new Row("Giữ ngón yên", "Phát nhanh 2x, thả ra thì về tốc độ cũ"),
                            new Row("Chạm giữa màn hình", "Hiện hoặc ẩn các nút điều khiển")},
                    null),
            new Page("Phóng to và thu nhỏ hình", null,
                    new Row[]{
                            new Row("Hai ngón banh ra", "Phóng to cho hình lấp đầy màn hình"),
                            new Row("Hai ngón chụm lại", "Thu về vừa khung gốc, không cắt hình")},
                    "Dùng khi xem toàn màn hình.")
    };

    private GestureGuide() {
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
