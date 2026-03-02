package com.liftlab.ecommerceevents.model;

import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
@Builder
public class AnalyticsResponse {
    private long activeUsers;
    private List<PageCount> topPages;
    private Map<String, Long> activeSessions;

    @Data
    @Builder
    public static class PageCount {
        private String pageUrl;
        private long count;
    }
}
