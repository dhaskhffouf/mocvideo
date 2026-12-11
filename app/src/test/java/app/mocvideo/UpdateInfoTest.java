package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;

import org.json.JSONException;
import org.junit.Test;

public class UpdateInfoTest {

    private static String json(String url) {
        return "{\"versionCode\": 8, \"versionName\": \"1.7\", \"apkUrl\": \"" + url + "\", \"notes\": \"Sửa lỗi\"}";
    }

    @Test
    public void readsVersionFile() throws Exception {
        UpdateInfo info = UpdateInfo.parse("﻿" + json(UpdateInfo.APK_PREFIX + "v1.7/MocVideo_v1.7.apk"));
        assertEquals("1.7", info.versionName);
        assertEquals("Sửa lỗi", info.notes);
        assertTrue(info.newerThan(7));
        assertFalse(info.newerThan(8));
        assertFalse(info.newerThan(9));
    }

    @Test
    public void rejectsApkFromElsewhere() throws Exception {
        for (String url : new String[]{"https://evil.com/a.apk", "http://github.com/dhaskhffouf/mocvideo/releases/download/a.apk",
                "https://github.com/someone/else/releases/download/v1/a.apk"}) {
            try {
                UpdateInfo.parse(json(url));
                fail(url);
            } catch (JSONException expected) {
                // đúng
            }
        }
    }

    /** version.json trong kho phải đọc được, nếu không app sẽ báo lỗi cho người dùng. */
    @Test
    public void repositoryVersionFileIsValid() throws Exception {
        File file = new File("version.json");
        if (!file.isFile()) file = new File("../version.json");
        InputStream in = new FileInputStream(file);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        UpdateInfo.parse(out.toString("UTF-8"));
    }
}
