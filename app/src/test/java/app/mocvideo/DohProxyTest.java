package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Collections;
import java.util.List;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class DohProxyTest {

    private ServerSocket echo;
    private DohProxy proxy;
    private final String[] resolvedWith = {null};

    private static final DohProxy.Resolver LOOPBACK = new DohProxy.Resolver() {
        @Override
        public List<InetAddress> resolve(String host) throws IOException {
            return Collections.singletonList(InetAddress.getByName("127.0.0.1"));
        }
    };

    private static final DohProxy.Resolver FAIL = new DohProxy.Resolver() {
        @Override
        public List<InetAddress> resolve(String host) throws IOException {
            throw new IOException("không phân giải được");
        }
    };

    @Before
    public void setUp() throws Exception {
        echo = new ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"));
        Thread t = new Thread() {
            @Override
            public void run() {
                while (!echo.isClosed()) {
                    try {
                        final Socket s = echo.accept();
                        new Thread() {
                            @Override
                            public void run() {
                                try {
                                    InputStream in = s.getInputStream();
                                    OutputStream out = s.getOutputStream();
                                    int b;
                                    while ((b = in.read()) >= 0) {
                                        out.write(b);
                                        out.flush();
                                    }
                                } catch (IOException ignored) {
                                } finally {
                                    try {
                                        s.close();
                                    } catch (IOException ignored) {
                                    }
                                }
                            }
                        }.start();
                    } catch (IOException e) {
                        return;
                    }
                }
            }
        };
        t.setDaemon(true);
        t.start();
    }

    @After
    public void tearDown() throws Exception {
        if (proxy != null) proxy.stop();
        echo.close();
    }

    private Socket client() throws Exception {
        Socket s = new Socket("127.0.0.1", proxy.start());
        s.setSoTimeout(5000);
        return s;
    }

    private static String readHead(InputStream in) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        while (!o.toString("US-ASCII").endsWith("\r\n\r\n")) {
            int b = in.read();
            if (b < 0) break;
            o.write(b);
        }
        return o.toString("US-ASCII");
    }

    @Test
    public void connectTunnelsBytesBothWays() throws Exception {
        proxy = new DohProxy(LOOPBACK, FAIL);
        Socket c = client();
        int port = echo.getLocalPort();
        c.getOutputStream().write(("CONNECT echo.test:" + port + " HTTP/1.1\r\nHost: echo.test:" + port + "\r\n\r\n").getBytes("US-ASCII"));
        String head = readHead(c.getInputStream());
        assertTrue(head, head.startsWith("HTTP/1.1 200"));
        c.getOutputStream().write("xin chao".getBytes("US-ASCII"));
        byte[] buf = new byte[8];
        int got = 0;
        while (got < 8) {
            int n = c.getInputStream().read(buf, got, 8 - got);
            if (n < 0) break;
            got += n;
        }
        assertEquals("xin chao", new String(buf, 0, got, "US-ASCII"));
        c.close();
        assertEquals(1, proxy.okCount());
        assertEquals(0, proxy.fallbackCount());
    }

    @Test
    public void dohFailureFallsBackToSystemResolver() throws Exception {
        proxy = new DohProxy(FAIL, LOOPBACK);
        Socket c = client();
        int port = echo.getLocalPort();
        c.getOutputStream().write(("CONNECT blocked.test:" + port + " HTTP/1.1\r\n\r\n").getBytes("US-ASCII"));
        String head = readHead(c.getInputStream());
        assertTrue(head, head.startsWith("HTTP/1.1 200"));
        c.close();
        assertEquals(1, proxy.fallbackCount());
        assertEquals("không phân giải được", proxy.lastError());
    }

    @Test
    public void unresolvableHostGives502() throws Exception {
        proxy = new DohProxy(FAIL, FAIL);
        Socket c = client();
        c.getOutputStream().write("CONNECT nowhere.test:443 HTTP/1.1\r\n\r\n".getBytes("US-ASCII"));
        String head = readHead(c.getInputStream());
        assertTrue(head, head.startsWith("HTTP/1.1 502"));
        c.close();
    }

    @Test
    public void plainHttpIsNotImplemented() throws Exception {
        proxy = new DohProxy(LOOPBACK, FAIL);
        Socket c = client();
        c.getOutputStream().write("GET http://example.com/ HTTP/1.1\r\nHost: example.com\r\n\r\n".getBytes("US-ASCII"));
        String head = readHead(c.getInputStream());
        assertTrue(head, head.startsWith("HTTP/1.1 501"));
        c.close();
    }

    @Test
    public void badTargetGives400() throws Exception {
        proxy = new DohProxy(LOOPBACK, FAIL);
        Socket c = client();
        c.getOutputStream().write("CONNECT example.com:99999 HTTP/1.1\r\n\r\n".getBytes("US-ASCII"));
        String head = readHead(c.getInputStream());
        assertTrue(head, head.startsWith("HTTP/1.1 400"));
        c.close();
    }

    @Test
    public void resolverCanBeSwappedWhileRunning() throws Exception {
        proxy = new DohProxy(FAIL, FAIL);
        proxy.start();
        proxy.setResolver(new DohProxy.Resolver() {
            @Override
            public List<InetAddress> resolve(String host) throws IOException {
                resolvedWith[0] = host;
                return Collections.singletonList(InetAddress.getByName("127.0.0.1"));
            }
        });
        Socket c = client();
        int port = echo.getLocalPort();
        c.getOutputStream().write(("CONNECT Swap.Test:" + port + " HTTP/1.1\r\n\r\n").getBytes("US-ASCII"));
        assertTrue(readHead(c.getInputStream()).startsWith("HTTP/1.1 200"));
        assertEquals("swap.test", resolvedWith[0]); // tên miền được hạ chữ thường trước khi hỏi
        c.close();
    }

    @Test
    public void startIsIdempotentAndStopClosesPort() throws Exception {
        proxy = new DohProxy(LOOPBACK, FAIL);
        int a = proxy.start();
        assertEquals(a, proxy.start());
        assertTrue(proxy.isRunning());
        proxy.stop();
        assertFalse(proxy.isRunning());
        try {
            new Socket().connect(new InetSocketAddress("127.0.0.1", a), 1000);
            org.junit.Assert.fail("Cổng phải đã đóng");
        } catch (IOException expected) {
            // đúng
        }
        int b = proxy.start(); // bật lại được
        assertTrue(b > 0);
    }

    @Test
    public void stopCutsOpenTunnels() throws Exception {
        proxy = new DohProxy(LOOPBACK, FAIL);
        Socket c = client();
        int port = echo.getLocalPort();
        c.getOutputStream().write(("CONNECT echo.test:" + port + " HTTP/1.1\r\n\r\n").getBytes("US-ASCII"));
        assertTrue(readHead(c.getInputStream()).startsWith("HTTP/1.1 200"));
        proxy.stop();
        c.setSoTimeout(3000);
        int r;
        try {
            r = c.getInputStream().read();
        } catch (java.net.SocketTimeoutException e) {
            r = -2; // hết giờ chờ nghĩa là đường hầm vẫn còn mở, không phải bị cắt
        } catch (IOException e) {
            r = -1; // bị ngắt đột ngột cũng là đã cắt
        }
        assertTrue("Đường hầm phải bị cắt khi stop(), nhưng đọc được " + r, r == -1);
        c.close();
    }

    @Test
    public void parseTargetCases() {
        assertEquals("example.com", DohProxy.parseTarget("example.com:443")[0]);
        assertEquals("8443", DohProxy.parseTarget("example.com:8443")[1]);
        assertEquals("443", DohProxy.parseTarget("example.com")[1]);
        assertEquals("::1", DohProxy.parseTarget("[::1]:8080")[0]);
        assertEquals("8080", DohProxy.parseTarget("[::1]:8080")[1]);
        assertEquals("443", DohProxy.parseTarget("[::1]")[1]);
        assertNull(DohProxy.parseTarget(""));
        assertNull(DohProxy.parseTarget(null));
        assertNull(DohProxy.parseTarget(":443"));
        assertNull(DohProxy.parseTarget("example.com:"));
        assertNull(DohProxy.parseTarget("example.com:0"));
        assertNull(DohProxy.parseTarget("example.com:65536"));
        assertNull(DohProxy.parseTarget("example.com:abc"));
        assertNull(DohProxy.parseTarget("example.com:123456"));
        assertNull(DohProxy.parseTarget("example.com:000001")); // sáu chữ số bị loại dù giá trị là 1
        assertNull(DohProxy.parseTarget("[::1"));
        assertNull(DohProxy.parseTarget("[::1]x443"));
    }
}
