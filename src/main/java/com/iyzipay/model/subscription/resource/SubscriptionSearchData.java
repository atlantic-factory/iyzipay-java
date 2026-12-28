package com.iyzipay.model.subscription.resource;

import com.google.gson.annotations.SerializedName;

import java.util.List;

public class SubscriptionSearchData {

    @SerializedName("items")
    private List<SubscriptionData> subscriptions;
    private Long totalCount;
    private Integer currentPage;
    private Integer pageCount;

    public List<SubscriptionData> getSubscriptions() {
        return subscriptions;
    }

    public void setSubscriptions(List<SubscriptionData> subscriptions) {
        this.subscriptions = subscriptions;
    }

    public Long getTotalCount() {
        return totalCount;
    }

    public void setTotalCount(Long totalCount) {
        this.totalCount = totalCount;
    }

    public Integer getCurrentPage() {
        return currentPage;
    }

    public void setCurrentPage(Integer currentPage) {
        this.currentPage = currentPage;
    }

    public Integer getPageCount() {
        return pageCount;
    }

    public void setPageCount(Integer pageCount) {
        this.pageCount = pageCount;
    }
}
