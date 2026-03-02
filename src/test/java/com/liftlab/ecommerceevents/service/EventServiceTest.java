package com.liftlab.ecommerceevents.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.google.common.util.concurrent.RateLimiter;
import com.liftlab.ecommerceevents.model.EventRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EventServiceTest {

    @Mock private StringRedisTemplate redisTemplate;
    @Mock private ZSetOperations<String, String> zSetOps;

    private ObjectMapper objectMapper;
    private EventService eventService;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
        eventService = new EventService(redisTemplate, objectMapper);
        when(redisTemplate.opsForZSet()).thenReturn(zSetOps);
    }

    private EventRequest buildRequest() {
        EventRequest req = new EventRequest();
        req.setTimestamp(Instant.now());
        req.setUserId("usr_789");
        req.setEventType("page_view");
        req.setPageUrl("/products/electronics");
        req.setSessionId("sess_456");
        return req;
    }

    @Test
    void ingest_happyPath_storesEventInRedis() {
        when(zSetOps.add(anyString(), anyString(), anyDouble())).thenReturn(true);

        eventService.ingest(buildRequest());

        verify(zSetOps).add(eq(EventService.EVENTS_KEY), anyString(), anyDouble());
    }

    @Test
    void ingest_nullTimestamp_fallsBackToNow() {
        EventRequest req = buildRequest();
        req.setTimestamp(null);
        when(zSetOps.add(anyString(), anyString(), anyDouble())).thenReturn(true);

        // Should not throw — uses Instant.now() as fallback
        assertDoesNotThrow(() -> eventService.ingest(req));
        verify(zSetOps).add(eq(EventService.EVENTS_KEY), anyString(), anyDouble());
    }

    @Test
    void ingest_rateLimited_throws429() {
        // Create a rate limiter at 1/s and consume its permit
        @SuppressWarnings("UnstableApiUsage")
        RateLimiter exhausted = RateLimiter.create(1.0);
        exhausted.tryAcquire(); // consume the one available permit
        ReflectionTestUtils.setField(eventService, "rateLimiter", exhausted);

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> eventService.ingest(buildRequest())
        );
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, ex.getStatusCode());
    }

    @Test
    void ingest_serializationFailure_throws500() throws Exception {
        ObjectMapper failingMapper = mock(ObjectMapper.class);
        when(failingMapper.writeValueAsString(any())).thenThrow(new JsonProcessingException("test") {});

        EventService serviceWithFailingMapper = new EventService(redisTemplate, failingMapper);

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> serviceWithFailingMapper.ingest(buildRequest())
        );
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, ex.getStatusCode());
    }
}
