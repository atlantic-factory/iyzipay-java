package com.iyzipay.model.subscription;

import com.iyzipay.IyziAuthV2Generator;
import com.iyzipay.Options;
import com.iyzipay.PagingRequest;
import org.junit.Before;
import org.junit.Test;

import javax.net.ssl.HttpsURLConnection;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.Proxy;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.net.URLStreamHandlerFactory;
import java.nio.charset.StandardCharsets;
import java.security.cert.Certificate;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class SubscriptionListSigningTest {

    private static final String PROTOCOL = "iyzipaytest";
    private static final String API_KEY = "apiKey";
    private static final String SECRET_KEY = "secretKey";
    private static final String AUTHORIZATION_PREFIX = "IYZWSv2 ";
    private static final String RANDOM_KEY = "&randomKey:";
    private static final String SIGNATURE = "&signature:";

    private static RecordingConnection lastConnection;

    static {
        URL.setURLStreamHandlerFactory(new URLStreamHandlerFactory() {
            @Override
            public URLStreamHandler createURLStreamHandler(String protocol) {
                return PROTOCOL.equals(protocol) ? new RecordingHandler() : null;
            }
        });
    }

    private Options options;
    private PagingRequest pagingRequest;

    @Before
    public void setUp() {
        options = new Options();
        options.setApiKey(API_KEY);
        options.setSecretKey(SECRET_KEY);
        options.setBaseUrl(PROTOCOL + "://localhost");
        pagingRequest = new PagingRequest();
        pagingRequest.setPage(1);
        pagingRequest.setCount(10);
        lastConnection = null;
    }

    @Test
    public void should_sign_requested_path_when_listing_products() {
        SubscriptionProductList.retrieve(pagingRequest, options);

        assertRequestedPathIsSigned("/v2/subscription/products");
    }

    @Test
    public void should_sign_requested_path_when_listing_customers() {
        SubscriptionCustomerList.retrieve(pagingRequest, options);

        assertRequestedPathIsSigned("/v2/subscription/customers");
    }

    @Test
    public void should_sign_requested_path_when_listing_pricing_plans() {
        SubscriptionPricingPlanList.retrieve("product-reference-code", pagingRequest, options);

        assertRequestedPathIsSigned("/v2/subscription/products/product-reference-code/pricing-plans");
    }

    private static void assertRequestedPathIsSigned(String expectedPath) {
        assertNotNull(lastConnection);
        URL requestedUrl = lastConnection.getURL();
        assertEquals(expectedPath, requestedUrl.getPath());
        assertTrue(requestedUrl.getQuery().contains("page=1"));
        assertTrue(requestedUrl.getQuery().contains("count=10"));

        String authorization = lastConnection.headers.get("Authorization");
        assertNotNull(authorization);
        assertTrue(authorization.startsWith(AUTHORIZATION_PREFIX));
        String authContent = authorization.substring(AUTHORIZATION_PREFIX.length());
        String decoded = new String(Base64.getDecoder().decode(authContent), StandardCharsets.UTF_8);
        String randomKey = decoded.substring(decoded.indexOf(RANDOM_KEY) + RANDOM_KEY.length(), decoded.indexOf(SIGNATURE));

        assertEquals(IyziAuthV2Generator.generateAuthContent(requestedUrl.getPath(), API_KEY, SECRET_KEY, randomKey, null), authContent);
    }

    private static class RecordingHandler extends URLStreamHandler {

        @Override
        protected URLConnection openConnection(URL url) {
            lastConnection = new RecordingConnection(url);
            return lastConnection;
        }

        @Override
        protected URLConnection openConnection(URL url, Proxy proxy) {
            return openConnection(url);
        }
    }

    private static class RecordingConnection extends HttpsURLConnection {

        private final Map<String, String> headers = new HashMap<String, String>();

        RecordingConnection(URL url) {
            super(url);
        }

        @Override
        public void addRequestProperty(String key, String value) {
            headers.put(key, value);
        }

        @Override
        public int getResponseCode() {
            return HTTP_OK;
        }

        @Override
        public InputStream getInputStream() {
            return new ByteArrayInputStream("{\"status\":\"success\"}".getBytes(StandardCharsets.UTF_8));
        }

        @Override
        public String getCipherSuite() {
            return null;
        }

        @Override
        public Certificate[] getLocalCertificates() {
            return null;
        }

        @Override
        public Certificate[] getServerCertificates() {
            return null;
        }

        @Override
        public void disconnect() {
        }

        @Override
        public boolean usingProxy() {
            return false;
        }

        @Override
        public void connect() {
        }
    }
}
