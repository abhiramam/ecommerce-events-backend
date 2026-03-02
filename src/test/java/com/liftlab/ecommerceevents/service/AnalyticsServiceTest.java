package com.liftlab.ecommerceevents.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.liftlab.ecommerceevents.model.AnalyticsResponse;
import com.liftlab.ecommerceevents.model.EventRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;

import java.util.LinkedHashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AnalyticsServiceTest {

    @Mock private StringRedisTemplate redisTemplate;
    @Mock private ZSetOperations<String, String> zSetOps;

    private ObjectMapper objectMapper;
    private AnalyticsService analyticsService;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
        analyticsService = new AnalyticsService(redisTemplate, objectMapper);
        when(redisTemplate.opsForZSet()).thenReturn(zSetOps);
    }

    @Test
    void compute_nullFromRedis_returnsZeroMetrics() {
        when(zSetOps.rangeByScore(anyString(), anyDouble(), anyDouble())).thenReturn(null);

        AnalyticsResponse response = analyticsService.compute();

        assertEquals(0, response.getActiveUsers());
        assertTrue(response.getTopPages().isEmpty());
        assertTrue(response.getActiveSessions().isEmpty());
    }

    @Test
    void compute_withRecentEvents_calculatesCorrectMetrics() throws Exception {
        long now = System.currentTimeMillis();

        // r1 and r2: within last 5 min → counted for activeUsers and activeSessions
        // r3: 10 min ago → counted only for topPages (15-min window), not activeUsers
        EventRecord r1 = record("1", "u1", "/home", "s1", now - 2 * 60_000);
        EventRecord r2 = record("2", "u2", "/products", "s2", now - 3 * 60_000);
        EventRecord r3 = record("3", "u1", "/home", "s3", now - 10 * 60_000);

        Set<String> json = new LinkedHashSet<>();
        json.add(objectMapper.writeValueAsString(r1));
        json.add(objectMapper.writeValueAsString(r2));
        json.add(objectMapper.writeValueAsString(r3));
        when(zSetOps.rangeByScore(anyString(), anyDouble(), anyDouble())).thenReturn(json);

        AnalyticsResponse response = analyticsService.compute();

        // 2 distinct users (u1, u2) in last 5 min
        assertEquals(2, response.getActiveUsers());

        // /home has 2 hits total (15-min window), /products has 1 → /home is first
        assertEquals(2, response.getTopPages().size());
        assertEquals("/home", response.getTopPages().get(0).getPageUrl());
        assertEquals(2L, response.getTopPages().get(0).getCount());

        // Active sessions (5-min window): u1→1 distinct session (s1), u2→1 (s2)
        assertEquals(1L, response.getActiveSessions().get("u1"));
        assertEquals(1L, response.getActiveSessions().get("u2"));
        // u1's s3 session is in 10-min-ago event, outside 5-min window → not counted
        assertNull(response.getActiveSessions().get("u3"));
    }

    @Test
    void compute_multipleSessionsPerUser_countsDistinct() throws Exception {
        long now = System.currentTimeMillis();

        // u1 has 3 distinct sessions in last 5 min
        EventRecord r1 = record("1", "u1", "/home", "s1", now - 60_000);
        EventRecord r2 = record("2", "u1", "/cart", "s2", now - 90_000);
        EventRecord r3 = record("3", "u1", "/home", "s3", now - 120_000);
        // u1 revisiting s1 — should not double-count
        EventRecord r4 = record("4", "u1", "/checkout", "s1", now - 150_000);

        Set<String> json = new LinkedHashSet<>();
        json.add(objectMapper.writeValueAsString(r1));
        json.add(objectMapper.writeValueAsString(r2));
        json.add(objectMapper.writeValueAsString(r3));
        json.add(objectMapper.writeValueAsString(r4));
        when(zSetOps.rangeByScore(anyString(), anyDouble(), anyDouble())).thenReturn(json);

        AnalyticsResponse response = analyticsService.compute();

        // 3 distinct sessions for u1 (s1, s2, s3)
        assertEquals(3L, response.getActiveSessions().get("u1"));
    }

    @Test
    void compute_topPagesLimitedToFive() throws Exception {
        long now = System.currentTimeMillis();

        Set<String> json = new LinkedHashSet<>();
        for (int i = 1; i <= 7; i++) {
            // Each page gets i hits (page7 has most, page1 has least)
            for (int j = 0; j < i; j++) {
                json.add(objectMapper.writeValueAsString(
                        record(i + "-" + j, "u1", "/page" + i, "s1", now - 60_000)));
            }
        }
        when(zSetOps.rangeByScore(anyString(), anyDouble(), anyDouble())).thenReturn(json);

        AnalyticsResponse response = analyticsService.compute();

        assertEquals(5, response.getTopPages().size());
        // Top page should be /page7 with 7 hits
        assertEquals("/page7", response.getTopPages().get(0).getPageUrl());
        assertEquals(7L, response.getTopPages().get(0).getCount());
    }

    @Test
    void compute_corruptedJson_skipsAndContinuesGracefully() throws Exception {
        long now = System.currentTimeMillis();
        EventRecord valid = record("1", "u1", "/home", "s1", now - 60_000);

        Set<String> json = new LinkedHashSet<>();
        json.add("not-valid-json{{{{");
        json.add(objectMapper.writeValueAsString(valid));
        when(zSetOps.rangeByScore(anyString(), anyDouble(), anyDouble())).thenReturn(json);

        AnalyticsResponse response = analyticsService.compute();

        // Only the valid record counted
        assertEquals(1, response.getActiveUsers());
    }

    // --- helpers ---

    private EventRecord record(String id, String userId, String pageUrl, String sessionId, long timestamp) {
        return EventRecord.builder()
                .id(id)
                .userId(userId)
                .pageUrl(pageUrl)
                .sessionId(sessionId)
                .timestamp(timestamp)
                .eventType("page_view")
                .build();
    }
}
