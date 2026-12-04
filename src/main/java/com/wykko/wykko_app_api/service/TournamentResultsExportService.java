package com.wykko.wykko_app_api.service;

import static java.nio.charset.StandardCharsets.UTF_8;

import com.wykko.wykko_app_api.annotation.TournamentRequired;
import com.wykko.wykko_app_api.exception.TournamentConflictException;
import com.wykko.wykko_app_api.model.dto.CalculationResponse;
import com.wykko.wykko_app_api.model.dto.CompetitorResponse;
import com.wykko.wykko_app_api.model.entity.EventResult;
import com.wykko.wykko_app_api.model.entity.Tournament;
import com.wykko.wykko_app_api.model.enums.TournamentStatus;
import com.wykko.wykko_app_api.repository.CompetitorRepository;
import com.wykko.wykko_app_api.repository.EventRepository;
import com.wykko.wykko_app_api.repository.EventResultRepository;
import com.wykko.wykko_app_api.repository.TournamentRepository;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class TournamentResultsExportService {
    private static final int MAX_FILENAME_BYTES = 255;

    private final TournamentRepository tournaments;
    private final CompetitorRepository competitors;
    private final EventRepository events;
    private final EventResultRepository results;

    @TournamentRequired(readOnly = true)
    public ExportData load(Long tournamentId) {
        var tournament = tournaments.getReferenceById(tournamentId);
        if (tournament.getStatus() != TournamentStatus.CLOSED) {
            throw new TournamentConflictException("TOURNAMENT_NOT_CLOSED",
                    "Close the tournament before exporting results.");
        }

        var roster = competitors.findAllByTournamentIdOrderByLastNameAscFirstNameAscIdAsc(tournamentId)
                .stream().map(CompetitorResponse::from).toList();
        var resultsByEvent = results.findPublishedByTournamentId(tournamentId).stream()
                .collect(Collectors.groupingBy(EventResult::getEventId));
        var eventResults = events.findAllWithRingByTournamentIdOrderByIdAsc(tournamentId).stream()
                .map(event -> {
                    var rows = resultsByEvent.get(event.getId());
                    var results = rows == null ? null : CalculationResponse.from(rows);
                    return new EventResults(event.getId(), event.getName(),
                            event.getRing() == null ? null : event.getRing().getName(),
                            results == null ? event.getJudgeCount() : results.judgeCount(),
                            results == null ? List.of() : results.standings());
                })
                .toList();
        return new ExportData(tournament.getName(), tournament.getVenue(), tournament.getStartTimestamp(),
                tournament.getStatus(), roster, eventResults, attachment(tournament));
    }

    private static ContentDisposition attachment(Tournament tournament) {
        var date = tournament.getStartTimestamp().atOffset(ZoneOffset.UTC).toLocalDate();
        String suffix = "-" + date + "-results.xlsx";
        // Replace invalid filename characters with underscores and truncate to fit within the maximum filename length
        String name = tournament.getName().replaceAll("[\\p{Cc}\\\\/:*?\"<>|]", "_");
        int maxNameBytes = MAX_FILENAME_BYTES - suffix.length();
        while (name.getBytes(UTF_8).length > maxNameBytes) {
            name = name.substring(0, name.offsetByCodePoints(name.length(), -1));
        }
        return ContentDisposition.attachment().filename(name + suffix, UTF_8).build();
    }

    public record ExportData(String name, String venue, Instant startTimestamp, TournamentStatus status,
            List<CompetitorResponse> competitors, List<EventResults> events, ContentDisposition attachment) {}

    public record EventResults(Long eventId, String name, String ring, int judgeCount,
            List<CalculationResponse.Standing> standings) {}
}
