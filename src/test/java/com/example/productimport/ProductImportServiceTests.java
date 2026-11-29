package com.example.productimport;

import com.example.productimport.entity.Product;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ProductImportServiceTests extends ImportTestSupport {
    @Test
    void importsAllValidProducts() throws Exception {
        MvcResult result = uploadSample("valid-products.csv");
        assertAll(
                () -> assertEquals(200, result.getResponse().getStatus()),
                () -> assertEquals("COMPLETED", body(result).get("status").asText()),
                () -> assertEquals(4, body(result).get("totalRows").asInt()),
                () -> assertEquals(4, body(result).get("importedRows").asInt()),
                () -> assertEquals(0, body(result).get("skippedRows").asInt()),
                () -> assertEquals(4, storedCount()));
        mvc.perform(get("/api/products")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].sku").value("P101"));
    }

    @Test
    void mixedImportStoresRowsBeforeInvalidPrice() throws Exception {
        Product existing = storeExisting("P000");
        MvcResult result = uploadSample("mixed-valid-invalid.csv");
        assertAll(
                () -> assertEquals(200, result.getResponse().getStatus()),
                () -> assertEquals("COMPLETED", body(result).get("status").asText()),
                () -> assertEquals(4, body(result).get("totalRows").asInt()),
                () -> assertEquals(2, body(result).get("importedRows").asInt()),
                () -> assertEquals(3, storedCount()),
                () -> assertTrue(repository.existsBySku("P201")),
                () -> assertTrue(repository.existsBySku("P202")),
                () -> assertFalse(repository.existsBySku("P203")),
                () -> assertFalse(repository.existsBySku("P204")),
                () -> assertEquals("Original Product", repository.findById(existing.getId()).orElseThrow().getName()));
    }

    @Test
    void repeatedSkuRejectsEveryRowInFile() throws Exception {
        List<StoredProduct> before = catalogSnapshot();
        MvcResult result = uploadSample("duplicate-skus.csv");
        assertRejectedWithoutChanges(result, 400, before);
        assertAll(
                () -> assertFalse(repository.existsBySku("P301")),
                () -> assertFalse(repository.existsBySku("P302")));
    }

    @Test
    void existingSkuRejectsFileAndPreservesOriginalValues() throws Exception {
        Product existing = storeExisting("P101");
        List<StoredProduct> before = catalogSnapshot();
        MvcResult result = uploadSample("existing-sku.csv");
        assertRejectedWithoutChanges(result, 400, before);
        Product preserved = repository.findById(existing.getId()).orElseThrow();
        assertAll(
                () -> assertFalse(repository.existsBySku("P401")),
                () -> assertFalse(repository.existsBySku("P402")),
                () -> assertEquals("Original Product", preserved.getName()),
                () -> assertEquals(existing.getCreatedAt(), preserved.getCreatedAt()),
                () -> assertEquals(0, new BigDecimal("75.00").compareTo(preserved.getPrice())));
    }

    @Test
    void storageFailureRollsBackEarlierInsertAndPreservesCatalog() throws Exception {
        storeExisting("P000");
        List<StoredProduct> before = catalogSnapshot();
        rejectReservedSkuInDatabase();
        MvcResult result = upload(storageFailureCsv());
        assertRejectedWithoutChanges(result, 500, before);
        assertAll(
                () -> assertFalse(repository.existsBySku("P601")),
                () -> assertFalse(repository.existsBySku("DBFAIL")),
                () -> assertFalse(repository.existsBySku("P602")),
                () -> assertTrue(repository.existsBySku("P000")));
    }

    @Test
    void quotedNamesAndUtf8AreStored() throws Exception {
        MvcResult result = upload("sku,name,price\nP701,\"Café Keyboard, Compact\",19.95\n");
        assertEquals(200, result.getResponse().getStatus());
        assertEquals("Café Keyboard, Compact", repository.findBySku("P701").orElseThrow().getName());
    }

    @Test
    void acceptsUtf8ByteOrderMark() throws Exception {
        MvcResult result = upload("\uFEFFsku,name,price\nP702,Mouse,10\n");
        assertEquals(200, result.getResponse().getStatus());
        assertEquals(1, storedCount());
    }

    @ParameterizedTest
    @MethodSource("invalidProducts")
    void invalidFirstProductReturnsBadRequestWithoutWrites(String row) throws Exception {
        List<StoredProduct> before = catalogSnapshot();
        MvcResult result = upload("sku,name,price\n" + row + "\n");
        assertRejectedWithoutChanges(result, 400, before);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2})
    void invalidPriceAtAnyPositionPreservesEntireCatalog(int invalidIndex) throws Exception {
        storeExisting("P000");
        List<StoredProduct> before = catalogSnapshot();
        List<String> rows = new ArrayList<>(List.of(
                "P910,First Product,10", "P911,Second Product,20", "P912,Third Product,30"));
        rows.set(invalidIndex, "P91" + invalidIndex + ",Invalid Product,-1");
        MvcResult result = upload("sku,name,price\n" + String.join("\n", rows) + "\n");
        assertRejectedWithoutChanges(result, 400, before);
    }

    @Test
    void correctedFileCanBeImportedAfterPreviousRejection() throws Exception {
        storeExisting("P000");
        List<StoredProduct> before = catalogSnapshot();
        assertRejectedWithoutChanges(uploadSample("mixed-valid-invalid.csv"), 400, before);

        MvcResult result = upload("""
                sku,name,price
                P201,Keyboard,1200
                P202,Mouse,500
                P203,Monitor,200
                P204,Webcam,900
                """);

        assertAll(
                () -> assertEquals(200, result.getResponse().getStatus()),
                () -> assertEquals("COMPLETED", body(result).get("status").asText()),
                () -> assertEquals(4, body(result).get("importedRows").asInt()),
                () -> assertEquals(5, storedCount()),
                () -> assertTrue(catalogSnapshot().containsAll(before)));
    }

    @ParameterizedTest
    @MethodSource("invalidCsv")
    void rejectsUnreadableCsvWithoutWrites(String csv) throws Exception {
        assertJsonError(upload(csv), 400);
        assertEquals(0, storedCount());
    }

    @Test
    void missingFileReturnsBadRequest() throws Exception {
        assertJsonError(mvc.perform(multipart("/api/products/import")).andReturn(), 400);
    }

    @Test
    void wrongContentTypeReturnsUnsupportedMediaType() throws Exception {
        assertJsonError(mvc.perform(post("/api/products/import")
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andReturn(), 415);
    }

    @Test
    void retrievesProductByIdAndSku() throws Exception {
        Product product = storeExisting("P801");
        mvc.perform(get("/api/products/" + product.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.sku").value("P801"))
                .andExpect(jsonPath("$.price").value(75.00))
                .andExpect(jsonPath("$.createdAt").isString());
        mvc.perform(get("/api/products/sku/P801")).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(product.getId()));
    }

    @Test
    void missingProductsReturnNotFound() throws Exception {
        assertJsonError(mvc.perform(get("/api/products/9223372036854775807")).andReturn(), 404);
        assertJsonError(mvc.perform(get("/api/products/sku/UNKNOWN")).andReturn(), 404);
    }

    @Test
    void malformedIdentifierReturnsBadRequest() throws Exception {
        assertJsonError(mvc.perform(get("/api/products/not-an-id")).andReturn(), 400);
    }

    private void assertJsonError(MvcResult result, int expectedStatus) throws Exception {
        assertAll(
                () -> assertEquals(expectedStatus, result.getResponse().getStatus()),
                () -> assertEquals(expectedStatus, body(result).get("status").asInt()),
                () -> assertTrue(body(result).hasNonNull("timestamp")),
                () -> assertTrue(body(result).hasNonNull("error")),
                () -> assertFalse(body(result).get("message").asText().isBlank()));
    }

    static Stream<String> invalidProducts() {
        return Stream.of(
                ",Keyboard,10",
                "P901,,10",
                "P901,Keyboard,-1",
                "P901,Keyboard,0",
                "P901,Keyboard,not-a-number",
                "P901,Keyboard,1.234",
                "P901," + "x".repeat(121) + ",10",
                "lowercase,Keyboard,10");
    }

    static Stream<String> invalidCsv() {
        return Stream.of("", "sku,name,price\n", "name,sku,price\nMouse,P901,10\n",
                "sku,name,price\nP901,Mouse\n", "sku,name,price\nP901,\"unfinished,10\n");
    }
}
