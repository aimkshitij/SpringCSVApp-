package com.example.productimport;

import com.example.productimport.entity.Product;
import com.example.productimport.repository.ProductRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:producttest;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
        "spring.jpa.show-sql=false",
        "spring.h2.console.enabled=false"
})
@AutoConfigureMockMvc
abstract class ImportTestSupport {
    @Autowired
    protected MockMvc mvc;
    @Autowired
    protected ProductRepository repository;
    @Autowired
    protected JdbcTemplate jdbc;
    @Autowired
    protected ObjectMapper objectMapper;

    @BeforeEach
    void clearStore() {
        removeStorageConstraint();
        repository.deleteAllInBatch();
    }

    @AfterEach
    void removeStorageConstraint() {
        jdbc.execute("ALTER TABLE products DROP CONSTRAINT IF EXISTS reject_reserved_sku");
    }

    protected MvcResult uploadSample(String name) throws Exception {
        byte[] csv;
        try (var input = new ClassPathResource("sample-data/" + name).getInputStream()) {
            csv = input.readAllBytes();
        }
        return upload(csv);
    }

    protected MvcResult upload(String csv) throws Exception {
        return upload(csv.getBytes(StandardCharsets.UTF_8));
    }

    private MvcResult upload(byte[] csv) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "products.csv", "text/csv", csv);
        return mvc.perform(multipart("/api/products/import").file(file)).andReturn();
    }

    protected JsonNode body(MvcResult result) throws IOException {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    protected long storedCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM products", Long.class);
    }

    protected record StoredProduct(long id, String sku, String name, BigDecimal price, LocalDateTime createdAt) {
    }

    protected List<StoredProduct> catalogSnapshot() {
        return jdbc.query("SELECT id, sku, name, price, created_at FROM products ORDER BY id",
                (row, number) -> new StoredProduct(row.getLong("id"), row.getString("sku"),
                        row.getString("name"), row.getBigDecimal("price"),
                        row.getTimestamp("created_at").toLocalDateTime()));
    }

    protected void assertRejectedWithoutChanges(MvcResult result, int expectedStatus,
            List<StoredProduct> before) throws IOException {
        JsonNode error = body(result);
        List<StoredProduct> after = catalogSnapshot();
        assertAll(
                () -> assertEquals(expectedStatus, result.getResponse().getStatus()),
                () -> assertEquals(expectedStatus, error.path("status").asInt(-1)),
                () -> assertTrue(error.hasNonNull("timestamp")),
                () -> assertFalse(error.path("error").asText().isBlank()),
                () -> assertFalse(error.path("message").asText().isBlank()),
                () -> assertEquals(before, after, "Rejected imports must preserve every stored product field"));
    }

    protected Product storeExisting(String sku) {
        Product saved = repository.saveAndFlush(new Product(sku, "Original Product", new BigDecimal("75.00")));
        return repository.findById(saved.getId()).orElseThrow();
    }

    protected void rejectReservedSkuInDatabase() {
        jdbc.execute("ALTER TABLE products ADD CONSTRAINT reject_reserved_sku CHECK (sku <> 'DBFAIL')");
    }

    protected String storageFailureCsv() {
        return """
                sku,name,price
                P601,First Product,10
                DBFAIL,Second Product,20
                P602,Third Product,30
                """;
    }
}
