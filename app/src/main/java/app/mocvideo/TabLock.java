package app.mocvideo;

import android.content.SharedPreferences;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Mật khẩu khóa tab Web. Chỉ lưu bản băm PBKDF2 có muối, không lưu mật khẩu thật.
 * Gõ sai nhiều lần liên tiếp thì phải chờ lâu dần mới được thử tiếp.
 */
final class TabLock {
    static final int MIN_LENGTH = 4;
    private static final int ITERATIONS = 120000;
    private static final String K_HASH = "lock_hash", K_FAILS = "lock_fails", K_UNTIL = "lock_until";

    private final SharedPreferences prefs;

    TabLock(SharedPreferences prefs) {
        this.prefs = prefs;
    }

    boolean isEnabled() {
        return prefs.getString(K_HASH, null) != null;
    }

    void setPassword(String password) {
        prefs.edit().putString(K_HASH, encode(password)).remove(K_FAILS).remove(K_UNTIL).commit();
    }

    void clear() {
        prefs.edit().remove(K_HASH).remove(K_FAILS).remove(K_UNTIL).commit();
    }

    /** Còn phải chờ bao nhiêu mili giây mới được thử mật khẩu (0 là thử được ngay). */
    long waitMs() {
        long until = prefs.getLong(K_UNTIL, 0);
        return Math.max(0, until - System.currentTimeMillis());
    }

    /** Kiểm tra mật khẩu. Đang bị chờ thì luôn trả false và không tính thêm lần sai. */
    boolean verify(String password) {
        if (waitMs() > 0) return false;
        String stored = prefs.getString(K_HASH, null);
        if (stored != null && matches(password, stored)) {
            resetFailures();
            return true;
        }
        int fails = prefs.getInt(K_FAILS, 0) + 1;
        long wait = lockoutMs(fails);
        prefs.edit().putInt(K_FAILS, fails)
                .putLong(K_UNTIL, wait > 0 ? System.currentTimeMillis() + wait : 0).commit();
        return false;
    }

    void resetFailures() {
        prefs.edit().remove(K_FAILS).remove(K_UNTIL).commit();
    }

    /** Thời gian chờ sau lần sai thứ n liên tiếp. */
    static long lockoutMs(int fails) {
        if (fails < 5) return 0;
        if (fails == 5) return 30000;
        if (fails == 6) return 60000;
        if (fails == 7) return 300000;
        return 900000;
    }

    // ---------------------------------------------------------------- băm mật khẩu

    /** Dạng lưu: "1$số vòng$muối$băm", muối và băm mã hóa base64. */
    static String encode(String password) {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        try {
            byte[] hash = pbkdf2(password, salt, ITERATIONS);
            return "1$" + ITERATIONS + "$" + Base64.getEncoder().encodeToString(salt) + "$"
                    + Base64.getEncoder().encodeToString(hash);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    static boolean matches(String password, String stored) {
        try {
            String[] p = stored.split("\\$");
            if (p.length != 4 || !p[0].equals("1")) return false;
            int iterations = Integer.parseInt(p[1]);
            if (iterations < 1000 || iterations > 5000000) return false;
            byte[] salt = Base64.getDecoder().decode(p[2]);
            byte[] expected = Base64.getDecoder().decode(p[3]);
            byte[] actual = pbkdf2(password, salt, iterations);
            return MessageDigest.isEqual(expected, actual);
        } catch (Exception e) {
            return false;
        }
    }

    private static byte[] pbkdf2(String password, byte[] salt, int iterations) throws GeneralSecurityException {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, iterations, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } finally {
            spec.clearPassword();
        }
    }
}
