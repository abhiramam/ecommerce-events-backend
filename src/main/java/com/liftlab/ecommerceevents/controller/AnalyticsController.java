package com.liftlab.ecommerceevents.controller;

import com.liftlab.ecommerceevents.model.AnalyticsResponse;
import com.liftlab.ecommerceevents.service.AnalyticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class AnalyticsController {

    private final AnalyticsService analyticsService;
    private final RedisConnectionFactory redisConnectionFactory;

    @GetMapping("/analytics")
    public AnalyticsResponse getAnalytics() {
        return analyticsService.compute();
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        try {
            redisConnectionFactory.getConnection().ping();
            return Map.of("status", "OK");
        } catch (Exception e) {
            return Map.of("status", "ERROR", "message", e.getMessage());
        }
    }
}
