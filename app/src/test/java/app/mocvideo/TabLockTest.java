package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import android.content.SharedPreferences;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public class TabLockTest {
    /** SharedPreferences giả lưu trong bộ nhớ, đủ cho TabLock. */
    static final class FakePrefs implements SharedPreferences {
        final Map<String, Object> data = new HashMap<String, Object>();

        public Map<String, ?> getAll() {
            return data;
        }

        public String getString(String k, String d) {
            return data.containsKey(k) ? (String) data.get(k) : d;
        }

        public Set<String> getStringSet(String k, Set<String> d) {
            return d;
        }

        public int getInt(String k, int d) {
            return data.containsKey(k) ? (Integer) data.get(k) : d;
        }

        public long getLong(String k, long d) {
            return data.containsKey(k) ? (Long) data.get(k) : d;
        }

        public float getFloat(String k, float d) {
            return d;
        }

        public boolean getBoolean(String k, boolean d) {
            return data.containsKey(k) ? (Boolean) data.get(k) : d;
        }

        public boolean contains(String k) {
            return data.containsKey(k);
        }

        public Editor edit() {
            return new Editor() {
                final Map<String, Object> put = new HashMap<String, Object>();
                final java.util.List<String> remove = new java.util.ArrayList<String>();

                public Editor putString(String k, String v) {
                    put.put(k, v);
                    return this;
                }

                public Editor putStringSet(String k, Set<String> v) {
                    return this;
                }

                public Editor putInt(String k, int v) {
                    put.put(k, v);
                    return this;
                }

                public Editor putLong(String k, long v) {
                    put.put(k, v);
                    return this;
                }

                public Editor putFloat(String k, float v) {
                    return this;
                }

                public Editor putBoolean(String k, boolean v) {
                    put.put(k, v);
                    return this;
                }

                public Editor remove(String k) {
                    remove.add(k);
                    return this;
                }

                public Editor clear() {
                    data.clear();
                    return this;
                }

                public boolean commit() {
                    for (String k : remove) data.remove(k);
                    data.putAll(put);
                    return true;
                }

                public void apply() {
                    commit();
                }
            };
        }

        public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {
        }

        public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {
        }
    }

    @Test
    public void startsDisabledAndEnablesWithPassword() {
        TabLock lock = new TabLock(new FakePrefs());
        assertFalse(lock.isEnabled());
        lock.setPassword("matkhau1");
        assertTrue(lock.isEnabled());
    }

    @Test
    public void acceptsRightPasswordRejectsWrongOnes() {
        TabLock lock = new TabLock(new FakePrefs());
        lock.setPassword("Mật khẩu 123");
        assertTrue(lock.verify("Mật khẩu 123"));
        assertFalse(lock.verify("mật khẩu 123"));
        assertFalse(lock.verify("Mật khẩu 12"));
        assertFalse(lock.verify(""));
    }

    @Test
    public void storesOnlyAHashNeverThePassword() {
        FakePrefs prefs = new FakePrefs();
        new TabLock(prefs).setPassword("bimat-9876");
        String stored = prefs.getString("lock_hash", null);
        assertTrue(stored.startsWith("1$120000$"));
        assertFalse(stored.contains("bimat"));
        assertFalse(prefs.data.toString().contains("bimat-9876"));
    }

    @Test
    public void saltMakesTwoHashesOfSamePasswordDiffer() {
        String a = TabLock.encode("cungmatkhau");
        String b = TabLock.encode("cungmatkhau");
        assertNotEquals(a, b);
        assertTrue(TabLock.matches("cungmatkhau", a));
        assertTrue(TabLock.matches("cungmatkhau", b));
    }

    @Test
    public void malformedStoredValuesNeverMatch() {
        assertFalse(TabLock.matches("x", ""));
        assertFalse(TabLock.matches("x", "1$120000$abc"));
        assertFalse(TabLock.matches("x", "2$120000$AAAA$AAAA"));
        assertFalse(TabLock.matches("x", "1$notanumber$AAAA$AAAA"));
        assertFalse(TabLock.matches("x", "1$1$AAAA$AAAA")); // quá ít vòng lặp, coi là hỏng
        assertFalse(TabLock.matches("x", "1$120000$!!!$!!!"));
    }

    @Test
    public void lockoutScheduleGrows() {
        assertEquals(0, TabLock.lockoutMs(0));
        assertEquals(0, TabLock.lockoutMs(4));
        assertEquals(30000, TabLock.lockoutMs(5));
        assertEquals(60000, TabLock.lockoutMs(6));
        assertEquals(300000, TabLock.lockoutMs(7));
        assertEquals(900000, TabLock.lockoutMs(8));
        assertEquals(900000, TabLock.lockoutMs(50));
    }

    @Test
    public void fiveWrongAttemptsForceAWaitAndRightPasswordCannotSkipIt() {
        TabLock lock = new TabLock(new FakePrefs());
        lock.setPassword("dungroi");
        for (int i = 0; i < 4; i++) {
            assertFalse(lock.verify("sai" + i));
            assertEquals(0, lock.waitMs());
        }
        assertFalse(lock.verify("sai4"));
        long wait = lock.waitMs();
        assertTrue("phải chờ khoảng 30 giây, thực tế " + wait, wait > 25000 && wait <= 30000);
        assertFalse("đang bị chờ thì mật khẩu đúng cũng chưa được", lock.verify("dungroi"));
    }

    @Test
    public void rightPasswordResetsTheFailureCounter() {
        TabLock lock = new TabLock(new FakePrefs());
        lock.setPassword("dungroi");
        for (int i = 0; i < 4; i++) lock.verify("sai");
        assertTrue(lock.verify("dungroi"));
        for (int i = 0; i < 4; i++) {
            assertFalse(lock.verify("sai"));
            assertEquals(0, lock.waitMs()); // đếm lại từ đầu, chưa tới 5 lần
        }
    }

    @Test
    public void resetFailuresAndClear() {
        TabLock lock = new TabLock(new FakePrefs());
        lock.setPassword("dungroi");
        for (int i = 0; i < 5; i++) lock.verify("sai");
        assertTrue(lock.waitMs() > 0);
        lock.resetFailures(); // mở bằng sinh trắc thành công
        assertEquals(0, lock.waitMs());
        lock.clear();
        assertFalse(lock.isEnabled());
        assertFalse(lock.verify("dungroi"));
    }
}
