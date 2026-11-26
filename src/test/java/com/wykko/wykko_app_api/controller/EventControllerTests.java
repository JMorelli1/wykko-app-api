package com.wykko.wykko_app_api.controller;

import com.wykko.wykko_app_api.service.EventService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(EventController.class)
@AutoConfigureMockMvc(addFilters = false)
class EventControllerTests {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private EventService events;

    @Test
    void createRejectsEvenJudgeCount() throws Exception {
        mockMvc.perform(post("/tournaments/1/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Forms\",\"judgeCount\":2}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.fields[0].field").value("judgeCount"))
                .andExpect(jsonPath("$.fields[0].message").value("Value must be an odd integer"));

        verifyNoInteractions(events);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"name\":\"Forms\"}", "{\"name\":\"Forms\",\"judgeCount\":null}"})
    void createRequiresJudgeCount(String body) throws Exception {
        mockMvc.perform(post("/tournaments/1/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.fields.length()").value(1))
                .andExpect(jsonPath("$.fields[0].field").value("judgeCount"))
                .andExpect(jsonPath("$.fields[0].message").value("must not be null"));

        verifyNoInteractions(events);
    }

    @Test
    void assignmentRequiresScorekeeperIdField() throws Exception {
        mockMvc.perform(patch("/tournaments/1/events/assignScorekeeper")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventId\":2}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));

        verifyNoInteractions(events);
    }
}
