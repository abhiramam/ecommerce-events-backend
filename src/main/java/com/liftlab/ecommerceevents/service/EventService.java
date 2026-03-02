package com.liftlab.ecommerceevents.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.common.util.concurrent.RateLimiter;
import com.liftlab.ecommerceevents.model.EventRecord;
import com.liftlab.ecommerceevents.model.EventRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class EventService {

    static final String EVENTS_KEY = "events";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    @SuppressWarnings("UnstableApiUsage")
    private final RateLimiter rateLimiter = RateLimiter.create(100.0);

    @SuppressWarnings("UnstableApiUsage")
    public void ingest(EventRequest request) {
        if (!rateLimiter.tryAcquire()) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Rate limit exceeded");
        }

        Instant ts = request.getTimestamp() != null ? request.getTimestamp() : Instant.now();

        EventRecord record = EventRecord.builder()
                .id(UUID.randomUUID().toString())
                .timestamp(ts.toEpochMilli())
                .userId(request.getUserId())
                .eventType(request.getEventType())
                .pageUrl(request.getPageUrl())
                .sessionId(request.getSessionId())
                .build();

        try {
            String json = objectMapper.writeValueAsString(record);
            redisTemplate.opsForZSet().add(EVENTS_KEY, json, record.getTimestamp());
        } catch (JsonProcessingException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to serialize event");
        }
    }
}
