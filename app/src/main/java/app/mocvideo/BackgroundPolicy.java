package app.mocvideo;

/**
 * Chính sách chạy nền: chỉ video YouTube (khi người dùng bật chạy nền) được phát tiếp lúc app rời màn hình. Facebook
 * không cho chạy nền nên rời app là phải dừng hẳn, kể cả video đang đệm dở và đã được đặt sẵn là "phát khi đủ dữ liệu".
 * Không dùng Android.
 */
final class BackgroundPolicy {
    private BackgroundPolicy() {
    }

    /** Video này được phép phát tiếp khi app ra nền không. */
    static boolean canKeepPlaying(boolean currentIsYoutube, boolean youtubeBackgroundOn) {
        return currentIsYoutube && youtubeBackgroundOn;
    }

    /** Lúc rời app có phải dừng trình phát không: đang phát, hoặc đang đệm nhưng đã định phát ngay khi đủ dữ liệu. */
    static boolean mustPauseOnLeave(boolean isPlaying, boolean playWhenReady) {
        return isPlaying || playWhenReady;
    }

    /** Video vừa sẵn sàng: có tự phát không. Đang ở nền mà video không được chạy nền thì để yên, quay lại app mới phát. */
    static boolean autoPlayOnReady(boolean autoPlay, boolean appVisible, boolean canKeepPlaying) {
        return autoPlay && (appVisible || canKeepPlaying);
    }

    /** Hết tập mà app đang ở nền: có được tự sang tập sau không. Video không được chạy nền thì không. */
    static boolean mayAutoNext(boolean appVisible, boolean canKeepPlaying) {
        return appVisible || canKeepPlaying;
    }
}
