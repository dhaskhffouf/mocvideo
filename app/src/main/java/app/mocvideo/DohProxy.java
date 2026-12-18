package app.mocvideo;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Máy chủ trung gian nhỏ chạy ngay trong app (chỉ nghe 127.0.0.1) để WebView phân giải tên miền qua DoH.
 * WebView được trỏ vào đây bằng ProxyController; mỗi kết nối HTTPS tới dạng "CONNECT host:port". Proxy hỏi DNS
 * bằng {@link Resolver} (DoH), nếu lỗi thì quay về DNS của máy để trang vẫn mở được, rồi nối ống hai chiều.
 * Dữ liệu vẫn mã hóa đầu cuối giữa trình duyệt và trang web, proxy không đọc được nội dung.
 * http thường (không mã hóa) không được hỗ trợ: trình duyệt của app vốn đã không mở http.
 */
final class DohProxy {

    interface Resolver {
        List<InetAddress> resolve(String host) throws IOException;
    }

    private static final Charset ASCII = Charset.forName("US-ASCII");
    private static final int MAX_HEAD = 8 * 1024;
    private static final int CONNECT_TIMEOUT = 10000;
    private static final int HEAD_TIMEOUT = 15000;

    private final Resolver fallback;
    private volatile Resolver resolver;
    private ServerSocket server;
    private ExecutorService pool;
    private final Set<Socket> open = Collections.synchronizedSet(new HashSet<Socket>());
    private final AtomicLong okCount = new AtomicLong();
    private final AtomicLong fallbackCount = new AtomicLong();
    private volatile String lastError = "";

    /** @param fallback bộ phân giải dự phòng khi DoH lỗi (thật sự dùng DNS của máy). */
    DohProxy(Resolver resolver, Resolver fallback) {
        this.resolver = resolver;
        this.fallback = fallback;
    }

    /** Bộ phân giải bằng DNS của máy. */
    static Resolver systemResolver() {
        return new Resolver() {
            @Override
            public List<InetAddress> resolve(String host) throws IOException {
                InetAddress[] all = InetAddress.getAllByName(host);
                List<InetAddress> list = new ArrayList<InetAddress>();
                Collections.addAll(list, all);
                return list;
            }
        };
    }

    void setResolver(Resolver r) {
        this.resolver = r;
    }

    long okCount() {
        return okCount.get();
    }

    long fallbackCount() {
        return fallbackCount.get();
    }

    String lastError() {
        return lastError;
    }

    synchronized boolean isRunning() {
        return server != null && !server.isClosed();
    }

    /** Bắt đầu nghe và trả về cổng. Gọi lại khi đang chạy thì trả cổng cũ. */
    synchronized int start() throws IOException {
        if (isRunning()) return server.getLocalPort();
        server = new ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"));
        pool = Executors.newCachedThreadPool(new ThreadFactory() {
            @Override
            public Thread newThread(Runnable r) {
                Thread t = new Thread(r, "doh-proxy");
                t.setDaemon(true);
                return t;
            }
        });
        final ServerSocket listening = server;
        final ExecutorService workers = pool;
        Thread acceptor = new Thread("doh-accept") {
            @Override
            public void run() {
                while (!listening.isClosed()) {
                    try {
                        final Socket client = listening.accept();
                        workers.execute(new Runnable() {
                            @Override
                            public void run() {
                                handle(client);
                            }
                        });
                    } catch (IOException e) {
                        if (listening.isClosed()) return;
                    } catch (RuntimeException e) {
                        return; // bộ thực thi đã đóng
                    }
                }
            }
        };
        acceptor.setDaemon(true);
        acceptor.start();
        return server.getLocalPort();
    }

    /** Dừng nghe và ngắt mọi đường hầm đang mở. */
    synchronized void stop() {
        if (server != null) {
            try {
                server.close();
            } catch (IOException ignored) {
            }
            server = null;
        }
        if (pool != null) {
            pool.shutdownNow();
            pool = null;
        }
        List<Socket> copy;
        synchronized (open) {
            copy = new ArrayList<Socket>(open);
            open.clear();
        }
        for (Socket s : copy) closeQuietly(s);
    }

    private void handle(Socket client) {
        Socket remote = null;
        try {
            open.add(client);
            client.setTcpNoDelay(true);
            client.setSoTimeout(HEAD_TIMEOUT);
            byte[][] headAndRest = readHead(client.getInputStream());
            if (headAndRest == null) return;
            String head = new String(headAndRest[0], ASCII);
            String line = head.substring(0, head.indexOf("\r\n") >= 0 ? head.indexOf("\r\n") : head.length());
            String[] parts = line.split(" ");
            OutputStream out = client.getOutputStream();
            if (parts.length < 2 || !"CONNECT".equalsIgnoreCase(parts[0])) {
                reply(out, "501 Not Implemented");
                return;
            }
            String[] target = parseTarget(parts[1]);
            if (target == null) {
                reply(out, "400 Bad Request");
                return;
            }
            remote = connect(target[0], Integer.parseInt(target[1]));
            if (remote == null) {
                reply(out, "502 Bad Gateway");
                return;
            }
            open.add(remote);
            out.write("HTTP/1.1 200 Connection Established\r\n\r\n".getBytes(ASCII));
            out.flush();
            client.setSoTimeout(0);
            if (headAndRest[1].length > 0) remote.getOutputStream().write(headAndRest[1]);
            tunnel(client, remote);
        } catch (IOException ignored) {
            // trình duyệt hoặc trang web đóng kết nối, bình thường
        } finally {
            closeQuietly(client);
            closeQuietly(remote);
            open.remove(client);
            if (remote != null) open.remove(remote);
        }
    }

    /** Đọc đến hết phần đầu yêu cầu (tới dòng trống). Trả {phần đầu, byte thừa phía sau} hoặc null nếu đóng/quá dài. */
    private static byte[][] readHead(InputStream in) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        int state = 0; // đếm khớp \r\n\r\n
        while (buf.size() < MAX_HEAD) {
            int b = in.read();
            if (b < 0) return null;
            buf.write(b);
            if (b == '\r' && (state == 0 || state == 2)) state++;
            else if (b == '\n' && (state == 1 || state == 3)) state++;
            else state = b == '\r' ? 1 : 0;
            if (state == 4) return new byte[][]{buf.toByteArray(), new byte[0]};
        }
        return null;
    }

    /** "host:port" hoặc "[v6]:port" → {host, port}. Thiếu cổng thì 443. Null nếu sai. */
    static String[] parseTarget(String authority) {
        if (authority == null || authority.isEmpty()) return null;
        String host;
        String port = "443";
        if (authority.startsWith("[")) {
            int close = authority.indexOf(']');
            if (close < 0) return null;
            host = authority.substring(1, close);
            if (close + 1 < authority.length()) {
                if (authority.charAt(close + 1) != ':') return null;
                port = authority.substring(close + 2);
            }
        } else {
            int colon = authority.lastIndexOf(':');
            if (colon >= 0) {
                host = authority.substring(0, colon);
                port = authority.substring(colon + 1);
            } else {
                host = authority;
            }
        }
        if (host.isEmpty() || port.isEmpty() || port.length() > 5) return null;
        for (int i = 0; i < port.length(); i++) {
            if (port.charAt(i) < '0' || port.charAt(i) > '9') return null;
        }
        int p = Integer.parseInt(port);
        if (p < 1 || p > 65535) return null;
        return new String[]{host, String.valueOf(p)};
    }

    private Socket connect(String host, int port) {
        List<InetAddress> addresses = resolve(host);
        int tries = 0;
        for (InetAddress a : addresses) {
            if (tries++ >= 4) break;
            Socket s = new Socket();
            try {
                s.connect(new InetSocketAddress(a, port), CONNECT_TIMEOUT);
                s.setTcpNoDelay(true);
                return s;
            } catch (IOException e) {
                closeQuietly(s);
            }
        }
        return null;
    }

    private List<InetAddress> resolve(String host) {
        String key = host.toLowerCase(Locale.ROOT);
        try {
            List<InetAddress> list = resolver.resolve(key);
            if (list != null && !list.isEmpty()) {
                okCount.incrementAndGet();
                return list;
            }
        } catch (IOException e) {
            lastError = String.valueOf(e.getMessage());
        } catch (RuntimeException e) {
            lastError = String.valueOf(e.getMessage());
        }
        // DoH lỗi (mạng chặn 1.1.1.1, hết giờ...): dùng DNS của máy để trang vẫn mở được
        fallbackCount.incrementAndGet();
        try {
            return fallback.resolve(key);
        } catch (IOException e) {
            lastError = String.valueOf(e.getMessage());
            return Collections.emptyList();
        }
    }

    private static void tunnel(final Socket a, final Socket b) {
        Thread forward = new Thread("doh-pipe") {
            @Override
            public void run() {
                pump(a, b);
            }
        };
        forward.setDaemon(true);
        forward.start();
        pump(b, a);
        try {
            forward.join(30000);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }

    /** Chép byte từ from sang to tới khi hết; xong thì đóng chiều ghi của to để bên kia biết. */
    private static void pump(Socket from, Socket to) {
        byte[] buf = new byte[16 * 1024];
        try {
            InputStream in = from.getInputStream();
            OutputStream out = to.getOutputStream();
            int n;
            while ((n = in.read(buf)) >= 0) {
                out.write(buf, 0, n);
                out.flush();
            }
            to.shutdownOutput();
        } catch (IOException e) {
            closeQuietly(from);
            closeQuietly(to);
        }
    }

    private static void reply(OutputStream out, String status) throws IOException {
        out.write(("HTTP/1.1 " + status + "\r\nConnection: close\r\nContent-Length: 0\r\n\r\n").getBytes(ASCII));
        out.flush();
    }

    private static void closeQuietly(Socket s) {
        if (s == null) return;
        try {
            s.close();
        } catch (IOException ignored) {
        }
    }
}
