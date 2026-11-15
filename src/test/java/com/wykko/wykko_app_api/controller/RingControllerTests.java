package com.wykko.wykko_app_api.controller;

import com.wykko.wykko_app_api.model.dto.CreateRingRequest;
import com.wykko.wykko_app_api.model.dto.PatchRingRequest;
import com.wykko.wykko_app_api.exception.RingDeleteException;
import com.wykko.wykko_app_api.exception.RingNotFoundException;
import com.wykko.wykko_app_api.exception.TournamentNotFoundException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import com.wykko.wykko_app_api.exception.RingSaveException;
import com.wykko.wykko_app_api.model.entity.Ring;
import com.wykko.wykko_app_api.model.entity.Tournament;
import com.wykko.wykko_app_api.service.RingService;
import org.hibernate.collection.spi.PersistentBag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(RingController.class)
@AutoConfigureMockMvc(addFilters = false)
class RingControllerTests {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RingService ringService;

    private Ring detachedRing() {
        Tournament tournament = Tournament.builder().name("Tournament").venue("Venue")
                .startTimestamp(Instant.parse("2026-11-14T15:00:00Z")).build();
        tournament.setId(1L);
        tournament.setRings(List.of());
        // An uninitialized Hibernate collection with no session, as after a service transaction ends.
        tournament.setCompetitors(new PersistentBag<>());
        Ring ring = Ring.builder().name("Ring A").location("Main hall").tournament(tournament).build();
        ring.setId(7L);
        return ring;
    }

    @Test
    void createRingSerializesTheTournamentLinkWithoutLoadingItsCollections() throws Exception {
        when(ringService.createRing(eq(1L), any(CreateRingRequest.class))).thenReturn(detachedRing());

        mockMvc.perform(post("/tournaments/1/rings").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Ring A","location":"Main hall"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/tournaments/1/rings/7"))
                .andExpect(jsonPath("$.ringId").value(7))
                .andExpect(jsonPath("$.name").value("Ring A"))
                .andExpect(jsonPath("$.location").value("Main hall"))
                .andExpect(jsonPath("$.tournamentId").value(1))
                .andExpect(jsonPath("$.tournament").doesNotExist());
    }

    @Test
    void getRingSerializesTheTournamentLinkWithoutLoadingItsCollections() throws Exception {
        when(ringService.getRing(1L, 7L)).thenReturn(detachedRing());

        mockMvc.perform(get("/tournaments/1/rings/7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tournamentId").value(1))
                .andExpect(jsonPath("$.tournament").doesNotExist());
    }

    @Test
    void listRingsSerializesTheTournamentLinkWithoutLoadingItsCollections() throws Exception {
        when(ringService.getRingList(1L)).thenReturn(List.of(detachedRing()));

        mockMvc.perform(get("/tournaments/1/rings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].tournamentId").value(1))
                .andExpect(jsonPath("$[0].tournament").doesNotExist());
    }

    @Test
    void invalidFieldsReturnAllFieldErrorsWithoutCallingTheService() throws Exception {
        mockMvc.perform(post("/tournaments/1/rings").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"location\":\"" + "x".repeat(256) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.fields.length()").value(2))
                .andExpect(jsonPath("$.fields[0].field").value("location"))
                .andExpect(jsonPath("$.fields[0].message").value("location must be at most 255 characters"))
                .andExpect(jsonPath("$.fields[1].field").value("name"))
                .andExpect(jsonPath("$.fields[1].message").value("name is required"))
                .andExpect(header().doesNotExist("Location"));

        verifyNoInteractions(ringService);
    }

    @Test
    void saveFailureReturnsARingSpecificErrorWithoutDatabaseDetails() throws Exception {
        when(ringService.createRing(eq(1L), any(CreateRingRequest.class)))
                .thenThrow(new RingSaveException("sensitive database diagnostic"));

        mockMvc.perform(post("/tournaments/1/rings").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ring A\",\"location\":\"Hall\"}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("RING_SAVE_FAILED"))
                .andExpect(jsonPath("$.message").value("The ring could not be saved"));
    }

    @Test
    void patchReturnsRingResponseWithoutLoadingTournamentCollections() throws Exception {
        when(ringService.patchRing(1L, 7L, new PatchRingRequest("Ring A", null))).thenReturn(detachedRing());
        mockMvc.perform(patch("/tournaments/1/rings/7").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ring A\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ringId").value(7))
                .andExpect(jsonPath("$.name").value("Ring A"))
                .andExpect(jsonPath("$.location").value("Main hall"))
                .andExpect(jsonPath("$.tournamentId").value(1))
                .andExpect(jsonPath("$.tournament").doesNotExist());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"name\":null,\"location\":null}", "{\"location\":\"\"}"})
    void patchAcceptsOptionalFields(String body) throws Exception {
        when(ringService.patchRing(eq(1L), eq(7L), any())).thenReturn(detachedRing());
        mockMvc.perform(patch("/tournaments/1/rings/7").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        verify(ringService).patchRing(eq(1L), eq(7L), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t", "a\u0000b"})
    void patchRejectsInvalidName(String name) throws Exception {
        // Escape control characters for a valid JSON body.
        String escaped = name.replace("\t", "\\t").replace("\u0000", "\\u0000");
        mockMvc.perform(patch("/tournaments/1/rings/7").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + escaped + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.fields[0].field").value("name"));
        verifyNoInteractions(ringService);
    }

    @Test
    void patchReportsAllOversizedFields() throws Exception {
        mockMvc.perform(patch("/tournaments/1/rings/7").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + "n".repeat(256) + "\",\"location\":\"" + "l".repeat(256) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.length()").value(2));
        verifyNoInteractions(ringService);
    }

    @Test
    void patchRejectsNullCharacterInLocation() throws Exception {
        mockMvc.perform(patch("/tournaments/1/rings/7").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"location\":\"a\\u0000b\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields[0].field").value("location"));
        verifyNoInteractions(ringService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "{"})
    void patchRejectsUnreadableBodies(String body) throws Exception {
        mockMvc.perform(patch("/tournaments/1/rings/7").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        verifyNoInteractions(ringService);
    }

    @Test
    void deleteReturnsNoContent() throws Exception {
        mockMvc.perform(delete("/tournaments/1/rings/7"))
                .andExpect(status().isNoContent()).andExpect(content().string(""));
        verify(ringService).deleteRing(1L, 7L);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/tournaments/bad/rings/7", "/tournaments/1/rings/bad"})
    void mutationIdentifiersMustBeNumeric(String path) throws Exception {
        mockMvc.perform(patch(path).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_ID"));
        mockMvc.perform(delete(path))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_ID"));
        verifyNoInteractions(ringService);
    }

    @Test
    void mutationsReturnExistingNotFoundErrors() throws Exception {
        for (var failure : List.of(new RingNotFoundException(7L), new TournamentNotFoundException(1L))) {
            String code = failure instanceof RingNotFoundException ? "RING_NOT_FOUND" : "TOURNAMENT_NOT_FOUND";
            doThrow(failure).when(ringService).patchRing(eq(1L), eq(7L), any());
            doThrow(failure).when(ringService).deleteRing(1L, 7L);
            mockMvc.perform(patch("/tournaments/1/rings/7").contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value(code));
            mockMvc.perform(delete("/tournaments/1/rings/7"))
                    .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value(code));
        }
    }

    @Test
    void mutationFailuresReturnSanitizedRingErrors() throws Exception {
        when(ringService.patchRing(eq(1L), eq(7L), any()))
                .thenThrow(new RingSaveException("sensitive database diagnostic"));
        doThrow(new RingDeleteException(new RuntimeException("sensitive database diagnostic")))
                .when(ringService).deleteRing(1L, 7L);
        mockMvc.perform(patch("/tournaments/1/rings/7").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("RING_SAVE_FAILED"))
                .andExpect(jsonPath("$.message").value("The ring could not be saved"));
        mockMvc.perform(delete("/tournaments/1/rings/7"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("RING_DELETE_FAILED"))
                .andExpect(jsonPath("$.message").value("The ring could not be deleted"));
    }
}
