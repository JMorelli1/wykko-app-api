package com.wykko.wykko_app_api.controller;

import com.wykko.wykko_app_api.exception.TournamentNotFoundException;
import com.wykko.wykko_app_api.exception.TournamentSaveException;
import com.wykko.wykko_app_api.exception.TournamentValidationException;
import com.wykko.wykko_app_api.model.dto.CreateTournamentRequest;
import com.wykko.wykko_app_api.model.dto.PatchTournamentRequest;
import com.wykko.wykko_app_api.model.dto.TournamentResponse;
import com.wykko.wykko_app_api.model.dto.ValidationApiError.FieldIssue;
import com.wykko.wykko_app_api.model.entity.Tournament;
import com.wykko.wykko_app_api.service.TournamentService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
 
import java.time.Instant;
import java.util.List;
 
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
 
// Same slice setup as UserControllerTests: filters are off, so permissions are covered in integration tests.
@WebMvcTest(TournamentController.class)
@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc(addFilters = false)
@WithMockUser(authorities = "tournaments:manage")
class TournamentControllerTests {
 
    @Autowired
    private MockMvc mockMvc;
 
    @MockitoBean
    private TournamentService tournamentService;
 
    private static Tournament tournament(Long id, String name, String venue, String startUtc) {
        Tournament tournament = Tournament.builder()
                .name(name).venue(venue).startTimestamp(Instant.parse(startUtc)).build();
        tournament.setId(id);
        return tournament;
    }
 
    private static String json(String name, String venue, String start) {
        return """
                {"name": "%s", "venue": "%s", "startTimestamp": "%s"}
                """.formatted(name, venue, start);
    }
 
    // --- create tournament ---
 
    @Test
    void createTournamentReturnsTheSavedIdentifierNameVenueAndStart() throws Exception {
        when(tournamentService.createTournament(any(CreateTournamentRequest.class)))
                .thenReturn(tournament(7L, "Sunshine Classic", "Jinks Middle School", "2026-09-12T15:00:00Z"));
 
        mockMvc.perform(post("/tournaments").contentType(MediaType.APPLICATION_JSON)
                        .content(json("Sunshine Classic", "Jinks Middle School", "2026-09-12T10:00:00-05:00")))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/tournaments/7"))
                .andExpect(jsonPath("$.tournamentId").value(7))
                .andExpect(jsonPath("$.name").value("Sunshine Classic"))
                .andExpect(jsonPath("$.venue").value("Jinks Middle School"))
                .andExpect(jsonPath("$.startTimestamp").value("2026-09-12T15:00:00Z"));
 
        ArgumentCaptor<CreateTournamentRequest> sent = ArgumentCaptor.forClass(CreateTournamentRequest.class);
        verify(tournamentService).createTournament(sent.capture());
        assertThat(sent.getValue().name()).isEqualTo("Sunshine Classic");
        assertThat(sent.getValue().venue()).isEqualTo("Jinks Middle School");
        assertThat(sent.getValue().startTimestamp()).isEqualTo("2026-09-12T10:00:00-05:00");
    }
 
    @Test
    void createTournamentRejectsInvalidInputWithFieldErrors() throws Exception {
        when(tournamentService.createTournament(any(CreateTournamentRequest.class)))
                .thenThrow(new TournamentValidationException(List.of(new FieldIssue("name", "name is required"))));
 
        mockMvc.perform(post("/tournaments").contentType(MediaType.APPLICATION_JSON)
                        .content(json("", "Venue", "2026-09-12T10:00:00-05:00")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.fields[0].field").value("name"))
                .andExpect(jsonPath("$.fields[0].message").value("name is required"))
                .andExpect(jsonPath("$.tournamentId").doesNotExist());
    }
 
    @Test
    void createTournamentRejectsMalformedJsonWithoutCallingTheService() throws Exception {
        mockMvc.perform(post("/tournaments").contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
 
        verifyNoInteractions(tournamentService);
    }
 
    @Test
    void createTournamentReturnsAnErrorWhenTheSaveFails() throws Exception {
        when(tournamentService.createTournament(any(CreateTournamentRequest.class)))
                .thenThrow(new TournamentSaveException(new RuntimeException("database down")));
 
        mockMvc.perform(post("/tournaments").contentType(MediaType.APPLICATION_JSON)
                        .content(json("Name", "Venue", "2026-09-12T10:00:00-05:00")))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("TOURNAMENT_SAVE_FAILED"))
                .andExpect(jsonPath("$.tournamentId").doesNotExist())
                .andExpect(header().doesNotExist("Location"));
    }
 
    // --- get tournaments ---
 
    @Test
    void getTournamentsReturnsSavedTournaments() throws Exception {
        when(tournamentService.getTournaments()).thenReturn(List.of(
                TournamentResponse.from(tournament(2L, "Southern Region Open", "Dothan, AL", "2026-11-14T15:00:00Z")),
                TournamentResponse.from(tournament(1L, "Sunshine Classic", "Panama City, FL", "2026-09-12T15:00:00Z"))));
 
        mockMvc.perform(get("/tournaments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].tournamentId").value(2))
                .andExpect(jsonPath("$[0].name").value("Southern Region Open"))
                .andExpect(jsonPath("$[0].venue").value("Dothan, AL"))
                .andExpect(jsonPath("$[0].startTimestamp").value("2026-11-14T15:00:00Z"))
                .andExpect(jsonPath("$[1].name").value("Sunshine Classic"))
                .andExpect(jsonPath("$[0].rings").isEmpty())
                .andExpect(jsonPath("$[0].competitors").isEmpty());
    }
 
    @Test
    void getTournamentsReturnsAnEmptyListWhenThereAreNoTournaments() throws Exception {
        when(tournamentService.getTournaments()).thenReturn(List.of());
 
        mockMvc.perform(get("/tournaments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$").isEmpty());
    }
 
    @Test
    void getTournamentReturnsTheSelectedTournament() throws Exception {
        when(tournamentService.getTournament(7L))
                .thenReturn(TournamentResponse.from(tournament(7L, "Sunshine Classic", "Jinks Middle School", "2026-09-12T15:00:00Z")));
 
        mockMvc.perform(get("/tournaments/7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tournamentId").value(7))
                .andExpect(jsonPath("$.name").value("Sunshine Classic"))
                .andExpect(jsonPath("$.venue").value("Jinks Middle School"))
                .andExpect(jsonPath("$.startTimestamp").value("2026-09-12T15:00:00Z"));
    }
 
    @Test
    void getTournamentReturnsNotFoundForAnUnknownIdentifier() throws Exception {
        when(tournamentService.getTournament(404L)).thenThrow(new TournamentNotFoundException(404L));
 
        mockMvc.perform(get("/tournaments/404"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TOURNAMENT_NOT_FOUND"));
    }
 
    @Test
    void getTournamentRejectsAnIdentifierThatIsNotANumber() throws Exception {
        mockMvc.perform(get("/tournaments/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_ID"));
 
        verifyNoInteractions(tournamentService);
    }
 
    // ---- timestamp contract ----
 
    @ParameterizedTest
    @ValueSource(strings = {
            "2026-09-12T15:00:00Z",
            "2026-01-01T00:00:00Z",
            "2026-11-01T06:30:00Z",   // the hour after US daylight saving ends
            "2026-03-08T07:30:00Z"    // the hour after US daylight saving starts
    })
    void startTimestampIsReturnedAsTheSameInstantInUtc(String startUtc) throws Exception {
        when(tournamentService.getTournament(1L)).thenReturn(TournamentResponse.from(tournament(1L, "Name", "Venue", startUtc)));
 
        mockMvc.perform(get("/tournaments/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.startTimestamp").value(startUtc));
    }



    // --- patch tournament ---

    @Test
    void patchTournamentReturnsTheUpdatedTournament() throws Exception {
        when(tournamentService.patchTournament(eq(7L), any(PatchTournamentRequest.class)))
                .thenReturn(TournamentResponse.from(
                        tournament(7L, "Southern Region Open", "Dothan, AL", "2026-11-14T15:00:00Z")));

        mockMvc.perform(patch("/tournaments/7").contentType(MediaType.APPLICATION_JSON)
                        .content(json("Southern Region Open", "Dothan, AL", "2026-11-14T09:00:00-06:00")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tournamentId").value(7))
                .andExpect(jsonPath("$.name").value("Southern Region Open"))
                .andExpect(jsonPath("$.venue").value("Dothan, AL"))
                .andExpect(jsonPath("$.startTimestamp").value("2026-11-14T15:00:00Z"));
    }


    @Test
    void patchTournamentRejectsInvalidInput() throws Exception {
        when(tournamentService.patchTournament(eq(7L), any(PatchTournamentRequest.class)))
                .thenThrow(new TournamentValidationException(List.of(new FieldIssue("name", "name must not be blank"))));

        mockMvc.perform(patch("/tournaments/7").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "   "}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.fields[0].field").value("name"));

    }


    @Test
    void patchTournamentReturnsNotFound() throws Exception {
        when(tournamentService.patchTournament(eq(404L), any(PatchTournamentRequest.class)))
                .thenThrow(new TournamentNotFoundException(404L));

        mockMvc.perform(patch("/tournaments/404").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TOURNAMENT_NOT_FOUND"));

    }

    @Test
    void patchTournamentReturnsInvalidId() throws Exception {
        when(tournamentService.patchTournament(eq(404L), any(PatchTournamentRequest.class)))
                .thenThrow(new TournamentNotFoundException(404L));

        mockMvc.perform(patch("/tournaments/abc").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_ID"));
    }

    @Test
    void patchTournamentReturnsErrorOnFailedSave() throws Exception {
        when(tournamentService.patchTournament(eq(7L), any(PatchTournamentRequest.class)))
                .thenThrow(new TournamentSaveException(new RuntimeException("database down")));

        mockMvc.perform(patch("/tournaments/7").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("TOURNAMENT_SAVE_FAILED"));
    }


}
