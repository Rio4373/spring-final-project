package com.example.bookingservice.client;

import com.example.bookingservice.dto.AvailabilityRequest;
import com.example.bookingservice.dto.AvailabilityResponse;
import com.example.bookingservice.dto.RoomDto;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.loadbalancer.LoadBalancerClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

@Component
public class HotelClient {

    private static final Logger log = LoggerFactory.getLogger(HotelClient.class);

    private final RestTemplate restTemplate;
    private final LoadBalancerClient loadBalancerClient;

    @Value("${services.hotel.base-url:http://hotel-service}")
    private String baseUrl;

    @Value("${services.hotel.retries:3}")
    private int maxRetries;

    @Value("${services.hotel.retry-delay-ms:500}")
    private long retryDelayMs;

    public HotelClient(RestTemplate restTemplate, LoadBalancerClient loadBalancerClient) {
        this.restTemplate = restTemplate;
        this.loadBalancerClient = loadBalancerClient;
    }

    public List<RoomDto> recommend(LocalDate startDate, LocalDate endDate) {
        String url = resolveBaseUrl() + "/api/rooms/recommend?startDate={start}&endDate={end}";
        ResponseEntity<RoomDto[]> response = restTemplate.exchange(url, HttpMethod.GET, new HttpEntity<>(buildHeaders()), RoomDto[].class, startDate, endDate);
        RoomDto[] body = response.getBody();
        return body == null ? Collections.emptyList() : Arrays.asList(body);
    }

    public AvailabilityResponse confirmAvailability(Long roomId, AvailabilityRequest request, String correlationId) {
        String url = resolveBaseUrl() + "/api/rooms/" + roomId + "/confirm-availability";
        return executeWithRetry(() -> restTemplate.exchange(url, HttpMethod.POST,
                        new HttpEntity<>(request, buildHeaders(correlationId)), AvailabilityResponse.class)
                .getBody(), "confirm", correlationId);
    }

    public AvailabilityResponse release(Long roomId, AvailabilityRequest request, String correlationId) {
        String url = resolveBaseUrl() + "/api/rooms/" + roomId + "/release";
        try {
            return restTemplate.exchange(url, HttpMethod.POST,
                    new HttpEntity<>(request, buildHeaders(correlationId)), AvailabilityResponse.class).getBody();
        } catch (RestClientException ex) {
            log.warn("[{}] Failed to release slot for room {}: {}", correlationId, roomId, ex.getMessage());
            return new AvailabilityResponse(roomId, "FAILED", "Release failed: " + ex.getMessage());
        }
    }

    private AvailabilityResponse executeWithRetry(java.util.concurrent.Callable<AvailabilityResponse> callable, String action, String correlationId) {
        int attempt = 0;
        RestClientException lastException = null;
        while (attempt < maxRetries) {
            try {
                return callable.call();
            } catch (HttpStatusCodeException ex) {
                if (ex.getStatusCode().is4xxClientError()) {
                    throw ex;
                }
                lastException = ex;
            } catch (RestClientException ex) {
                lastException = ex;
            } catch (Exception ex) {
                throw new RestClientException("Unexpected error", ex);
            }
            attempt++;
            long sleep = retryDelayMs * attempt;
            log.warn("[{}] {} attempt {} failed, retrying in {} ms: {}", correlationId, action, attempt, sleep, lastException != null ? lastException.getMessage() : "error");
            try {
                Thread.sleep(sleep);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        throw new RestClientException("Failed to " + action + " availability after retries", lastException);
    }

    private HttpHeaders buildHeaders() {
        return buildHeaders(UUID.randomUUID().toString());
    }

    private HttpHeaders buildHeaders(String correlationId) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        String token = currentToken();
        if (token != null) {
            headers.setBearerAuth(token);
        }
        headers.add("X-Correlation-Id", correlationId);
        return headers;
    }

    private String currentToken() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken jwt) {
            return jwt.getToken().getTokenValue();
        }
        return null;
    }

    private String resolveBaseUrl() {
        if (baseUrl.startsWith("http")) {
            return baseUrl;
        }
        ServiceInstance instance = loadBalancerClient.choose(baseUrl);
        if (instance == null) {
            throw new IllegalArgumentException("Service Instance cannot be null, serviceId: " + baseUrl);
        }
        return instance.getUri().toString();
    }
}
