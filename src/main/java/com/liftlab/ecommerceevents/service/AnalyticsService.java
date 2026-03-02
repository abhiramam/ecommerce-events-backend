package com.liftlab.ecommerceevents.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.liftlab.ecommerceevents.model.AnalyticsResponse;
import com.liftlab.ecommerceevents.model.AnalyticsResponse.PageCount;
import com.liftlab.ecommerceevents.model.EventRecord;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AnalyticsService {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public AnalyticsResponse compute() {
        long now = System.currentTimeMillis();
        long fifteenMinAgo = now - 15L * 60 * 1000;
        long fiveMinAgo = now - 5L * 60 * 1000;

        // Prune events older than 15 minutes
        redisTemplate.opsForZSet().removeRangeByScore(EventService.EVENTS_KEY, Double.NEGATIVE_INFINITY, fifteenMinAgo - 1);

        // Fetch all events in the 15-minute window
        Set<String> raw = redisTemplate.opsForZSet().rangeByScore(EventService.EVENTS_KEY, fifteenMinAgo, now);

        List<EventRecord> records = new ArrayList<>();
        if (raw != null) {
            for (String json : raw) {
                try {
                    records.add(objectMapper.readValue(json, EventRecord.class));
                } catch (Exception ignored) {
                }
            }
        }

        // Active users: distinct userIds in last 5 minutes
        long activeUsers = records.stream()
                .filter(r -> r.getTimestamp() >= fiveMinAgo)
                .map(EventRecord::getUserId)
                .distinct()
                .count();

        // Top 5 pages by count in last 15 minutes
        List<PageCount> topPages = records.stream()
                .collect(Collectors.groupingBy(EventRecord::getPageUrl, Collectors.counting()))
                .entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(5)
                .map(e -> PageCount.builder().pageUrl(e.getKey()).count(e.getValue()).build())
                .toList();

        // Active sessions: per userId, count of distinct sessionIds in last 5 minutes
        Map<String, Long> activeSessions = records.stream()
                .filter(r -> r.getTimestamp() >= fiveMinAgo)
                .collect(Collectors.groupingBy(
                        EventRecord::getUserId,
                        Collectors.mapping(EventRecord::getSessionId, Collectors.toSet())
                ))
                .entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, e -> (long) e.getValue().size()));

        return AnalyticsResponse.builder()
                .activeUsers(activeUsers)
                .topPages(topPages)
                .activeSessions(activeSessions)
                .build();
    }
}
