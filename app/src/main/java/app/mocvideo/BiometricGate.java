package app.mocvideo;

import android.annotation.TargetApi;
import android.app.Activity;
import android.content.Context;
import android.content.DialogInterface;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Build;
import android.os.CancellationSignal;

/**
 * Mở khóa bằng vân tay hoặc khuôn mặt qua hộp thoại sinh trắc học của hệ thống (Android 9 trở lên).
 * Máy cũ hơn, máy chưa đăng ký vân tay/khuôn mặt hoặc khi sinh trắc bị khóa tạm thì báo để chuyển sang mật khẩu.
 */
final class BiometricGate {
    interface Callback {
        void onSuccess();

        /** Người dùng bấm "Dùng mật khẩu", hoặc máy không dùng được sinh trắc lúc này. */
        void onUsePassword();

        /** Người dùng đóng hộp thoại hoặc hộp thoại bị hủy (ví dụ app ra nền). */
        void onCancelled();
    }

    private CancellationSignal cancel;
    private boolean finished = true;

    /** Máy có thể thử mở khóa bằng sinh trắc không. */
    static boolean isAvailable(Context context) {
        if (Build.VERSION.SDK_INT < 28) return false;
        return check(context);
    }

    @TargetApi(28)
    private static boolean check(Context context) {
        if (Build.VERSION.SDK_INT >= 30) {
            BiometricManager m = context.getSystemService(BiometricManager.class);
            return m != null && m.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK)
                    == BiometricManager.BIOMETRIC_SUCCESS;
        }
        if (Build.VERSION.SDK_INT >= 29) {
            BiometricManager m = context.getSystemService(BiometricManager.class);
            return m != null && m.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS;
        }
        return true; // Android 9 không hỏi trước được: cứ thử, lỗi thì chuyển sang mật khẩu
    }

    boolean isShowing() {
        return !finished;
    }

    @TargetApi(28)
    void authenticate(Activity activity, String title, String subtitle, final Callback callback) {
        finished = false;
        try {
            BiometricPrompt.Builder builder = new BiometricPrompt.Builder(activity)
                    .setTitle(title)
                    .setSubtitle(subtitle)
                    .setNegativeButton("Dùng mật khẩu", activity.getMainExecutor(), new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            done(callback, 1);
                        }
                    });
            if (Build.VERSION.SDK_INT >= 30) {
                builder.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK);
            }
            if (Build.VERSION.SDK_INT >= 29) {
                builder.setConfirmationRequired(false); // nhận diện khuôn mặt xong là mở, khỏi bấm xác nhận
            }
            cancel = new CancellationSignal();
            builder.build().authenticate(cancel, activity.getMainExecutor(), new BiometricPrompt.AuthenticationCallback() {
                @Override
                public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                    done(callback, 0);
                }

                @Override
                public void onAuthenticationError(int errorCode, CharSequence errString) {
                    // 5 = bị hủy, 10 = người dùng đóng hộp thoại; các lỗi khác (bị khóa tạm, không có phần cứng...)
                    // thì chuyển sang mật khẩu
                    done(callback, errorCode == 5 || errorCode == 10 ? 2 : 1);
                }
            });
        } catch (Exception e) {
            done(callback, 1);
        }
    }

    /** Đóng hộp thoại đang hiện (nếu có). Không báo callback nào nữa, để lần mở khóa sau không bị coi là đang bận. */
    void cancel() {
        if (finished) return;
        finished = true;
        if (cancel != null) cancel.cancel();
    }

    private void done(Callback callback, int what) {
        if (finished) return;
        finished = true;
        if (what == 0) callback.onSuccess();
        else if (what == 1) callback.onUsePassword();
        else callback.onCancelled();
    }
}
