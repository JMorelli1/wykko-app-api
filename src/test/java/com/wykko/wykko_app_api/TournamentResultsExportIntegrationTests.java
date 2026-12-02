package com.wykko.wykko_app_api;

import static org.assertj.core.api.Assertions.assertThat;

import com.wykko.wykko_app_api.model.enums.AccountRole;
import com.wykko.wykko_app_api.support.SessionHttpTestSupport;
import java.io.ByteArrayInputStream;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ContentDisposition;

class TournamentResultsExportIntegrationTests extends SessionHttpTestSupport {
    private final List<Long> tournamentIds = new ArrayList<>();

    @AfterEach
    void removeFixtures() {
        for (long id : tournamentIds) {
            jdbc.update("delete from event_entries where event_id in (select id from events where tournament_id = ?)", id);
            jdbc.update("delete from events where tournament_id = ?", id);
            jdbc.update("delete from rings where tournament_id = ?", id);
            jdbc.update("delete from competitors where tournament_id = ?", id);
            jdbc.update("delete from tournaments where id = ?", id);
        }
    }

    @Test
    void downloadsTheClosedTournamentRosterAndPublishedStandings() throws Exception {
        var admin = signIn(AccountRole.ADMIN);
        var scorekeeper = account(AccountRole.SCOREKEEPER);
        var assignedBrowser = browser();
        assertThat(assignedBrowser.login(scorekeeper.getEmail(), PASSWORD, assignedBrowser.csrf()).statusCode())
                .isEqualTo(200);

        long tournament = tournament("=1+1", "ACTIVE");
        long renamed = competitor(tournament, "Original", "Zulu");
        long tied = competitor(tournament, "Mary", "Adams");
        long unplaced = competitor(tournament, "Sam", "Lewis");
        long rosterOnly = competitor(tournament, "Fran", "Young");
        long firstEvent = event(tournament, "Forms", scorekeeper.getId());
        long secondEvent = event(tournament, "Weapons", scorekeeper.getId());
        result(firstEvent, unplaced, "Sam", "Lewis", 4, null);
        result(firstEvent, renamed, "Original", "Zulu", 26, 1);
        result(firstEvent, tied, "Mary", "Adams", 26, 1);
        result(secondEvent, tied, "Mary", "Adams", 30, 1);
        jdbc.update("update competitors set first_name = 'Current' where id = ?", renamed);
        long other = tournament("Other tournament", "CLOSED");
        long outside = competitor(other, "Outside", "Tournament");
        result(event(other, "Other event", scorekeeper.getId()), outside, "Outside", "Tournament", 30, 1);

        String path = exportPath(tournament);
        assertError(admin.get(path), 409, "TOURNAMENT_NOT_CLOSED");
        assertThat(admin.send("POST", "/tournaments/" + tournament + "/close", null, null, admin.csrf()).statusCode())
                .isEqualTo(200);
        assertError(assignedBrowser.get(path), 403, "FORBIDDEN");
        var response = admin.getBytes(path);
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type"))
                .contains("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        var disposition = ContentDisposition.parse(response.headers().firstValue("Content-Disposition").orElseThrow());
        assertThat(disposition.isAttachment()).isTrue();
        assertThat(disposition.getFilename()).isEqualTo("=1+1-2026-09-12-results.xlsx");
        assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");

        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(response.body()))) {
            assertSheetNames(workbook);
            var overview = workbook.getSheet("Overview");
            assertThat(rowValues(overview.getRow(0))).containsExactly("Tournament Name", "=1+1");
            assertThat(rowValues(overview.getRow(1))).containsExactly("Venue", "Community Center");
            assertThat(rowValues(overview.getRow(2))).containsExactly("Start Time (UTC)", "2026-09-12T15:00:00Z");
            assertThat(rowValues(overview.getRow(3))).containsExactly("Status", "CLOSED");
            assertThat(rowValues(overview.getRow(4))).containsExactly("Registered Competitors", 4.0);
            assertThat(rowValues(overview.getRow(5))).containsExactly("Events", 2.0);
            assertThat(rowValues(overview.getRow(6))).containsExactly("Posted Results", 4.0);

            var roster = workbook.getSheet("Competitors");
            assertThat(rowValues(roster.getRow(0))).containsExactly("Registration ID", "First Name", "Last Name");
            assertThat(roster.getLastRowNum()).isEqualTo(4);
            assertThat(rowValues(roster.getRow(1))).containsExactly(Long.toString(tied), "Mary", "Adams");
            assertThat(rowValues(roster.getRow(2))).containsExactly(Long.toString(unplaced), "Sam", "Lewis");
            assertThat(rowValues(roster.getRow(3))).containsExactly(Long.toString(rosterOnly), "Fran", "Young");
            assertThat(rowValues(roster.getRow(4))).containsExactly(Long.toString(renamed), "Current", "Zulu");
            assertThat(roster.getPaneInformation().isFreezePane()).isTrue();
            assertThat(roster.getCTWorksheet().getAutoFilter().getRef()).isEqualTo("A1:C5");

            var events = workbook.getSheet("Events");
            assertThat(rowValues(events.getRow(0))).containsExactly("Event ID", "Event Name", "Ring",
                    "Judge Count", "Registration ID", "First Name", "Last Name", "Place", "Placement Points", "Average");
            assertThat(events.getLastRowNum()).isEqualTo(4);
            assertThat(rowValues(events.getRow(1))).containsExactly(Long.toString(firstEvent), "Forms", "Ring 1", 3.0,
                    Long.toString(renamed), "Original", "Zulu", 1.0, 26.0, 8.666667);
            assertThat(rowValues(events.getRow(2))).containsExactly(Long.toString(firstEvent), "Forms", "Ring 1", 3.0,
                    Long.toString(tied), "Mary", "Adams", 1.0, 26.0, 8.666667);
            assertThat(events.getRow(3).getCell(7).getCellType()).isEqualTo(CellType.BLANK);
            assertThat(rowValues(events.getRow(3))).containsExactly(Long.toString(firstEvent), "Forms", "Ring 1", 3.0,
                    Long.toString(unplaced), "Sam", "Lewis", null, 4.0, 1.333333);
            assertThat(rowValues(events.getRow(4))).containsExactly(Long.toString(secondEvent), "Weapons", "Ring 1", 3.0,
                    Long.toString(tied), "Mary", "Adams", 1.0, 30.0, 10.0);
            assertThat(events.getPaneInformation().isFreezePane()).isTrue();
            assertThat(events.getCTWorksheet().getAutoFilter().getRef()).isEqualTo("A1:J5");
        }
    }

    @Test
    void downloadsAllThreeTabsForAnEmptyClosedTournament() throws Exception {
        String name = "Copa Élite / Finals " + "界".repeat(100);
        long tournament = tournament(name, "CLOSED");
        var response = signIn(AccountRole.ADMIN).getBytes(exportPath(tournament));
        assertThat(response.statusCode()).isEqualTo(200);
        var attachment = ContentDisposition.parse(response.headers().firstValue("Content-Disposition").orElseThrow());
        assertThat(attachment.getFilename())
                .isEqualTo("Copa Élite _ Finals " + "界".repeat(70) + "-2026-09-12-results.xlsx");
        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(response.body()))) {
            assertSheetNames(workbook);
            var overview = workbook.getSheet("Overview");
            assertThat(rowValues(overview.getRow(4))).containsExactly("Registered Competitors", 0.0);
            assertThat(rowValues(overview.getRow(5))).containsExactly("Events", 0.0);
            assertThat(rowValues(overview.getRow(6))).containsExactly("Posted Results", 0.0);
            assertThat(workbook.getSheet("Competitors").getPhysicalNumberOfRows()).isEqualTo(1);
            assertThat(workbook.getSheet("Events").getPhysicalNumberOfRows()).isEqualTo(1);
        }
    }

    @Test
    void returnsJsonErrorsForSignedOutUnknownAndSetupRequests() throws Exception {
        long tournament = tournament("Setup", "SETUP");
        var admin = signIn(AccountRole.ADMIN);
        assertError(browser().get(exportPath(tournament)), 401, "UNAUTHENTICATED");
        assertError(admin.get(exportPath(Long.MAX_VALUE)), 404, "TOURNAMENT_NOT_FOUND");
        assertError(admin.get(exportPath(tournament)), 409, "TOURNAMENT_NOT_CLOSED");
    }

    private Browser signIn(AccountRole role) throws Exception {
        var user = account(role);
        var browser = browser();
        assertThat(browser.login(user.getEmail(), PASSWORD, browser.csrf()).statusCode()).isEqualTo(200);
        return browser;
    }

    private void assertError(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).isEqualTo(status);
        assertThat(response.headers().firstValue("Content-Disposition")).isEmpty();
        assertThat(node(response).path("code").asString()).isEqualTo(code);
    }

    private static String exportPath(long id) {
        return "/tournaments/" + id + "/results/export";
    }

    private static void assertSheetNames(XSSFWorkbook workbook) {
        assertThat(workbook.getNumberOfSheets()).isEqualTo(3);
        assertThat(List.of(workbook.getSheetName(0), workbook.getSheetName(1), workbook.getSheetName(2)))
                .containsExactly("Overview", "Competitors", "Events");
    }

    private static List<Object> rowValues(Row row) {
        List<Object> values = new ArrayList<>();
        for (var cell : row) {
            values.add(switch (cell.getCellType()) {
                case STRING -> cell.getStringCellValue();
                case NUMERIC -> cell.getNumericCellValue();
                case BLANK -> null;
                default -> throw new AssertionError("Unexpected cell type " + cell.getCellType());
            });
        }
        return values;
    }

    private long tournament(String name, String status) {
        long id = jdbc.queryForObject("""
                insert into tournaments (name, venue, start_timestamp, status)
                values (?, 'Community Center', '2026-09-12T15:00:00Z', ?) returning id
                """, Long.class, name, status);
        tournamentIds.add(id);
        return id;
    }

    private long competitor(long tournament, String firstName, String lastName) {
        return jdbc.queryForObject("""
                insert into competitors (tournament_id, first_name, last_name) values (?, ?, ?) returning id
                """, Long.class, tournament, firstName, lastName);
    }

    private long event(long tournament, String name, long scorekeeper) {
        long ring = jdbc.queryForObject("""
                insert into rings (tournament_id, name) values (?, 'Ring 1') returning id
                """, Long.class, tournament);
        return jdbc.queryForObject("""
                insert into events (tournament_id, name, status, result_state, ring_id, scorekeeper_id)
                values (?, ?, 'FINISHED', 'PUBLISHED', ?, ?) returning id
                """, Long.class, tournament, name, ring, scorekeeper);
    }

    private void result(long event, long registration, String firstName, String lastName, int points, Integer place) {
        long entry = jdbc.queryForObject("""
                insert into event_entries (event_id, registration_id) values (?, ?) returning id
                """, Long.class, event, registration);
        jdbc.update("""
                insert into event_results (event_id, event_entry_id, competitor_first_name, competitor_last_name,
                    judge_count_at_calculation, total_placement_points, final_rank)
                values (?, ?, ?, ?, 3, ?, ?)
                """, event, entry, firstName, lastName, points, place);
    }
}
