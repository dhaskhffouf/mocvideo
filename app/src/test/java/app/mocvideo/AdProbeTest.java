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
                + "\"fk\":[\"adPlacementRenderer\"],\"ck\":[\"config\",\"renderer\"],\"st\":\"-1\",\"cut\":6,\"ps\":\"OK\"}";
        String line = AdProbe.describe("sau khi trang tải", wrap(json));
        assertTrue(line, line.startsWith("Dữ liệu quảng cáo của trang (sau khi trang tải, nguồn trình phát): "
                + "adPlacements 3 mục, adSlots 5 mục, playerAds 0 mục, adBreakHeartbeatParams chuỗi 120 ký tự"));
        assertTrue(line, line.contains(" | đoạn cắt mốc quảng cáo: đã bỏ 6 mục | trang báo trạng thái phát: OK | trạng thái quảng cáo của trình phát: -1"));
        assertTrue(line, line.contains(" | adPlacements: START từ 0,0 s; MILLISECONDS 600,0–601,0 s; END"));
        assertTrue(line, line.contains(" | adSlots: PLAYER_BYTES (PREROLL); IN_PLAYER"));
        assertTrue(line, line.contains(" | playerAds: playerLegacyDesktopWatchAdsRenderer"));
        assertTrue(line, line.contains(" | cấu trúc adPlacements[0]: adPlacementRenderer → config, renderer"));
        assertFalse(line, line.contains("\n"));
    }

    @Test
    public void pageWithoutAdKeysSaysSo() {
        String line = AdProbe.describe("lúc quảng cáo xuất hiện", wrap("{\"ok\":1,\"src\":\"trang\",\"k\":[],\"pl\":[],\"sl\":[],\"pa\":[],\"fk\":[],\"ck\":[],\"st\":\"\"}"));
        assertEquals("Dữ liệu quảng cáo của trang (lúc quảng cáo xuất hiện, nguồn trang): không có khóa nào liên quan quảng cáo"
                + " | đoạn cắt mốc quảng cáo: chưa nạp", line);
    }

    @Test
    public void notReadyAndErrorsAreExplained() {
        assertEquals("Dữ liệu quảng cáo của trang (x): trang chưa có dữ liệu video để đọc | đoạn cắt mốc quảng cáo: chưa nạp",
                AdProbe.describe("x", wrap("{\"ok\":0}")));
        assertEquals("Dữ liệu quảng cáo của trang (x): trang chưa có dữ liệu video để đọc | đoạn cắt mốc quảng cáo: đã bỏ 0 mục",
                AdProbe.describe("x", wrap("{\"ok\":0,\"cut\":0}")));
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
        String longName = "playerLegacyDesktopWatchAdsRenderer+instreamVideoAdRenderer+linearAdSequenceRenderer+x";
        String json = "{\"ok\":1,\"src\":\"trang\",\"k\":[[\"adPlacements\",\"a8\"]],\"pl\":[" + pl + "],\"sl\":[" + sl + "],"
                + "\"pa\":[\"" + longName + "\",\"" + longName + "\",\"" + longName + "\",\"" + longName + "\"]}";
        String line = AdProbe.describe("a", wrap(json));
        assertEquals(AdProbe.MAX_LINE + 1, line.length());
        assertTrue(line, line.endsWith("…"));
    }

    @Test
    public void cutCountAndPlayabilityComeBeforeLongListsSoTheyAreNeverCutOff() {
        StringBuilder pl = new StringBuilder();
        for (int i = 0; i < 8; i++) {
            if (i > 0) pl.append(',');
            pl.append("[\"AD_PLACEMENT_KIND_MILLISECONDS\",").append(332100 + i * 100000).append(',').append(432100 + i * 100000).append(']');
        }
        String json = "{\"ok\":1,\"src\":\"trình phát\",\"k\":[[\"adPlacements\",\"a9\"],[\"playerAds\",\"a1\"]],\"pl\":[" + pl
                + "],\"sl\":[],\"pa\":[\"playerLegacyDesktopWatchAdsRenderer\"],\"fk\":[\"adPlacementRenderer\"],\"ck\":[\"config\",\"renderer\",\"adSlotLoggingData\"],"
                + "\"st\":\"-1\",\"cut\":10,\"ps\":\"OK\"}";
        String line = AdProbe.describe("2,5 s sau khi trang tải xong", wrap(json));
        int cutAt = line.indexOf("đoạn cắt mốc quảng cáo: đã bỏ 10 mục");
        int listAt = line.indexOf("adPlacements: MILLISECONDS");
        assertTrue(line, cutAt > 0 && listAt > cutAt);
        assertTrue(line, line.indexOf("trạng thái quảng cáo của trình phát: -1") < listAt);
        assertTrue(line, line.contains("MILLISECONDS 332,1–432,1 s; MILLISECONDS 432,1–532,1 s"));
        assertTrue("dòng phải đủ ngắn để cấu trúc ở đuôi còn", line.length() < AdProbe.MAX_LINE);
        assertTrue(line, line.endsWith("cấu trúc adPlacements[0]: adPlacementRenderer → config, renderer, adSlotLoggingData"));
    }

    @Test
    public void scriptReadsCutCounterAndPlayability() {
        assertTrue(AdProbe.JS.contains("window.__mocCut"));
        assertTrue(AdProbe.JS.contains("playabilityStatus"));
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

    @Test
    public void cutCuesAreListedSortedAfterTheCutCount() {
        String json = "{\"ok\":1,\"src\":\"trình phát\",\"k\":[[\"adBreakHeartbeatParams\",\"s8\"]],\"pl\":[],\"sl\":[],\"pa\":[],\"fk\":[],\"ck\":[],"
                + "\"st\":\"-1\",\"cut\":10,\"ps\":\"OK\",\"cues\":[568100,332100,1252800]}";
        String line = AdProbe.describe("x", wrap(json));
        assertTrue(line, line.contains("đoạn cắt mốc quảng cáo: đã bỏ 10 mục | mốc quảng cáo đã cắt: 5:32, 9:28, 20:52 (tổng 3) | trang báo trạng thái phát: OK"));
    }

    @Test
    public void manyCuesAreCutAfterTwelveButTotalIsKept() {
        StringBuilder cues = new StringBuilder();
        for (int i = 1; i <= 28; i++) {
            if (i > 1) cues.append(',');
            cues.append(i * 60000);
        }
        String json = "{\"ok\":1,\"src\":\"trang\",\"k\":[],\"cut\":28,\"cues\":[" + cues + "]}";
        String line = AdProbe.describe("x", wrap(json));
        assertTrue(line, line.contains("mốc quảng cáo đã cắt: 1:00, 2:00, 3:00, 4:00, 5:00, 6:00, 7:00, 8:00, 9:00, 10:00, 11:00, 12:00, … (tổng 28)"));
    }

    @Test
    public void noCuesMeansNoCuesText() {
        String json = "{\"ok\":1,\"src\":\"trang\",\"k\":[],\"cut\":0,\"cues\":[]}";
        assertFalse(AdProbe.describe("x", wrap(json)), AdProbe.describe("x", wrap(json)).contains("mốc quảng cáo đã cắt"));
        String junk = "{\"ok\":1,\"src\":\"trang\",\"k\":[],\"cut\":0,\"cues\":[0,-5]}";
        assertFalse(AdProbe.describe("x", wrap(junk)).contains("mốc quảng cáo đã cắt"));
    }
}
