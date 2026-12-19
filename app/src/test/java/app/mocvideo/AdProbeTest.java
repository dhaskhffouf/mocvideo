package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AdProbeTest {
    /** Dựng kết quả giống WebView trả về: chuỗi JSON bọc thêm một lớp nháy kép. */
    private static String wrap(String json) {
        return "\"" + json.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    @Test
    public void fullPageDataIsSummarisedInOneLine() {
        String json = "{\"ok\":1,\"src\":\"trình phát\","
                + "\"k\":[[\"adPlacements\",\"a3\"],[\"adSlots\",\"a5\"],[\"playerAds\",\"a0\"],[\"adBreakHeartbeatParams\",\"s120\"]],"
                + "\"pl\":[[\"AD_PLACEMENT_KIND_START\",0,-1],[\"AD_PLACEMENT_KIND_MILLISECONDS\",600000,601000],[\"AD_PLACEMENT_KIND_END\",-1,-1]],"
                + "\"sl\":[[\"SLOT_TYPE_PLAYER_BYTES\",\"SLOT_PHYSICAL_POSITION_PREROLL\"],[\"SLOT_TYPE_IN_PLAYER\",\"\"]],"
                + "\"pa\":[\"playerLegacyDesktopWatchAdsRenderer\"],"
                + "\"fk\":[\"adPlacementRenderer\"],\"ck\":[\"config\",\"renderer\"],\"st\":\"-1\"}";
        String line = AdProbe.describe("sau khi trang tải", wrap(json));
        assertTrue(line, line.startsWith("Dữ liệu quảng cáo của trang (sau khi trang tải, nguồn trình phát): "
                + "adPlacements 3 mục, adSlots 5 mục, playerAds 0 mục, adBreakHeartbeatParams chuỗi 120 ký tự"));
        assertTrue(line, line.contains(" | adPlacements: START từ giây 0,0 s; MILLISECONDS từ giây 600,0 s đến giây 601,0 s; END"));
        assertTrue(line, line.contains(" | adSlots: PLAYER_BYTES (PREROLL); IN_PLAYER"));
        assertTrue(line, line.contains(" | playerAds: playerLegacyDesktopWatchAdsRenderer"));
        assertTrue(line, line.contains(" | cấu trúc adPlacements[0]: adPlacementRenderer → config, renderer"));
        assertTrue(line, line.endsWith(" | trạng thái quảng cáo của trình phát: -1"));
        assertFalse(line, line.contains("\n"));
    }

    @Test
    public void pageWithoutAdKeysSaysSo() {
        String line = AdProbe.describe("lúc quảng cáo xuất hiện", wrap("{\"ok\":1,\"src\":\"trang\",\"k\":[],\"pl\":[],\"sl\":[],\"pa\":[],\"fk\":[],\"ck\":[],\"st\":\"\"}"));
        assertEquals("Dữ liệu quảng cáo của trang (lúc quảng cáo xuất hiện, nguồn trang): không có khóa nào liên quan quảng cáo", line);
    }

    @Test
    public void notReadyAndErrorsAreExplained() {
        assertEquals("Dữ liệu quảng cáo của trang (x): trang chưa có dữ liệu video để đọc", AdProbe.describe("x", wrap("{\"ok\":0}")));
        assertEquals("Dữ liệu quảng cáo của trang (x): lỗi khi đọc TypeError", AdProbe.describe("x", wrap("{\"ok\":-1,\"e\":\"TypeError\"}")));
        assertEquals("Dữ liệu quảng cáo của trang (x): không đọc được", AdProbe.describe("x", null));
        assertEquals("Dữ liệu quảng cáo của trang (x): không đọc được", AdProbe.describe("x", "null"));
        assertEquals("Dữ liệu quảng cáo của trang (x): không đọc được kết quả", AdProbe.describe("x", "\"không phải json\""));
    }

    @Test
    public void unknownKindsAndMissingFieldsDoNotBreakTheLine() {
        String json = "{\"ok\":1,\"src\":\"trang\",\"k\":[[\"adSlots\",\"a1\"]],\"pl\":[[\"\",-1,-1]],\"sl\":[[\"\",\"\"]],\"pa\":[\"\"],\"fk\":[],\"ck\":[]}";
        String line = AdProbe.describe("a", wrap(json));
        assertTrue(line, line.contains("adSlots 1 mục"));
        assertTrue(line, line.contains(" | adPlacements: ?"));
        assertTrue(line, line.contains(" | adSlots: ?"));
        assertTrue(line, line.contains(" | playerAds: ?"));
        assertFalse(line, line.contains("cấu trúc"));
        assertFalse(line, line.contains("trạng thái"));
    }

    @Test
    public void longLineIsCut() {
        StringBuilder pl = new StringBuilder();
        for (int i = 0; i < 8; i++) {
            if (i > 0) pl.append(',');
            pl.append("[\"AD_PLACEMENT_KIND_MILLISECONDS\",").append(100000 * (i + 1)).append(',').append(100000 * (i + 1) + 1000).append(']');
        }
        StringBuilder sl = new StringBuilder();
        for (int i = 0; i < 8; i++) {
            if (i > 0) sl.append(',');
            sl.append("[\"SLOT_TYPE_PLAYER_BYTES_VERY_LONG_NAME_NUMBER_").append(i).append("\",\"SLOT_PHYSICAL_POSITION_MIDROLL_LONG\"]");
        }
        String json = "{\"ok\":1,\"src\":\"trang\",\"k\":[[\"adPlacements\",\"a8\"]],\"pl\":[" + pl + "],\"sl\":[" + sl + "]}";
        String line = AdProbe.describe("a", wrap(json));
        assertEquals(AdProbe.MAX_LINE + 1, line.length());
        assertTrue(line, line.endsWith("…"));
    }

    @Test
    public void scriptIsReadOnly() {
        String js = AdProbe.JS;
        // chỉ đọc: không gán vào trang, không gọi hàm làm đổi trạng thái, không đụng tới cookie hay địa chỉ
        for (String banned : new String[] {"document.cookie", "location", "localStorage", ".click(", ".play(", ".pause(", "XMLHttpRequest", "fetch(", "innerHTML", ".src", "currentTime"}) {
            assertFalse(banned, js.contains(banned));
        }
        assertTrue(js.contains("getPlayerResponse"));
        assertTrue(js.contains("ytInitialPlayerResponse"));
    }
}
