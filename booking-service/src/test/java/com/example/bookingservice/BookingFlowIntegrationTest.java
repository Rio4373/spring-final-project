package com.example.bookingservice;

import com.example.bookingservice.entity.Booking;
import com.example.bookingservice.entity.BookingStatus;
import com.example.bookingservice.repository.BookingRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.IOException;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(OrderAnnotation.class)
class BookingFlowIntegrationTest {

    private static MockWebServer hotelServer;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private BookingRepository bookingRepository;

    @DynamicPropertySource
    static void hotelProps(DynamicPropertyRegistry registry) {
        try {
            hotelServer = new MockWebServer();
            hotelServer.start();
            registry.add("services.hotel.base-url", () -> hotelServer.url("/").toString());
            registry.add("services.hotel.retries", () -> 1);
            registry.add("services.hotel.retry-delay-ms", () -> 100);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    @AfterAll
    void shutdown() throws IOException {
        hotelServer.shutdown();
    }

    @Test
    @Order(1)
    void createBookingSuccess() throws Exception {
        hotelServer.enqueue(new MockResponse().setBody("{\"roomId\":1,\"status\":\"HELD\",\"message\":\"ok\"}")
                .setHeader("Content-Type", "application/json"));

        String token = registerAndLogin("alice", "password");

        String body = "{\"roomId\":1,\"autoSelect\":false,\"startDate\":\"2030-01-01\",\"endDate\":\"2030-01-05\"}";
        MvcResult result = mockMvc.perform(post("/api/booking")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();

        com.example.bookingservice.dto.BookingResponse booking = objectMapper.readValue(result.getResponse().getContentAsByteArray(), com.example.bookingservice.dto.BookingResponse.class);
        Optional<Booking> persisted = bookingRepository.findById(booking.id());
        assertThat(persisted).isPresent();
        assertThat(persisted.get().getStatus()).isEqualTo(BookingStatus.CONFIRMED);
    }

    @Test
    @Order(2)
    void createBookingCompensatesOnFailure() throws Exception {
        hotelServer.enqueue(new MockResponse().setResponseCode(500));
        hotelServer.enqueue(new MockResponse().setBody("{\"roomId\":2,\"status\":\"RELEASED\",\"message\":\"released\"}")
                .setHeader("Content-Type", "application/json"));

        String token = registerAndLogin("bob", "password");

        String body = "{\"roomId\":2,\"autoSelect\":false,\"startDate\":\"2030-02-01\",\"endDate\":\"2030-02-02\"}";
        mockMvc.perform(post("/api/booking")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content(body))
                .andExpect(status().isConflict());

        Booking booking = bookingRepository.findAll().stream()
                .filter(b -> b.getRoomId() == 2L)
                .findFirst().orElseThrow();
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(hotelServer.getRequestCount()).isGreaterThan(1);
    }

    private String registerAndLogin(String username, String password) throws Exception {
        mockMvc.perform(post("/api/user/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isCreated());

        MvcResult auth = mockMvc.perform(post("/api/user/auth")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        java.util.Map<String, String> map = objectMapper.readValue(auth.getResponse().getContentAsByteArray(), java.util.Map.class);
        return map.get("token");
    }
}
