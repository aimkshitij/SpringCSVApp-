package com.example.productimport;

import com.example.productimport.entity.Product;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProductImportAcceptanceIT extends ImportTestSupport {
    @Test
    void validImportCommitsEveryProduct() throws Exception {
        MvcResult result = uploadSample("valid-products.csv");
        assertAll(
                () -> assertEquals(200, result.getResponse().getStatus()),
                () -> assertEquals(4, body(result).get("importedRows").asInt()),
                () -> assertEquals(4, storedCount()));
    }

    @Test
    void invalidPriceRejectsEntireImportAndPreservesExistingProducts() throws Exception {
        storeExisting("P000");
        MvcResult result = uploadSample("mixed-valid-invalid.csv");
        assertAll(
                () -> assertEquals(400, result.getResponse().getStatus(), "Invalid imports must be rejected"),
                () -> assertEquals(1, storedCount(), "Rejected imports must not leave new rows"),
                () -> assertTrue(repository.existsBySku("P000")),
                () -> assertFalse(repository.existsBySku("P201")),
                () -> assertFalse(repository.existsBySku("P202")));
    }

    @Test
    void duplicateSkuInFileRejectsEntireImport() throws Exception {
        MvcResult result = uploadSample("duplicate-skus.csv");
        assertAll(
                () -> assertEquals(400, result.getResponse().getStatus()),
                () -> assertEquals(0, storedCount(), "No part of a duplicate-containing upload may remain"));
    }

    @Test
    void existingSkuRejectsImportWithoutChangingExistingProduct() throws Exception {
        Product original = storeExisting("P101");
        MvcResult result = uploadSample("existing-sku.csv");
        Product preserved = repository.findById(original.getId()).orElseThrow();
        assertAll(
                () -> assertEquals(400, result.getResponse().getStatus()),
                () -> assertEquals(1, storedCount()),
                () -> assertEquals("Original Product", preserved.getName()),
                () -> assertEquals(original.getCreatedAt(), preserved.getCreatedAt()),
                () -> assertEquals(0, new BigDecimal("75.00").compareTo(preserved.getPrice())));
    }

    @Test
    void persistenceFailureRollsBackEarlierInserts() throws Exception {
        storeExisting("P000");
        rejectReservedSkuInDatabase();
        MvcResult result = upload(storageFailureCsv());
        assertAll(
                () -> assertTrue(result.getResponse().getStatus() >= 500, "Storage failures must not report success"),
                () -> assertEquals(1, storedCount(), "Earlier inserts must be rolled back"),
                () -> assertTrue(repository.existsBySku("P000")),
                () -> assertFalse(repository.existsBySku("P601")));
    }

    @Test
    void nonNumericPriceRejectsEntireImport() throws Exception {
        MvcResult result = upload("sku,name,price\nP901,Mouse,10\nP902,Keyboard,invalid\n");
        assertAll(
                () -> assertEquals(400, result.getResponse().getStatus()),
                () -> assertEquals(0, storedCount()));
    }
}
