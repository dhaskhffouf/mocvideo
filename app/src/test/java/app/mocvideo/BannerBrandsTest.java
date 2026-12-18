package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

public class BannerBrandsTest {

    private static final class Mem implements WebHistory.Storage {
        String data;
        int saves;

        @Override
        public String load() {
            return data;
        }

        @Override
        public void save(String json) {
            data = json;
            saves++;
        }
    }

    private static String read(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        return out.toString("UTF-8");
    }

    private static JSONObject vectors() throws Exception {
        return new JSONObject(read(BannerBrandsTest.class.getResourceAsStream("/banner_vectors.json")));
    }

    private static List<String> tokensOf(JSONObject v) throws Exception {
        JSONArray a = v.getJSONArray("tokens");
        List<String> list = new ArrayList<String>();
        for (int i = 0; i < a.length(); i++) list.add(a.getString(i));
        return list;
    }

    /** Cùng bộ ví dụ với test JS (banner_test.js) để hai bản không lệch nhau. */
    @Test
    public void sharedVectorsForHostAndText() throws Exception {
        JSONObject v = vectors();
        List<String> tokens = tokensOf(v);
        JSONArray hosts = v.getJSONArray("host");
        for (int i = 0; i < hosts.length(); i++) {
            JSONArray c = hosts.getJSONArray(i);
            assertEquals("host " + c.getString(0), c.getBoolean(1), BannerBrands.hostMatches(c.getString(0), tokens));
        }
        JSONArray texts = v.getJSONArray("text");
        for (int i = 0; i < texts.length(); i++) {
            JSONArray c = texts.getJSONArray(i);
            assertEquals("text " + c.getString(0), c.getBoolean(1), BannerBrands.textMatches(c.getString(0), tokens));
        }
    }

    @Test
    public void partMatchRules() {
        assertTrue(BannerBrands.partMatches("ok9", "ok9"));
        assertTrue(BannerBrands.partMatches("ok99", "ok9"));
        assertTrue(BannerBrands.partMatches("ok9vn", "ok9"));
        assertFalse(BannerBrands.partMatches("ok9x", "ok9"));
        assertFalse(BannerBrands.partMatches("ok", "ok9"));
        assertFalse(BannerBrands.partMatches("book9", "ok9"));
        assertFalse(BannerBrands.partMatches("ok9vnn", "ok9"));
        assertFalse(BannerBrands.partMatches("ok9v", "ok9"));
    }

    @Test
    public void nullInputsAreNoMatch() {
        List<String> t = Arrays.asList("ok9");
        assertFalse(BannerBrands.hostMatches(null, t));
        assertFalse(BannerBrands.textMatches(null, t));
        assertTrue(BannerBrands.parse(null).isEmpty());
    }

    @Test
    public void parseSkipsCommentsBlanksAndBadTokens() {
        String text = "# ghi chú\n\nOK9\n  fly88  \r\nsc88 # chú thích sau tên\nab\nthuong-hieu\nvnđ99\n"
                + "aaaaaaaaaaaaaaaaaaaaa\n#ok9\nok9\nxyz\n";
        assertEquals(Arrays.asList("ok9", "fly88", "sc88", "xyz"), BannerBrands.parse(text));
    }

    @Test
    public void tokenLengthLimits() {
        assertFalse(BannerBrands.isToken("ab"));
        assertTrue(BannerBrands.isToken("abc"));
        assertTrue(BannerBrands.isToken("aaaaaaaaaaaaaaaaaaaa")); // 20
        assertFalse(BannerBrands.isToken("aaaaaaaaaaaaaaaaaaaaa")); // 21
        assertFalse(BannerBrands.isToken("AB9"));
        assertFalse(BannerBrands.isToken("a_9"));
        assertFalse(BannerBrands.isToken(null));
    }

    @Test
    public void parseCapsTheListSize() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < BannerBrands.MAX_TOKENS + 50; i++) b.append("brand").append(i).append('\n');
        assertEquals(BannerBrands.MAX_TOKENS, BannerBrands.parse(b.toString()).size());
    }

    @Test
    public void usesBundledListUntilRemoteArrives() {
        Mem cache = new Mem();
        BannerBrands b = new BannerBrands("ok9\nfly88\n", cache);
        assertEquals(Arrays.asList("ok9", "fly88"), b.tokens());
        assertEquals("[\"ok9\",\"fly88\"]", b.json());
    }

    @Test
    public void validRemoteReplacesAndIsRememberedAcrossRestarts() {
        Mem cache = new Mem();
        BannerBrands b = new BannerBrands("ok9\n", cache);
        String remote = "# mới\nabc1\nabc2\nabc3\nabc4\nabc5\nabc6\n";
        assertTrue(b.acceptRemote(remote));
        assertEquals(6, b.tokens().size());
        assertEquals(remote, cache.data);
        BannerBrands after = new BannerBrands("ok9\n", cache); // mở lại app
        assertEquals(6, after.tokens().size());
        assertEquals("abc1", after.tokens().get(0));
    }

    @Test
    public void tooSmallOrJunkRemoteIsRejected() {
        Mem cache = new Mem();
        BannerBrands b = new BannerBrands("ok9\nfly88\n", cache);
        assertFalse(b.acceptRemote("<html>404 Not Found</html>"));
        assertFalse(b.acceptRemote("abc1\nabc2\nabc3\nabc4\n")); // mới 4 tên
        assertFalse(b.acceptRemote(null));
        assertFalse(b.acceptRemote(""));
        assertEquals(0, cache.saves);
        assertEquals(Arrays.asList("ok9", "fly88"), b.tokens());
        assertTrue(b.acceptRemote("abc1\nabc2\nabc3\nabc4\nabc5\n")); // đúng 5 tên thì nhận
    }

    @Test
    public void corruptCacheFallsBackToBundled() {
        Mem cache = new Mem();
        cache.data = "\u0000\u0001 rác";
        BannerBrands b = new BannerBrands("ok9\nfly88\n", cache);
        assertEquals(Arrays.asList("ok9", "fly88"), b.tokens());
        cache.data = "abc1\nabc2\n"; // còn hợp lệ nhưng quá ít
        assertEquals(2, new BannerBrands("ok9\nfly88\n", cache).tokens().size());
        assertEquals("ok9", new BannerBrands("ok9\nfly88\n", cache).tokens().get(0));
    }

    @Test
    public void worksWithoutCacheStorage() {
        BannerBrands b = new BannerBrands("ok9\nfly88\n", null);
        assertEquals(2, b.tokens().size());
        assertTrue(b.acceptRemote("abc1\nabc2\nabc3\nabc4\nabc5\n"));
        assertEquals(5, b.tokens().size());
        assertEquals("[]", new BannerBrands(null, null).json());
    }

    @Test
    public void bundledAssetFileIsWellFormed() throws Exception {
        File f = new File("src/main/assets/banner_brands.txt");
        if (!f.exists()) f = new File("app/src/main/assets/banner_brands.txt");
        assertTrue("Không thấy " + f.getAbsolutePath(), f.exists());
        String text = read(new FileInputStream(f));
        List<String> tokens = BannerBrands.parse(text);
        assertTrue(tokens.size() >= 30);
        assertTrue(tokens.contains("ok9"));
        assertTrue(tokens.contains("fly88"));
        assertTrue(tokens.contains("sc88"));
        // mọi dòng không phải ghi chú đều phải là tên hợp lệ (tránh gõ sai mà bị bỏ qua âm thầm)
        for (String line : text.split("\\r?\\n")) {
            String t = line.trim();
            if (t.isEmpty() || t.startsWith("#")) continue;
            assertTrue("Dòng sai định dạng: " + t, BannerBrands.isToken(t));
        }
        assertNull(null);
    }
}
