package com.example.productimport.dto;

public record ImportReport(String status, int totalRows, int importedRows, int skippedRows, String message) {
}
