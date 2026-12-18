package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SafetyNoticeTest {

    @Test
    public void sslReasonsAreDistinctAndVietnamese() {
        int[] codes = {SafetyNotice.SSL_NOTYETVALID, SafetyNotice.SSL_EXPIRED, SafetyNotice.SSL_IDMISMATCH,
                SafetyNotice.SSL_UNTRUSTED, SafetyNotice.SSL_DATE_INVALID, SafetyNotice.SSL_INVALID};
        java.util.Set<String> reasons = new java.util.HashSet<String>();
        for (int c : codes) {
            SafetyNotice n = SafetyNotice.ssl("a.com", c);
            assertEquals("Kết nối không an toàn", n.title);
            assertEquals("Lý do", n.boxLabel);
            assertTrue(n.message.startsWith("Trang a.com "));
            assertTrue(n.message.endsWith("như mật khẩu hay số thẻ."));
            assertFalse(n.danger);
            assertEquals("Không an toàn", n.addressLabel);
            assertTrue(n.detailsCollapsible);
            reasons.add(n.boxValue);
        }
        assertEquals(6, reasons.size());
    }

    @Test
    public void sslExpiredMatchesMockup() {
        SafetyNotice n = SafetyNotice.ssl("haivan-tin.vn", SafetyNotice.SSL_EXPIRED);
        assertEquals("Chứng chỉ đã hết hạn", n.boxValue);
        assertEquals("Trang haivan-tin.vn có chứng chỉ bảo mật đã hết hạn. Kẻ xấu có thể đọc hoặc sửa thông tin bạn gửi đi, như mật khẩu hay số thẻ.", n.message);
        assertTrue(n.details.startsWith("Không có nút cho qua."));
        assertEquals("haivan-tin.vn", n.host);
    }

    @Test
    public void unknownSslCodeFallsBackToInvalid() {
        assertEquals("Chứng chỉ không hợp lệ", SafetyNotice.ssl("a.com", 99).boxValue);
        assertEquals("Chứng chỉ không hợp lệ", SafetyNotice.ssl("a.com", -1).boxValue);
        assertEquals("Chứng chỉ không hợp lệ", SafetyNotice.ssl("a.com", SafetyNotice.SSL_INVALID).boxValue);
    }

    @Test
    public void clockHintOnlyForDateRelatedErrors() {
        assertTrue(SafetyNotice.ssl("a.com", SafetyNotice.SSL_EXPIRED).details.contains("ngày giờ trên máy"));
        assertTrue(SafetyNotice.ssl("a.com", SafetyNotice.SSL_NOTYETVALID).details.contains("ngày giờ trên máy"));
        assertTrue(SafetyNotice.ssl("a.com", SafetyNotice.SSL_DATE_INVALID).details.contains("ngày giờ trên máy"));
        assertFalse(SafetyNotice.ssl("a.com", SafetyNotice.SSL_IDMISMATCH).details.contains("ngày giờ"));
        assertFalse(SafetyNotice.ssl("a.com", SafetyNotice.SSL_UNTRUSTED).details.contains("ngày giờ"));
    }

    @Test
    public void sslNeverOffersAWayThrough() {
        for (int c = -1; c <= 6; c++) {
            SafetyNotice n = SafetyNotice.ssl("a.com", c);
            String all = (n.title + " " + n.message + " " + n.details + " " + n.boxValue).toLowerCase();
            assertFalse(all.contains("vẫn vào"));
            assertFalse(all.contains("tiếp tục truy cập"));
            assertFalse(all.contains("bỏ qua cảnh báo"));
            assertFalse(all.contains("đổi mạng"));
            assertFalse(all.contains("wi-fi"));
        }
    }

    @Test
    public void emptyHostIsHandled() {
        assertTrue(SafetyNotice.ssl("", SafetyNotice.SSL_EXPIRED).message.startsWith("Trang này "));
        assertTrue(SafetyNotice.ssl(null, SafetyNotice.SSL_EXPIRED).message.startsWith("Trang này "));
        assertEquals("", SafetyNotice.ssl(null, 1).host);
        assertTrue(SafetyNotice.threat("  ", SafetyNotice.THREAT_PHISHING).message.contains("trang này giả mạo"));
        assertTrue(SafetyNotice.threat(null, 9).message.contains("trang này không an toàn"));
    }

    @Test
    public void threatPhishingMatchesMockup() {
        SafetyNotice n = SafetyNotice.threat("vcb-xacminh.top", SafetyNotice.THREAT_PHISHING);
        assertEquals("Trang này có thể lừa đảo", n.title);
        assertEquals("Loại cảnh báo", n.boxLabel);
        assertEquals("Web lừa đảo (phishing)", n.boxValue);
        assertEquals("Google Safe Browsing báo trang vcb-xacminh.top giả mạo hoặc chứa mã độc. Đừng nhập mật khẩu, số thẻ hay mã OTP vào đây.", n.message);
        assertTrue(n.danger);
        assertEquals("Nguy hiểm", n.addressLabel);
        assertFalse(n.detailsCollapsible);
        assertTrue(n.details.contains("Google Play Services"));
    }

    @Test
    public void threatKindsAreDistinct() {
        int[] kinds = {SafetyNotice.THREAT_UNKNOWN, SafetyNotice.THREAT_MALWARE, SafetyNotice.THREAT_PHISHING,
                SafetyNotice.THREAT_UNWANTED_SOFTWARE, SafetyNotice.THREAT_BILLING};
        java.util.Set<String> titles = new java.util.HashSet<String>();
        java.util.Set<String> values = new java.util.HashSet<String>();
        for (int k : kinds) {
            SafetyNotice n = SafetyNotice.threat("x.top", k);
            assertTrue(n.danger);
            assertTrue(n.message.contains("x.top"));
            titles.add(n.title);
            values.add(n.boxValue);
        }
        assertEquals(5, titles.size());
        assertEquals(5, values.size());
        assertEquals(SafetyNotice.threat("x.top", 77).title, SafetyNotice.threat("x.top", 0).title);
        assertNotEquals(SafetyNotice.ssl("x.top", 1).title, SafetyNotice.threat("x.top", 2).title);
    }

    @Test
    public void httpWarnsOnlyForRealInternetHosts() {
        assertTrue(SafetyNotice.httpWarns("http://dienmay-cu.vn/login"));
        assertTrue(SafetyNotice.httpWarns("HTTP://Example.com"));
        assertTrue(SafetyNotice.httpWarns("http://example.com:8080/x?y=1#z"));
        assertTrue(SafetyNotice.httpWarns("http://8.8.8.8/"));
        assertTrue(SafetyNotice.httpWarns("http://172.32.0.1/"));
        assertTrue(SafetyNotice.httpWarns("http://u:p@example.com/"));
        assertFalse(SafetyNotice.httpWarns("https://example.com/login"));
        assertFalse(SafetyNotice.httpWarns(null));
        assertFalse(SafetyNotice.httpWarns(""));
        assertFalse(SafetyNotice.httpWarns("about:blank"));
        assertFalse(SafetyNotice.httpWarns("http://"));
        assertFalse(SafetyNotice.httpWarns("ftp://example.com"));
        assertFalse(SafetyNotice.httpWarns("http://localhost:3000/"));
        assertFalse(SafetyNotice.httpWarns("http://127.0.0.1:8080/x"));
        assertFalse(SafetyNotice.httpWarns("http://192.168.1.1/admin"));
        assertFalse(SafetyNotice.httpWarns("http://10.1.2.3/"));
        assertFalse(SafetyNotice.httpWarns("http://172.16.5.5/"));
        assertFalse(SafetyNotice.httpWarns("http://172.31.255.255/"));
        assertFalse(SafetyNotice.httpWarns("http://169.254.1.1/"));
        assertFalse(SafetyNotice.httpWarns("http://may-in.local/"));
        assertFalse(SafetyNotice.httpWarns("http://nas.lan/"));
        assertFalse(SafetyNotice.httpWarns("http://app.localhost/"));
        assertFalse(SafetyNotice.httpWarns("http://[::1]:8080/"));
    }

    @Test
    public void hostFollowedByLocalLookingTextIsNotLocal() {
        assertTrue(SafetyNotice.httpWarns("http://example.com/localhost"));
        assertTrue(SafetyNotice.httpWarns("http://example.com/?u=http://127.0.0.1"));
        assertTrue(SafetyNotice.httpWarns("http://localhost.evil.com/"));
        assertTrue(SafetyNotice.httpWarns("http://192.168.1.1.evil.com/"));
        assertTrue(SafetyNotice.httpWarns("http://127.0.0.1@evil.com/"));
    }

    @Test
    public void localHostRules() {
        assertTrue(SafetyNotice.isLocalHost("LOCALHOST"));
        assertTrue(SafetyNotice.isLocalHost("localhost."));
        assertTrue(SafetyNotice.isLocalHost("10.255.255.255"));
        assertFalse(SafetyNotice.isLocalHost("11.0.0.1"));
        assertFalse(SafetyNotice.isLocalHost("172.15.0.1"));
        assertFalse(SafetyNotice.isLocalHost("172.32.0.1"));
        assertFalse(SafetyNotice.isLocalHost("192.169.0.1"));
        assertFalse(SafetyNotice.isLocalHost("300.1.1.1"));
        assertFalse(SafetyNotice.isLocalHost("1.2.3"));
        assertFalse(SafetyNotice.isLocalHost("a.b.c.d"));
        assertFalse(SafetyNotice.isLocalHost("1234.1.1.1"));
        assertFalse(SafetyNotice.isLocalHost("1..1.1"));
    }

    @Test
    public void passwordFieldResultParsing() {
        assertTrue(SafetyNotice.hasPasswordField("1"));
        assertTrue(SafetyNotice.hasPasswordField(" 1 "));
        assertFalse(SafetyNotice.hasPasswordField("0"));
        assertFalse(SafetyNotice.hasPasswordField("null"));
        assertFalse(SafetyNotice.hasPasswordField(""));
        assertFalse(SafetyNotice.hasPasswordField(null));
        assertFalse(SafetyNotice.hasPasswordField("\"1\""));
        assertFalse(SafetyNotice.hasPasswordField("11"));
    }

    @Test
    public void constantsMatchMockup() {
        assertEquals("Quay lại an toàn", SafetyNotice.BACK_LABEL);
        assertEquals("Trang này không mã hóa (http)", SafetyNotice.HTTP_TITLE);
        assertEquals("Không bảo mật", SafetyNotice.LABEL_HTTP);
        assertTrue(SafetyNotice.PASSWORD_FIELD_JS.contains("input[type=password]"));
    }

    @Test
    public void userInfoQueryAndFragmentDoNotHideLocalHosts() {
        assertFalse(SafetyNotice.httpWarns("http://admin@192.168.1.1/"));
        assertFalse(SafetyNotice.httpWarns("http://a@b@localhost/"));
        assertFalse(SafetyNotice.httpWarns("http://localhost?x=1"));
        assertFalse(SafetyNotice.httpWarns("http://localhost#a"));
        assertFalse(SafetyNotice.httpWarns("http://192.168.0.1?x=1"));
        assertTrue(SafetyNotice.httpWarns("http://a@example.com?x=localhost"));
    }

    @Test
    public void ipv4PartsAreRangeChecked() {
        assertFalse(SafetyNotice.isLocalHost("127.0.0.256"));
        assertFalse(SafetyNotice.isLocalHost("10.300.1.1"));
        assertFalse(SafetyNotice.isLocalHost("99999999999.1.1.1"));
        assertTrue(SafetyNotice.isLocalHost("127.0.0.255"));
    }

    @Test
    public void hostIsTrimmedInMessages() {
        assertTrue(SafetyNotice.ssl(" a.com ", SafetyNotice.SSL_EXPIRED).message.startsWith("Trang a.com có"));
        assertTrue(SafetyNotice.threat(" a.com ", SafetyNotice.THREAT_MALWARE).message.contains("trang a.com phát tán"));
    }
}
