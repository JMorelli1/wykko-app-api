package com.wykko.wykko_app_api.service;

import com.wykko.wykko_app_api.service.TournamentResultsExportService.ExportData;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

public final class TournamentResultsWorkbook {
    private TournamentResultsWorkbook() {}

    public static byte[] write(ExportData data) throws IOException {
        try (var workbook = new XSSFWorkbook(); var output = new ByteArrayOutputStream()) {
            writeOverview(workbook.createSheet("Overview"), data);
            var font = workbook.createFont();
            font.setBold(true);
            var headerStyle = workbook.createCellStyle();
            headerStyle.setFont(font);
            writeCompetitors(workbook.createSheet("Competitors"), data, headerStyle);
            writeEvents(workbook.createSheet("Events"), data, headerStyle);
            workbook.write(output);
            return output.toByteArray();
        }
    }

    private static void writeOverview(Sheet sheet, ExportData data) {
        long resultCount = data.events().stream().mapToLong(event -> event.standings().size()).sum();
        writeRow(sheet.createRow(0), "Tournament Name", data.name());
        writeRow(sheet.createRow(1), "Venue", data.venue());
        writeRow(sheet.createRow(2), "Start Time (UTC)", data.startTimestamp().toString());
        writeRow(sheet.createRow(3), "Status", data.status().name());
        writeRow(sheet.createRow(4), "Registered Competitors", data.competitors().size());
        writeRow(sheet.createRow(5), "Events", data.events().size());
        writeRow(sheet.createRow(6), "Posted Results", resultCount);
        sheet.setColumnWidth(0, 24 * 256);
        sheet.setColumnWidth(1, 48 * 256);
    }

    private static void writeCompetitors(Sheet sheet, ExportData data, CellStyle headerStyle) {
        writeRow(sheet.createRow(0), "Registration ID", "First Name", "Last Name");
        int rowIndex = 1;
        for (var competitor : data.competitors()) {
            writeRow(sheet.createRow(rowIndex++), competitor.registrationId().toString(),
                    competitor.firstName(), competitor.lastName());
        }
        formatTable(sheet, headerStyle, 24, 28, 28);
    }

    private static void writeEvents(Sheet sheet, ExportData data, CellStyle headerStyle) {
        writeRow(sheet.createRow(0), "Event ID", "Event Name", "Ring", "Judge Count", "Registration ID",
                "First Name", "Last Name", "Place", "Placement Points", "Average");
        int rowIndex = 1;
        for (var event : data.events()) {
            for (var standing : event.standings()) {
                writeRow(sheet.createRow(rowIndex++), event.eventId().toString(), event.name(), event.ring(),
                        event.judgeCount(), standing.registrationId().toString(), standing.firstName(),
                        standing.lastName(), standing.place(), standing.placementTotal(), standing.average());
            }
        }
        formatTable(sheet, headerStyle, 24, 32, 24, 16, 24, 28, 28, 10, 20, 16);
    }

    private static void formatTable(Sheet sheet, CellStyle headerStyle, int... widths) {
        for (int column = 0; column < widths.length; column++) {
            sheet.setColumnWidth(column, widths[column] * 256);
            sheet.getRow(0).getCell(column).setCellStyle(headerStyle);
        }
        sheet.createFreezePane(0, 1);
        sheet.setAutoFilter(new CellRangeAddress(0, sheet.getLastRowNum(), 0, widths.length - 1));
    }

    private static void writeRow(Row row, Object... values) {
        for (int column = 0; column < values.length; column++) {
            var cell = row.createCell(column);
            if (values[column] instanceof Number number) {
                cell.setCellValue(number.doubleValue());
            } else if (values[column] instanceof String value) {
                cell.setCellValue(value);
            }
        }
    }
}
