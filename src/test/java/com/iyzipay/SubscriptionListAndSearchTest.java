package com.iyzipay;

import com.iyzipay.model.subscription.SubscriptionCustomerList;
import com.iyzipay.model.subscription.SubscriptionPricingPlanList;
import com.iyzipay.model.subscription.SubscriptionProductList;
import com.iyzipay.model.subscription.SubscriptionSearch;
import com.iyzipay.model.subscription.resource.SubscriptionData;
import com.iyzipay.model.subscription.resource.SubscriptionSearchData;
import com.iyzipay.request.subscription.SearchSubscriptionRequest;
import org.junit.Before;
import org.junit.Test;

import javax.net.ssl.HttpsURLConnection;
import javax.xml.bind.DatatypeConverter;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.net.URLStreamHandlerFactory;
import java.nio.charset.Charset;
import java.security.cert.Certificate;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class SubscriptionListAndSearchTest {

    private static final String PROTOCOL = "iyzipaytest";
    private static final String API_KEY = "apiKey";
    private static final String SECRET_KEY = "secretKey";
    private static final String AUTHORIZATION_PREFIX = "IYZWSv2 ";
    private static final String RANDOM_KEY_PREFIX = "&randomKey:";
    private static final String SIGNATURE_PREFIX = "&signature:";
    private static final Charset UTF_8 = Charset.forName("UTF-8");

    private static RecordingConnection lastConnection;
    private static String responseBody;

    static {
        URL.setURLStreamHandlerFactory(new URLStreamHandlerFactory() {
            @Override
            public URLStreamHandler createURLStreamHandler(String protocol) {
                return PROTOCOL.equals(protocol) ? new RecordingHandler() : null;
            }
        });
    }

    @Before
    public void setUp() {
        lastConnection = null;
        responseBody = "{\"status\":\"success\"}";
    }

    @Test
    public void should_sign_requested_path_when_retrieving_subscription_products() {
        SubscriptionProductList.retrieve(pagingRequest(), options());

        assertRequestedPathIsSigned("/v2/subscription/products");
    }

    @Test
    public void should_sign_requested_path_when_retrieving_subscription_customers() {
        SubscriptionCustomerList.retrieve(pagingRequest(), options());

        assertRequestedPathIsSigned("/v2/subscription/customers");
    }

    @Test
    public void should_sign_requested_path_when_retrieving_subscription_pricing_plans() {
        SubscriptionPricingPlanList.retrieve("product-reference-code", pagingRequest(), options());

        assertRequestedPathIsSigned("/v2/subscription/products/product-reference-code/pricing-plans");
    }

    @Test
    public void should_parse_data_when_searching_subscriptions() {
        responseBody = "{\"status\":\"success\",\"systemTime\":1577836800000,\"data\":{"
                + "\"totalCount\":1,\"currentPage\":1,\"pageCount\":1,\"items\":[{"
                + "\"referenceCode\":\"subscription-reference-code\","
                + "\"pricingPlanReferenceCode\":\"pricing-plan-reference-code\","
                + "\"customerReferenceCode\":\"customer-reference-code\","
                + "\"subscriptionStatus\":\"ACTIVE\",\"trialDays\":0}]}}";
        SearchSubscriptionRequest request = new SearchSubscriptionRequest();
        request.setSubscriptionStatus("ACTIVE");

        SubscriptionSearch subscriptionSearch = SubscriptionSearch.search(request, pagingRequest(), options());

        assertEquals("success", subscriptionSearch.getStatus());
        SubscriptionSearchData subscriptionSearchData = subscriptionSearch.getSubscriptionSearchData();
        assertNotNull(subscriptionSearchData);
        assertEquals(Long.valueOf(1), subscriptionSearchData.getTotalCount());
        assertEquals(Integer.valueOf(1), subscriptionSearchData.getCurrentPage());
        assertEquals(Integer.valueOf(1), subscriptionSearchData.getPageCount());
        assertEquals(1, subscriptionSearchData.getSubscriptions().size());
        SubscriptionData subscription = subscriptionSearchData.getSubscriptions().get(0);
        assertEquals("subscription-reference-code", subscription.getReferenceCode());
        assertEquals("pricing-plan-reference-code", subscription.getPricingPlanReferenceCode());
        assertEquals("customer-reference-code", subscription.getCustomerReferenceCode());
        assertEquals("ACTIVE", subscription.getSubscriptionStatus());
        assertEquals(Integer.valueOf(0), subscription.getTrialDays());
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
        String decodedAuthContent = new String(DatatypeConverter.parseBase64Binary(authContent), UTF_8);
        String randomKey = decodedAuthContent.substring(
                decodedAuthContent.indexOf(RANDOM_KEY_PREFIX) + RANDOM_KEY_PREFIX.length(),
                decodedAuthContent.indexOf(SIGNATURE_PREFIX));

        assertEquals(IyziAuthV2Generator.generateAuthContent(requestedUrl.getPath(), API_KEY, SECRET_KEY, randomKey, null), authContent);
    }

    private static PagingRequest pagingRequest() {
        PagingRequest pagingRequest = new PagingRequest();
        pagingRequest.setPage(1);
        pagingRequest.setCount(10);
        return pagingRequest;
    }

    private static Options options() {
        Options options = new Options();
        options.setApiKey(API_KEY);
        options.setSecretKey(SECRET_KEY);
        options.setBaseUrl(PROTOCOL + "://localhost");
        return options;
    }

    private static class RecordingHandler extends URLStreamHandler {

        @Override
        protected URLConnection openConnection(URL url) {
            lastConnection = new RecordingConnection(url);
            return lastConnection;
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
            return new ByteArrayInputStream(responseBody.getBytes(UTF_8));
        }

        @Override
        public void connect() {
        }

        @Override
        public void disconnect() {
        }

        @Override
        public boolean usingProxy() {
            return false;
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
    }
}
