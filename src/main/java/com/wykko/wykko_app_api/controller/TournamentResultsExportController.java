package com.wykko.wykko_app_api.controller;

import com.wykko.wykko_app_api.service.TournamentResultsExportService;
import com.wykko.wykko_app_api.service.TournamentResultsWorkbook;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class TournamentResultsExportController {
    private static final MediaType XLSX = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final TournamentResultsExportService exportService;

    @GetMapping("/tournaments/{tournamentId}/results/export")
    public ResponseEntity<byte[]> download(@PathVariable Long tournamentId) throws IOException {
        TournamentResultsExportService.ExportData data = exportService.load(tournamentId);
        byte[] workbook = TournamentResultsWorkbook.write(data);
        return ResponseEntity.ok()
                .contentType(XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION, data.attachment().toString())
                .cacheControl(CacheControl.noStore())
                .body(workbook);
    }
}
