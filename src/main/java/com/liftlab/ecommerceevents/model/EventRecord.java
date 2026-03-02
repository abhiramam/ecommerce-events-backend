package com.liftlab.ecommerceevents.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EventRecord {
    private String id;
    private long timestamp;
    private String userId;
    private String eventType;
    private String pageUrl;
    private String sessionId;
}
