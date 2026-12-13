package app.mocvideo;

import java.io.IOException;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;

/**
 * Nhớ (trong bộ nhớ) địa chỉ ảnh bìa đã tìm được cho từng trang video. Mỗi trang chỉ được hỏi một lần: nhiều nơi
 * cùng đòi một trang thì chờ chung một lần tải. Kết quả "trang này không có ảnh" cũng được nhớ để không hỏi lại;
 * còn lỗi mạng thì không nhớ, lần sau sẽ thử lại.
 */
final class PageImageCache {
    interface Fetcher {
        /** Trả địa chỉ ảnh, hoặc null nếu trang không có ảnh; lỗi mạng thì ném IOException. */
        String fetch(String pageUrl) throws IOException;
    }

    static final int MAX = 300;

    private final Map<String, FutureTask<String>> tasks = new HashMap<String, FutureTask<String>>();

    String get(final String pageUrl, final Fetcher fetcher) throws IOException {
        FutureTask<String> task;
        boolean owner = false;
        synchronized (this) {
            task = tasks.get(pageUrl);
            if (task == null) {
                if (tasks.size() >= MAX) dropFinished();
                task = new FutureTask<String>(new Callable<String>() {
                    @Override
                    public String call() throws Exception {
                        return fetcher.fetch(pageUrl);
                    }
                });
                tasks.put(pageUrl, task);
                owner = true;
            }
        }
        if (owner) task.run();
        try {
            return task.get();
        } catch (ExecutionException e) {
            synchronized (this) {
                if (tasks.get(pageUrl) == task) tasks.remove(pageUrl);
            }
            Throwable cause = e.getCause();
            if (cause instanceof IOException) throw (IOException) cause;
            throw new IOException(String.valueOf(cause));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Bị ngắt");
        }
    }

    synchronized int size() {
        return tasks.size();
    }

    private void dropFinished() {
        Iterator<Map.Entry<String, FutureTask<String>>> it = tasks.entrySet().iterator();
        while (it.hasNext()) {
            if (it.next().getValue().isDone()) it.remove();
        }
    }
}
