package app.mocvideo;

import android.content.ContentValues;
import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Tải bản nét nhất, ghép hình + tiếng bằng bộ ghép của Android, lưu vào Movies/MocVideo. */
final class Downloader {
    static final class Job {
        volatile boolean running = true;
        volatile boolean failed;
        volatile String step = "Đang chuẩn bị";
        volatile int percent = -1;
    }

    static final Map<String, Job> jobs = new ConcurrentHashMap<String, Job>();

    static boolean anyRunning() {
        for (Job j : jobs.values()) {
            if (j.running) return true;
        }
        return false;
    }

    static synchronized void start(final Context context, final String videoId, final String url) {
        Job old = jobs.get(videoId);
        if (old != null && old.running) return;
        final Job job = new Job();
        jobs.put(videoId, job);
        new Thread() {
            @Override
            public void run() {
                File dir = new File(context.getFilesDir(), "tmp/" + videoId);
                try {
                    dir.mkdirs();
                    FbExtractor.Video video = FbExtractor.extract(url);
                    Result result = fetch(video, dir, job);
                    job.step = "Đang lưu vào máy";
                    job.percent = -1;
                    String saved = publish(context, result.file, fileName(video.title, videoId));
                    Store.get(context).setFile(videoId, saved);
                    job.step = "Đã lưu vào Movies/MocVideo · " + result.quality;
                    job.percent = 100;
                } catch (Throwable e) {
                    job.failed = true;
                    job.step = "Tải lỗi: " + (e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
                } finally {
                    delete(dir);
                    job.running = false;
                }
            }
        }.start();
    }

    private static final class Result {
        final File file;
        final String quality;
        Result(File file, String quality) { this.file = file; this.quality = quality; }
    }

    private static Result fetch(FbExtractor.Video video, File dir, Job job) throws IOException {
        List<FbExtractor.Stream> pictures = new ArrayList<FbExtractor.Stream>(video.videoStreams);
        // Nét nhất trước; cùng độ nét thì ưu tiên H.264 vì máy nào cũng ghép và phát được
        Collections.sort(pictures, new Comparator<FbExtractor.Stream>() {
            @Override
            public int compare(FbExtractor.Stream a, FbExtractor.Stream b) {
                if (a.shortSide() != b.shortSide()) return b.shortSide() - a.shortSide();
                boolean ah = a.codecs.startsWith("avc"), bh = b.codecs.startsWith("avc");
                if (ah != bh) return ah ? -1 : 1;
                return b.bandwidth - a.bandwidth;
            }
        });
        FbExtractor.Stream sound = null;
        for (FbExtractor.Stream s : video.audioStreams) {
            boolean aac = s.codecs.startsWith("mp4a");     // AAC ghép được vào MP4 trên mọi máy
            boolean bestAac = sound != null && sound.codecs.startsWith("mp4a");
            if (sound == null || (aac && !bestAac) || (aac == bestAac && s.bandwidth > sound.bandwidth)) sound = s;
        }
        String progressive = video.hdUrl != null ? video.hdUrl : video.sdUrl;
        File out = new File(dir, "out.mp4");
        Exception problem = null;

        if (!pictures.isEmpty() && sound != null) {
            try {
                File audio = new File(dir, "audio.mp4");
                Http.download(sound.url, audio, progress(job, "Đang tải tiếng"));
                List<FbExtractor.Stream> attempts = new ArrayList<FbExtractor.Stream>();
                attempts.add(pictures.get(0));
                for (FbExtractor.Stream s : pictures) {   // phương án dự phòng: H.264 nét nhất
                    if (s.codecs.startsWith("avc")) {
                        if (s != pictures.get(0)) attempts.add(s);
                        break;
                    }
                }
                for (FbExtractor.Stream s : attempts) {
                    File picture = new File(dir, "video.mp4");
                    Http.download(s.url, picture, progress(job, "Đang tải hình"));
                    job.step = "Đang ghép hình và tiếng";
                    job.percent = -1;
                    try {
                        mux(picture, audio, out);
                        return new Result(out, s.shortSide() > 0 ? s.shortSide() + "p" : "chất lượng cao");
                    } catch (Exception e) {
                        problem = e;
                        out.delete();
                    }
                }
            } catch (IOException e) {
                problem = e;
            }
        }
        if (progressive != null) {
            Http.download(progressive, out, progress(job, "Đang tải"));
            String quality = video.hdUrl != null ? "bản HD" : "bản SD";
            if (problem != null) quality += " (không ghép được bản cao hơn)";
            return new Result(out, quality);
        }
        if (!pictures.isEmpty() && sound == null) {   // video không có tiếng
            Http.download(pictures.get(0).url, out, progress(job, "Đang tải hình"));
            return new Result(out, pictures.get(0).shortSide() + "p, không tiếng");
        }
        throw new IOException(problem != null ? "không ghép được video (" + problem.getMessage() + ")"
                : "không tìm thấy bản tải được");
    }

    private static Http.Progress progress(final Job job, final String step) {
        job.step = step;
        job.percent = -1;
        return new Http.Progress() {
            @Override
            public void update(long done, long total) {
                job.step = step;
                job.percent = total > 0 ? (int) (done * 100 / total) : -1;
            }
        };
    }

    private static MediaFormat selectTrack(MediaExtractor extractor, String type) throws IOException {
        for (int i = 0; i < extractor.getTrackCount(); i++) {
            MediaFormat format = extractor.getTrackFormat(i);
            if (format.getString(MediaFormat.KEY_MIME).startsWith(type)) {
                extractor.selectTrack(i);
                return format;
            }
        }
        throw new IOException("thiếu luồng " + type);
    }

    private static void mux(File picture, File sound, File out) throws IOException {
        MediaExtractor video = new MediaExtractor();
        MediaExtractor audio = new MediaExtractor();
        MediaMuxer muxer = null;
        try {
            video.setDataSource(picture.getPath());
            audio.setDataSource(sound.getPath());
            MediaFormat videoFormat = selectTrack(video, "video/");
            MediaFormat audioFormat = selectTrack(audio, "audio/");
            muxer = new MediaMuxer(out.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int videoTrack = muxer.addTrack(videoFormat);
            int audioTrack = muxer.addTrack(audioFormat);
            muxer.start();

            ByteBuffer buffer = ByteBuffer.allocate(8 * 1024 * 1024);
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean moreVideo = true, moreAudio = true;
            while (moreVideo || moreAudio) {
                // ghi xen kẽ theo thời gian
                boolean takeVideo = moreVideo && (!moreAudio || video.getSampleTime() <= audio.getSampleTime());
                MediaExtractor source = takeVideo ? video : audio;
                int size = source.readSampleData(buffer, 0);
                if (size < 0) {
                    if (takeVideo) moreVideo = false;
                    else moreAudio = false;
                    continue;
                }
                boolean key = (source.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_SYNC) != 0;
                info.set(0, size, Math.max(0, source.getSampleTime()),
                        key ? MediaCodec.BUFFER_FLAG_KEY_FRAME : 0);
                muxer.writeSampleData(takeVideo ? videoTrack : audioTrack, buffer, info);
                source.advance();
            }
            muxer.stop();
        } finally {
            video.release();
            audio.release();
            if (muxer != null) {
                try {
                    muxer.release();
                } catch (RuntimeException ignored) {
                    // ghép dở dang
                }
            }
        }
    }

    private static String fileName(String title, String id) {
        String name = title.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", " ").replaceAll("\\s+", " ").trim();
        if (name.length() > 50) name = name.substring(0, 50).trim();
        return name + "_" + id + ".mp4";
    }

    /** Đưa file vào Thư viện ảnh/video của máy. Trả về địa chỉ để phát lại. */
    private static String publish(Context context, File file, String name) throws IOException {
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            values.put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4");
            values.put("relative_path", "Movies/MocVideo");
            values.put("is_pending", 1);
            Uri uri = context.getContentResolver()
                    .insert(MediaStore.Video.Media.getContentUri("external_primary"), values);
            if (uri == null) throw new IOException("không tạo được file trong Thư viện");
            try {
                copy(file, context.getContentResolver().openOutputStream(uri));
                ContentValues done = new ContentValues();
                done.put("is_pending", 0);
                context.getContentResolver().update(uri, done, null, null);
            } catch (IOException e) {
                context.getContentResolver().delete(uri, null, null);
                throw e;
            }
            return uri.toString();
        }
        File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "MocVideo");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("không tạo được thư mục Movies/MocVideo");
        File target = new File(dir, name);
        copy(file, new FileOutputStream(target));
        MediaScannerConnection.scanFile(context, new String[]{target.getPath()}, null, null);
        return target.getPath();
    }

    private static void copy(File from, OutputStream out) throws IOException {
        if (out == null) throw new IOException("không ghi được file");
        InputStream in = new FileInputStream(from);
        try {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        } finally {
            in.close();
            out.close();
        }
    }

    static void delete(File f) {
        File[] children = f.listFiles();
        if (children != null) {
            for (File c : children) delete(c);
        }
        f.delete();
    }
}
