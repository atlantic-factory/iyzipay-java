package com.iyzipay;

import javax.net.ssl.SSLSocketFactory;
import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Wraps the SDK socket factory for a single request and lets that request open only one TLS connection.
 * <p>
 * HttpURLConnection silently sends a request again on a new connection when the first connection closes
 * before any response byte arrives (JDK-6427251). Payment and refund requests are not idempotent, so that
 * second connection is refused: the request fails instead of possibly being processed twice.
 * <p>
 * The no-argument {@code createSocket()} is deliberately not overridden. HttpsURLConnection probes it before
 * connecting and falls back to a plain socket that is then layered with TLS, which is the one connection
 * counted here.
 */
final class SingleConnectionSSLSocketFactory extends SSLSocketFactory {

    private static final String NOT_SENT_AGAIN = "Connection closed before a response was received; "
            + "the request was not sent again because it may already have been processed. "
            + "Check its status before retrying.";

    private final SSLSocketFactory delegate;
    private final AtomicBoolean connectionOpened = new AtomicBoolean();

    SingleConnectionSSLSocketFactory(SSLSocketFactory delegate) {
        this.delegate = delegate;
    }

    @Override
    public String[] getDefaultCipherSuites() {
        return delegate.getDefaultCipherSuites();
    }

    @Override
    public String[] getSupportedCipherSuites() {
        return delegate.getSupportedCipherSuites();
    }

    @Override
    public Socket createSocket(Socket socket, String host, int port, boolean autoClose) throws IOException {
        openConnection();
        return delegate.createSocket(socket, host, port, autoClose);
    }

    @Override
    public Socket createSocket(String host, int port) throws IOException {
        openConnection();
        return delegate.createSocket(host, port);
    }

    @Override
    public Socket createSocket(String host, int port, InetAddress localHost, int localPort) throws IOException {
        openConnection();
        return delegate.createSocket(host, port, localHost, localPort);
    }

    @Override
    public Socket createSocket(InetAddress host, int port) throws IOException {
        openConnection();
        return delegate.createSocket(host, port);
    }

    @Override
    public Socket createSocket(InetAddress address, int port, InetAddress localAddress, int localPort) throws IOException {
        openConnection();
        return delegate.createSocket(address, port, localAddress, localPort);
    }

    private void openConnection() throws IOException {
        if (!connectionOpened.compareAndSet(false, true)) {
            throw new IOException(NOT_SENT_AGAIN);
        }
    }
}
