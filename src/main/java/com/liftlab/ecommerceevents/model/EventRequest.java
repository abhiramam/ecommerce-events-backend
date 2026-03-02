package com.liftlab.ecommerceevents.model;

import lombok.Data;

import java.time.Instant;

@Data
public class EventRequest {
    private Instant timestamp;
    private String userId;
    private String eventType;
    private String pageUrl;
    private String sessionId;
}
