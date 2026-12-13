package app.mocvideo;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Tải ảnh bìa nhỏ cho danh sách video: tối đa 3 luồng tải ảnh, giữ ảnh đã tải trong bộ nhớ (8 MB), không ghi ra đĩa.
 * View được đánh dấu theo khóa ảnh nên ảnh về chậm không đè sang thẻ khác.
 *
 * <p>Một ảnh bìa có thể đến từ ba nơi, thử lần lượt: địa chỉ ảnh có sẵn, địa chỉ dự phòng (YouTube có nhiều cỡ), và
 * thẻ og:image trong trang video (Facebook thường không đưa sẵn địa chỉ ảnh cho video liên quan). Việc đọc trang chạy
 * nền, mỗi lần 2 trang, chỉ đọc phần đầu trang, và mỗi trang chỉ đọc một lần.
 */
final class ThumbLoader {
    /** Ảnh giải mã ở chiều rộng khoảng này là đủ cho ô 100dp, đỡ tốn bộ nhớ hơn giải mã nguyên cỡ. */
    static final int TARGET_WIDTH = 400;
    private static final int MAX_IMAGE_BYTES = 4 * 1024 * 1024;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ThreadPoolExecutor pool =
            new ThreadPoolExecutor(3, 3, 10, TimeUnit.SECONDS, new LinkedBlockingQueue<Runnable>());
    private final ThreadPoolExecutor resolvers =
            new ThreadPoolExecutor(2, 2, 10, TimeUnit.SECONDS, new LinkedBlockingQueue<Runnable>());
    private final PageImageCache pageImages = new PageImageCache();
    private final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(8 * 1024 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value.getByteCount();
        }
    };

    ThumbLoader() {
        pool.allowCoreThreadTimeOut(true);
        resolvers.allowCoreThreadTimeOut(true);
    }

    /** Hiện ảnh vào view; chưa có thì hiện biểu tượng phát rồi thay khi tải xong. */
    void load(String url, ImageView view) {
        load(url, null, null, view);
    }

    /**
     * @param url       địa chỉ ảnh có sẵn (có thể null)
     * @param backupUrl thử cái này nếu {@code url} tải không được (có thể null)
     * @param pageUrl   trang video Facebook để lấy og:image khi hai địa chỉ trên không ra ảnh (có thể null)
     */
    void load(final String url, final String backupUrl, final String pageUrl, final ImageView view) {
        if (url == null && pageUrl == null) {
            view.setTag(null);
            placeholder(view);
            return;
        }
        final String key = url != null ? url : "page:" + pageUrl;
        view.setTag(key);
        Bitmap hit = cache.get(key);
        if (hit != null) {
            show(view, hit);
            return;
        }
        placeholder(view);
        if (url == null) {
            findOnPage(key, pageUrl, null, view);
            return;
        }
        pool.execute(new Runnable() {
            @Override
            public void run() {
                Bitmap bitmap = fetch(url);
                if (bitmap == null && backupUrl != null) bitmap = fetch(backupUrl);
                if (bitmap != null) {
                    deliver(key, bitmap, view);
                } else if (pageUrl != null) {
                    findOnPage(key, pageUrl, url, view);
                }
            }
        });
    }

    void shutdown() {
        pool.shutdownNow();
        resolvers.shutdownNow();
        cache.evictAll();
    }

    /**
     * Đọc trang video để tìm og:image. Phải qua luồng chính một nhịp để chắc view đã được gắn vào màn hình; view đã
     * bị thay hoặc bỏ đi (danh sách dựng lại) thì khỏi tốn dữ liệu.
     */
    private void findOnPage(final String key, final String pageUrl, final String triedUrl, final ImageView view) {
        main.post(new Runnable() {
            @Override
            public void run() {
                if (!stillWanted(key, view)) return;
                try {
                    resolvers.execute(new Runnable() {
                        @Override
                        public void run() {
                            if (!stillWanted(key, view)) return;
                            final String image;
                            try {
                                image = pageImages.get(pageUrl, new PageImageCache.Fetcher() {
                                    @Override
                                    public String fetch(String page) throws IOException {
                                        return FbExtractor.coverImage(page);
                                    }
                                });
                            } catch (IOException e) {
                                return;
                            }
                            if (image == null || image.equals(triedUrl)) return;
                            try {
                                pool.execute(new Runnable() {
                                    @Override
                                    public void run() {
                                        Bitmap bitmap = fetch(image);
                                        if (bitmap != null) deliver(key, bitmap, view);
                                    }
                                });
                            } catch (RuntimeException ignored) {   // đã tắt bộ tải (đóng app)
                            }
                        }
                    });
                } catch (RuntimeException ignored) {   // đã tắt bộ tải (đóng app)
                }
            }
        });
    }

    private static boolean stillWanted(String key, ImageView view) {
        return key.equals(view.getTag()) && view.isAttachedToWindow();
    }

    /** Lấy ảnh từ bộ nhớ nếu có, không thì tải về và nhớ lại. */
    private Bitmap fetch(String address) {
        Bitmap hit = cache.get(address);
        if (hit != null) return hit;
        Bitmap bitmap = download(address);
        if (bitmap != null) cache.put(address, bitmap);
        return bitmap;
    }

    private void deliver(final String key, final Bitmap bitmap, final ImageView view) {
        cache.put(key, bitmap);
        main.post(new Runnable() {
            @Override
            public void run() {
                if (key.equals(view.getTag())) show(view, bitmap);
            }
        });
    }

    private static void placeholder(ImageView view) {
        view.setScaleType(ImageView.ScaleType.CENTER);
        view.setImageResource(R.drawable.ic_play);
    }

    private static void show(ImageView view, Bitmap bitmap) {
        view.setScaleType(ImageView.ScaleType.CENTER_CROP);
        view.setImageBitmap(bitmap);
    }

    /** Hệ số thu nhỏ (lũy thừa của 2) để ảnh rộng {@code width} px còn vừa đủ {@code target} px. */
    static int sampleSizeFor(int width, int target) {
        int sample = 1;
        while (width / (sample * 2) >= target) sample *= 2;
        return sample;
    }

    private static Bitmap download(String address) {
        HttpURLConnection conn = null;
        InputStream in = null;
        try {
            conn = (HttpURLConnection) new URL(address).openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            // Máy chủ ảnh của Facebook hay từ chối yêu cầu không có thông tin trình duyệt.
            conn.setRequestProperty("User-Agent", Http.BROWSER_UA);
            conn.setRequestProperty("Accept", "image/avif,image/webp,image/png,image/jpeg,image/*;q=0.8,*/*;q=0.5");
            conn.setRequestProperty("Accept-Language", "en-us,en;q=0.5");
            if (conn.getResponseCode() != 200) return null;
            in = conn.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                if (out.size() > MAX_IMAGE_BYTES) return null;
            }
            byte[] data = out.toByteArray();
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
            if (bounds.outWidth <= 0) return null;
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sampleSizeFor(bounds.outWidth, TARGET_WIDTH);
            return BitmapFactory.decodeByteArray(data, 0, data.length, options);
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
