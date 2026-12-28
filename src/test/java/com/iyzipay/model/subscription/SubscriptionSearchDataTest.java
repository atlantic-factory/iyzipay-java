package com.iyzipay.model.subscription;

import com.google.gson.Gson;
import com.iyzipay.model.subscription.resource.SubscriptionData;
import com.iyzipay.model.subscription.resource.SubscriptionSearchData;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

public class SubscriptionSearchDataTest {

    @Test
    public void should_parse_data_of_subscription_search_response() {
        String response = "{\"status\":\"success\",\"systemTime\":1700000000000,\"data\":{"
                + "\"totalCount\":1,\"currentPage\":1,\"pageCount\":1,\"items\":[{"
                + "\"referenceCode\":\"subscription-reference-code\","
                + "\"pricingPlanReferenceCode\":\"pricing-plan-reference-code\","
                + "\"customerReferenceCode\":\"customer-reference-code\","
                + "\"subscriptionStatus\":\"ACTIVE\"}]}}";

        SubscriptionSearch subscriptionSearch = new Gson().fromJson(response, SubscriptionSearch.class);

        assertEquals("success", subscriptionSearch.getStatus());
        SubscriptionSearchData data = subscriptionSearch.getSubscriptionSearchData();
        assertNotNull(data);
        assertEquals(Long.valueOf(1), data.getTotalCount());
        assertEquals(Integer.valueOf(1), data.getCurrentPage());
        assertEquals(Integer.valueOf(1), data.getPageCount());
        assertNotNull(data.getSubscriptions());
        assertEquals(1, data.getSubscriptions().size());
        SubscriptionData subscription = data.getSubscriptions().get(0);
        assertEquals("subscription-reference-code", subscription.getReferenceCode());
        assertEquals("pricing-plan-reference-code", subscription.getPricingPlanReferenceCode());
        assertEquals("customer-reference-code", subscription.getCustomerReferenceCode());
        assertEquals("ACTIVE", subscription.getSubscriptionStatus());
    }
}
