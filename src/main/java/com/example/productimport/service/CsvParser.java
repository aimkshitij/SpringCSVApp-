package com.example.productimport.service;

import com.example.productimport.dto.CsvProductRow;
import com.example.productimport.exception.CsvFormatException;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PushbackReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

@Component
public class CsvParser {
    private static final List<String> HEADERS = List.of("sku", "name", "price");
    private static final CSVFormat FORMAT = CSVFormat.RFC4180.builder()
            .setHeader().setSkipHeaderRecord(true).setIgnoreEmptyLines(true).setTrim(true).get();

    public List<CsvProductRow> parse(MultipartFile file) {
        if (file.isEmpty()) {
            throw new CsvFormatException("CSV file must not be empty");
        }
        try (PushbackReader reader = new PushbackReader(
                new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8), 1)) {
            int first = reader.read();
            if (first != -1 && first != '\uFEFF') {
                reader.unread(first);
            }
            try (CSVParser parser = FORMAT.parse(reader)) {
                if (!parser.getHeaderNames().equals(HEADERS)) {
                    throw new CsvFormatException("CSV header must be sku,name,price in that order");
                }
                List<CsvProductRow> rows = new ArrayList<>();
                for (CSVRecord record : parser.getRecords()) {
                    if (record.size() != HEADERS.size()) {
                        throw new CsvFormatException("CSV row " + (record.getRecordNumber() + 1)
                                + " must contain exactly three columns");
                    }
                    rows.add(new CsvProductRow(record.getRecordNumber() + 1,
                            record.get("sku"), record.get("name"), record.get("price")));
                }
                if (rows.isEmpty()) {
                    throw new CsvFormatException("CSV file must contain at least one product row");
                }
                return List.copyOf(rows);
            }
        } catch (IOException | UncheckedIOException | IllegalArgumentException exception) {
            throw new CsvFormatException("CSV could not be read; check its encoding, quoting, and columns");
        }
    }
}
