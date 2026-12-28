package com.iyzipay;

import com.iyzipay.exception.HttpClientException;
import com.iyzipay.model.Payment;
import com.iyzipay.model.Refund;
import com.iyzipay.request.CreatePaymentRequest;
import com.iyzipay.request.CreateRefundRequest;
import org.junit.AfterClass;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.Timeout;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManagerFactory;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Files;
import java.security.KeyStore;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Runs the SDK against a local HTTPS server with a throwaway certificate; no API keys and no remote calls.
 */
public class HttpClientResendTest {

    private static final String HOST = "127.0.0.1";
    private static final String ALIAS = "server";
    private static final String PASSWORD = "changeit";
    private static final int SOCKET_TIMEOUT = 10000;
    private static final String SUCCESS_BODY = "{\"status\":\"success\",\"paymentId\":\"1\"}";
    private static final String UNAUTHORIZED_BODY = "{\"status\":\"failure\",\"errorCode\":\"1001\",\"errorMessage\":\"api credentials not found\"}";

    private static Field defaultFactoryField;
    private static SSLSocketFactory originalDefaultFactory;
    private static HttpsServer server;

    @Rule
    public final Timeout timeout = Timeout.seconds(60);

    @BeforeClass
    public static void startServer() throws Exception {
        KeyStore keyStore = generateKeyStore();

        KeyManagerFactory keyManagers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        keyManagers.init(keyStore, PASSWORD.toCharArray());
        SSLContext serverContext = SSLContext.getInstance("TLS");
        serverContext.init(keyManagers.getKeyManagers(), null, null);

        KeyStore trustStore = KeyStore.getInstance(KeyStore.getDefaultType());
        trustStore.load(null, null);
        trustStore.setCertificateEntry(ALIAS, keyStore.getCertificate(ALIAS));
        TrustManagerFactory trustManagers = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        trustManagers.init(trustStore);
        SSLContext clientContext = SSLContext.getInstance("TLS");
        clientContext.init(null, trustManagers.getTrustManagers(), null);

        // the SDK wraps the JVM default factory; let it trust the local test certificate while this class runs
        defaultFactoryField = IyzipaySSLSocketFactory.class.getDeclaredField("defaultFactory");
        defaultFactoryField.setAccessible(true);
        originalDefaultFactory = (SSLSocketFactory) defaultFactoryField.get(IyzipaySSLSocketFactory.getInstance());
        defaultFactoryField.set(IyzipaySSLSocketFactory.getInstance(), clientContext.getSocketFactory());

        server = new HttpsServer(serverContext);
        server.start();
    }

    @AfterClass
    public static void stopServer() throws Exception {
        if (originalDefaultFactory != null) {
            defaultFactoryField.set(IyzipaySSLSocketFactory.getInstance(), originalDefaultFactory);
        }
        if (server != null) {
            server.close();
        }
    }

    @Before
    public void resetServer() {
        server.reset(false, 200, SUCCESS_BODY);
    }

    @Test
    public void should_not_send_payment_again_when_connection_drops_before_response() {
        server.reset(true, 200, SUCCESS_BODY);

        HttpClientException exception = null;
        try {
            Payment.create(new CreatePaymentRequest(), options());
        } catch (HttpClientException e) {
            exception = e;
        }

        assertSentOnceAndFailed(exception);
    }

    @Test
    public void should_not_send_refund_again_when_connection_drops_before_response() {
        server.reset(true, 200, SUCCESS_BODY);

        HttpClientException exception = null;
        try {
            Refund.create(new CreateRefundRequest(), options());
        } catch (HttpClientException e) {
            exception = e;
        }

        assertSentOnceAndFailed(exception);
    }

    @Test
    public void should_create_payment_and_refund_when_server_responds() {
        Payment payment = Payment.create(new CreatePaymentRequest(), options());
        Refund refund = Refund.create(new CreateRefundRequest(), options());

        assertEquals("success", payment.getStatus());
        assertEquals("1", payment.getPaymentId());
        assertEquals("success", refund.getStatus());
        assertEquals(2, server.requests());
    }

    @Test
    public void should_return_json_body_of_unauthorized_response() {
        server.reset(false, 401, UNAUTHORIZED_BODY);

        Payment payment = Payment.create(new CreatePaymentRequest(), options());

        assertEquals("failure", payment.getStatus());
        assertEquals("1001", payment.getErrorCode());
        assertEquals("api credentials not found", payment.getErrorMessage());
        assertEquals(1, server.requests());
    }

    @Test
    public void should_create_payment_through_http_proxy() throws Exception {
        ConnectProxy proxy = new ConnectProxy();
        proxy.start();
        try {
            Options options = options();
            options.setProxyHost(HOST);
            options.setProxyPort(proxy.port());

            Payment payment = Payment.create(new CreatePaymentRequest(), options);

            assertEquals("success", payment.getStatus());
            assertEquals(1, proxy.tunnels());
            assertEquals(1, server.requests());
        } finally {
            proxy.close();
        }
    }

    private static void assertSentOnceAndFailed(HttpClientException exception) {
        assertEquals("requests received by the server", 1, server.requests());
        assertNotNull("the call should fail instead of being sent again", exception);
        assertTrue(exception.getMessage(), exception.getMessage().contains("not sent again"));
    }

    private static Options options() {
        Options options = new Options();
        options.setApiKey("local-test-api-key");
        options.setSecretKey("local-test-secret-key");
        options.setBaseUrl("https://" + HOST + ":" + server.port());
        return options;
    }

    private static KeyStore generateKeyStore() throws Exception {
        File directory = Files.createTempDirectory("iyzipay-http-client").toFile();
        File file = new File(directory, "server.p12");
        try {
            File bin = new File(System.getProperty("java.home"), "bin");
            File keytool = new File(bin, "keytool.exe").isFile() ? new File(bin, "keytool.exe") : new File(bin, "keytool");
            Process process = new ProcessBuilder(keytool.getPath(), "-genkeypair", "-noprompt",
                    "-alias", ALIAS, "-keyalg", "RSA", "-keysize", "2048", "-validity", "1",
                    "-dname", "CN=localhost", "-ext", "SAN=ip:" + HOST,
                    "-storetype", "PKCS12", "-keystore", file.getPath(),
                    "-storepass", PASSWORD, "-keypass", PASSWORD)
                    .redirectErrorStream(true)
                    .start();
            process.getOutputStream().close();
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            copy(process.getInputStream(), output);
            if (process.waitFor() != 0) {
                throw new IllegalStateException("keytool failed: " + output.toString("UTF-8"));
            }
            KeyStore keyStore = KeyStore.getInstance("PKCS12");
            InputStream input = new FileInputStream(file);
            try {
                keyStore.load(input, PASSWORD.toCharArray());
            } finally {
                input.close();
            }
            return keyStore;
        } finally {
            file.delete();
            directory.delete();
        }
    }

    private static String readHead(InputStream input) throws IOException {
        ByteArrayOutputStream head = new ByteArrayOutputStream();
        String end = "\r\n\r\n";
        int matched = 0;
        while (matched < end.length()) {
            int b = input.read();
            if (b == -1) {
                throw new EOFException("Connection closed before the request head was complete");
            }
            head.write(b);
            matched = b == end.charAt(matched) ? matched + 1 : (b == '\r' ? 1 : 0);
        }
        return head.toString("US-ASCII");
    }

    private static int contentLength(String head) {
        String name = "content-length:";
        for (String line : head.split("\r\n")) {
            if (line.toLowerCase(Locale.ROOT).startsWith(name)) {
                return Integer.parseInt(line.substring(name.length()).trim());
            }
        }
        return 0;
    }

    private static void skipBody(InputStream input, int length) throws IOException {
        byte[] buffer = new byte[length];
        int read = 0;
        while (read < length) {
            int bytes = input.read(buffer, read, length - read);
            if (bytes == -1) {
                throw new EOFException("Connection closed before the request body was complete");
            }
            read += bytes;
        }
    }

    private static void copy(InputStream input, OutputStream output) throws IOException {
        byte[] buffer = new byte[8192];
        for (int bytes = input.read(buffer); bytes != -1; bytes = input.read(buffer)) {
            output.write(buffer, 0, bytes);
            output.flush();
        }
    }

    private static void pipe(final Socket from, final Socket to, final AtomicInteger openDirections) {
        Thread thread = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    copy(from.getInputStream(), to.getOutputStream());
                    to.shutdownOutput();
                } catch (IOException e) {
                    closeQuietly(from);
                    closeQuietly(to);
                } finally {
                    if (openDirections.decrementAndGet() == 0) {
                        closeQuietly(from);
                        closeQuietly(to);
                    }
                }
            }
        });
        thread.setDaemon(true);
        thread.start();
    }

    private static void closeQuietly(Socket socket) {
        if (socket == null) {
            return;
        }
        try {
            socket.close();
        } catch (IOException ignored) {
        }
    }

    private abstract static class LocalServer implements Runnable {

        private final ServerSocket serverSocket;

        LocalServer(ServerSocket serverSocket) {
            this.serverSocket = serverSocket;
        }

        void start() {
            Thread thread = new Thread(this, getClass().getSimpleName());
            thread.setDaemon(true);
            thread.start();
        }

        int port() {
            return serverSocket.getLocalPort();
        }

        void close() throws IOException {
            serverSocket.close();
        }

        @Override
        public void run() {
            while (!serverSocket.isClosed()) {
                try {
                    accepted(serverSocket.accept());
                } catch (Exception ignored) {
                    // the server was closed, or a client left before completing its request
                }
            }
        }

        abstract void accepted(Socket socket) throws IOException;
    }

    private static final class HttpsServer extends LocalServer {

        private final AtomicInteger requests = new AtomicInteger();
        private volatile boolean dropFirstResponse;
        private volatile int status = 200;
        private volatile String body = SUCCESS_BODY;

        HttpsServer(SSLContext context) throws IOException {
            super(context.getServerSocketFactory().createServerSocket(0, 50, InetAddress.getByName(HOST)));
        }

        void reset(boolean dropFirstResponse, int status, String body) {
            this.dropFirstResponse = dropFirstResponse;
            this.status = status;
            this.body = body;
            requests.set(0);
        }

        int requests() {
            return requests.get();
        }

        @Override
        void accepted(Socket socket) throws IOException {
            try {
                socket.setSoTimeout(SOCKET_TIMEOUT);
                InputStream input = socket.getInputStream();
                skipBody(input, contentLength(readHead(input)));
                if (requests.incrementAndGet() == 1 && dropFirstResponse) {
                    // close the connection after the whole request arrived, without any response byte
                    return;
                }
                byte[] content = body.getBytes("UTF-8");
                OutputStream output = socket.getOutputStream();
                output.write(("HTTP/1.1 " + status + " " + (status == 200 ? "OK" : "Unauthorized") + "\r\n"
                        + "Content-Type: application/json\r\n"
                        + "Content-Length: " + content.length + "\r\n"
                        + "Connection: close\r\n"
                        + "\r\n").getBytes("US-ASCII"));
                output.write(content);
                output.flush();
            } finally {
                socket.close();
            }
        }
    }

    private static final class ConnectProxy extends LocalServer {

        private final AtomicInteger tunnels = new AtomicInteger();

        ConnectProxy() throws IOException {
            super(new ServerSocket(0, 50, InetAddress.getByName(HOST)));
        }

        int tunnels() {
            return tunnels.get();
        }

        @Override
        void accepted(Socket client) throws IOException {
            Socket upstream = null;
            try {
                client.setSoTimeout(SOCKET_TIMEOUT);
                String target = readHead(client.getInputStream()).split(" ")[1];
                int colon = target.lastIndexOf(':');
                upstream = new Socket(target.substring(0, colon), Integer.parseInt(target.substring(colon + 1)));
                upstream.setSoTimeout(SOCKET_TIMEOUT);
                tunnels.incrementAndGet();
                OutputStream output = client.getOutputStream();
                output.write("HTTP/1.1 200 Connection established\r\n\r\n".getBytes("US-ASCII"));
                output.flush();
            } catch (IOException e) {
                closeQuietly(client);
                closeQuietly(upstream);
                throw e;
            }
            AtomicInteger openDirections = new AtomicInteger(2);
            pipe(upstream, client, openDirections);
            pipe(client, upstream, openDirections);
        }
    }
}
