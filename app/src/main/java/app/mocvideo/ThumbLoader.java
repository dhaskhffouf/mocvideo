package app.mocvideo;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Tải ảnh bìa nhỏ cho danh sách kết quả tìm kiếm: tối đa 3 luồng, giữ ảnh đã tải trong bộ nhớ (8 MB),
 * không ghi ra đĩa. View được đánh dấu theo địa chỉ ảnh nên ảnh về chậm không đè sang thẻ khác.
 */
final class ThumbLoader {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ThreadPoolExecutor pool =
            new ThreadPoolExecutor(3, 3, 10, TimeUnit.SECONDS, new LinkedBlockingQueue<Runnable>());
    private final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(8 * 1024 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value.getByteCount();
        }
    };

    ThumbLoader() {
        pool.allowCoreThreadTimeOut(true);
    }

    /** Hiện ảnh vào view; chưa có thì hiện biểu tượng phát rồi thay khi tải xong. */
    void load(final String url, final ImageView view) {
        view.setTag(url);
        Bitmap hit = cache.get(url);
        if (hit != null) {
            show(view, hit);
            return;
        }
        view.setScaleType(ImageView.ScaleType.CENTER);
        view.setImageResource(R.drawable.ic_play);
        pool.execute(new Runnable() {
            @Override
            public void run() {
                final Bitmap bitmap = download(url);
                if (bitmap == null) return;
                cache.put(url, bitmap);
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (url.equals(view.getTag())) show(view, bitmap);
                    }
                });
            }
        });
    }

    void shutdown() {
        pool.shutdownNow();
        cache.evictAll();
    }

    private static void show(ImageView view, Bitmap bitmap) {
        view.setScaleType(ImageView.ScaleType.CENTER_CROP);
        view.setImageBitmap(bitmap);
    }

    private static Bitmap download(String address) {
        HttpURLConnection conn = null;
        InputStream in = null;
        try {
            conn = (HttpURLConnection) new URL(address).openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            if (conn.getResponseCode() != 200) return null;
            in = conn.getInputStream();
            return BitmapFactory.decodeStream(in);
        } catch (Exception e) {
            return null;
        } finally {
            try {
                if (in != null) in.close();
            } catch (Exception ignored) {
            }
            if (conn != null) conn.disconnect();
        }
    }
}
