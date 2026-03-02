package com.liftlab.ecommerceevents.service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
import java.util.Random;

/**
 * Standalone mock data generator. Run main() with backend + Redis running locally.
 * Sends random events to http://localhost:8080/api/events at ~100 req/s.
 */
public class MockDataGenerator {

    private static final String URL = "http://localhost:8080/api/events";
    private static final List<String> EVENT_TYPES = List.of("PAGE_VIEW", "CLICK", "ADD_TO_CART", "PURCHASE", "SEARCH");
    private static final List<String> PAGES = List.of("/home", "/products", "/cart", "/checkout", "/about", "/contact");
    private static final List<String> USERS = List.of("u1", "u2", "u3", "u4", "u5", "u6", "u7", "u8", "u9", "u10");

    public static void main(String[] args) throws Exception {
        HttpClient client = HttpClient.newHttpClient();
        Random random = new Random();

        System.out.println("MockDataGenerator starting — sending events to " + URL);

        while (true) {
            String userId = USERS.get(random.nextInt(USERS.size()));
            String eventType = EVENT_TYPES.get(random.nextInt(EVENT_TYPES.size()));
            String pageUrl = PAGES.get(random.nextInt(PAGES.size()));
            String sessionId = "s-" + (random.nextInt(5) + 1); // 5 sessions per user
            String timestamp = Instant.now().toString(); // ISO 8601 e.g. "2024-03-15T14:30:00Z"

            String body = String.format(
                    "{\"user_id\":\"%s\",\"event_type\":\"%s\",\"page_url\":\"%s\",\"session_id\":\"%s\",\"timestamp\":\"%s\"}",
                    userId, eventType, pageUrl, sessionId, timestamp
            );

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(URL))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();

            try {
                HttpResponse<Void> response = client.send(request, HttpResponse.BodyHandlers.discarding());
                if (response.statusCode() == 429) {
                    Thread.sleep(50);
                } else {
                    Thread.sleep(10);
                }
            } catch (Exception e) {
                System.err.println("Error sending event: " + e.getMessage());
                Thread.sleep(500);
            }
        }
    }
}
