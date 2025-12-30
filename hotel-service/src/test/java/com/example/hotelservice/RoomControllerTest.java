package com.example.hotelservice;

import com.example.hotelservice.dto.AvailabilityRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class RoomControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void recommendSkipsLockedRooms() throws Exception {
        AvailabilityRequest req1 = new AvailabilityRequest("req-1", "b1", LocalDate.of(2030, 1, 1), LocalDate.of(2030, 1, 2));
        AvailabilityRequest req2 = new AvailabilityRequest("req-2", "b2", LocalDate.of(2030, 1, 1), LocalDate.of(2030, 1, 2));

        confirm(1L, req1);
        confirm(2L, req2);

        MvcResult result = mockMvc.perform(get("/api/rooms/recommend")
                        .param("startDate", "2030-01-01")
                        .param("endDate", "2030-01-02")
                        .with(SecurityMockMvcRequestPostProcessors.jwt().jwt(jwt -> jwt.claim("roles", List.of("USER")).subject("tester").tokenValue("token")).authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isOk())
                .andReturn();

        List<java.util.Map<String, Object>> rooms = objectMapper.readValue(result.getResponse().getContentAsByteArray(), List.class);
        assertThat(rooms).isNotEmpty();
        // locked rooms should be filtered out
        List<Long> ids = rooms.stream().map(r -> Long.valueOf(r.get("id").toString())).toList();
        assertThat(ids).doesNotContain(1L, 2L);
    }

    @Test
    void returnsConflictOnOverlappingLock() throws Exception {
        AvailabilityRequest req = new AvailabilityRequest("req-3", "b3", LocalDate.of(2030, 3, 1), LocalDate.of(2030, 3, 5));
        confirm(1L, req);

        mockMvc.perform(post("/api/rooms/1/confirm-availability")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(new AvailabilityRequest("req-4", "b4", LocalDate.of(2030, 3, 2), LocalDate.of(2030, 3, 6))))
                        .with(SecurityMockMvcRequestPostProcessors.jwt().jwt(jwt -> jwt.claim("roles", List.of("USER")).subject("tester").tokenValue("token")).authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isConflict());
    }

    private void confirm(Long roomId, AvailabilityRequest request) throws Exception {
        mockMvc.perform(post("/api/rooms/" + roomId + "/confirm-availability")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(request))
                        .with(SecurityMockMvcRequestPostProcessors.jwt().jwt(jwt -> jwt.claim("roles", List.of("USER")).subject("tester").tokenValue("token")).authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isOk());
    }
}
