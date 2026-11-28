package com.example.productimport.dto;

public record CsvProductRow(long rowNumber, String sku, String name, String price) {
}
