# Product Import Service

A Spring Boot API for importing product catalogs from CSV files and retrieving stored products. Products are stored in an embedded H2 database. No separate database server, Docker, or external services are required.

## Requirements

- Java 21 JDK
- Maven 3.6.3 or later
- Optional: IntelliJ IDEA and Postman

The project uses Spring Boot 3.5.16, Spring Web, Spring Data JPA, Spring Validation, H2, Apache Commons CSV 1.14.1, and JUnit 5. The Spring Boot parent manages compatible versions except for the explicitly pinned CSV library. See the [Spring Boot requirements](https://docs.spring.io/spring-boot/3.5/system-requirements.html) and [Commons CSV release history](https://commons.apache.org/proper/commons-csv/changes.html).

Make sure `java -version` and `mvn -version` both select Java 21. Maven downloads dependencies on the first build.

## Run

Clone the repository:

```bash
git clone https://github.com/aimkshitij/SpringCSVApp-.git
cd SpringCSVApp-
```

Run these commands from the directory containing `pom.xml`:

```bash
mvn clean verify
mvn spring-boot:run
```

The server listens at `http://localhost:8081`. Stop it with Ctrl+C. The database starts empty, and stopping the application discards its contents. Restarting gives a clean database for another sequence of imports.

Alternatively:

```bash
java -jar target/product-import-service-1.0.0.jar
```

Change the port if needed:

```bash
mvn spring-boot:run -Dspring-boot.run.arguments="--server.port=8082"
```

## API

| Method | Endpoint | Description |
| --- | --- | --- |
| POST | `/api/products/import` | Upload a CSV file using multipart field `file` |
| GET | `/api/products` | Retrieve products ordered by ID |
| GET | `/api/products/{id}` | Retrieve one product by its numeric ID |
| GET | `/api/products/sku/{sku}` | Retrieve one product by SKU |

Upload a file:

```bash
curl -i -F 'file=@sample-data/valid-products.csv' \
  http://localhost:8081/api/products/import
```

Example response for a successful four-product import into an empty database:

```json
{
  "status": "COMPLETED",
  "totalRows": 4,
  "importedRows": 4,
  "skippedRows": 0,
  "message": "Import processed"
}
```

Inspect the stored records separately:

```bash
curl http://localhost:8081/api/products
curl http://localhost:8081/api/products/sku/P101
```

Example product:

```json
{
  "id": 1,
  "sku": "P101",
  "name": "Keyboard",
  "price": 1200.00,
  "createdAt": "2026-11-28T10:30:00"
}
```

The server generates IDs and creation timestamps. GET returns `404` for missing records. Invalid CSV structure, empty files, missing file parts, and invalid numeric IDs return `400`. Uploads larger than the configured limit return `413`. Errors use JSON fields `timestamp`, `status`, `error`, and `message`.

## CSV format

Files must use UTF-8 and contain this exact header order:

```csv
sku,name,price
P101,Keyboard,1200
P102,Mouse,500
```

- SKU: 1–32 characters; starts with an uppercase letter or digit, followed by uppercase letters, digits, underscores, or hyphens.
- Name: required, nonblank, at most 120 characters.
- Price: a decimal number greater than zero, at most 10 integer digits and 2 fractional digits.
- Quoted values, commas within quoted names, UTF-8 byte order marks, and blank lines are supported.
- Upload limit: 1 MB per file and 2 MB per multipart request.

Files in `sample-data/`:

| File | Contents |
| --- | --- |
| `valid-products.csv` | Four valid products with SKUs P101–P104 |
| `mixed-valid-invalid.csv` | Two valid products, a negative-price product, then another valid product |
| `duplicate-skus.csv` | Two rows sharing SKU P301, followed by P302 |
| `existing-sku.csv` | New rows P401 and P402 surrounding P101; import the valid file first |

## Import policy

An accepted file must contain valid product data and unique SKUs. An SKU already stored in the catalog must be rejected rather than overwritten or silently skipped. A rejected import must leave the catalog unchanged, including any products that existed before the request. A persistence failure must not leave part of the import stored. The acceptance suite checks these requirements against H2. The complete import executes in one transaction. Validation failures propagate as `400` responses; unexpected persistence failures return `500`. Duplicate rows are rejected, so `skippedRows` remains zero. Database-generated identifiers can have gaps after rollback; atomicity applies to stored products, not sequence continuity.

## Database inspection

Open `http://localhost:8081/h2-console` while the application is running:

```text
Driver Class: org.h2.Driver
JDBC URL: jdbc:h2:mem:productdb;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE
User Name: sa
Password: (leave empty)
```

Select the generic H2 embedded connection if prompted. The console connects to the application process's in-memory database; a separate database process will not see these records.

Useful queries:

```sql
SELECT id, sku, name, price, created_at FROM products ORDER BY id;
SELECT COUNT(*) AS product_count FROM products;
```

The H2 console is restricted to local access. SQL statements are also written to the application log. The console and SQL logging are development settings.

## Automated checks

```bash
mvn test
mvn clean verify
```

These run regression tests through HTTP controllers and real H2 persistence. Tests use a separate `producttest` database and clean it between cases. The suite covers valid imports, CSV parsing, invalid products at different row positions, both duplicate scenarios, retrieval, real database failures, and a successful retry after rejection. Rejected requests are checked against a complete JDBC snapshot of product IDs, SKUs, names, prices, and creation timestamps.

Run the additional import-policy checks with:

```bash
mvn -Pacceptance verify
```

The `acceptance` profile uses Maven Failsafe to execute `ProductImportAcceptanceIT` in addition to the regular suite. Its assertions cover rejection status codes, preservation of existing products, and absence of partial writes. The suites document the required import policy and existing behavior. This revision has failing policy checks; a completed correction must pass both suites. Investigate failures against both the response and stored database state, and update historical expectations that conflict with the policy.

Both suites inspect database state after the request finishes. Test methods do not wrap imports in a test-managed transaction. Storage-failure tests temporarily add an H2 check constraint to reject one otherwise-valid SKU; that constraint is removed after each test.

Reports are written to `target/surefire-reports/` and `target/failsafe-reports/` respectively. No tests are disabled.

## Postman

1. Start the application with an empty database.
2. Import `postman/product-import.postman_collection.json`.
3. Set Postman's working directory to this project directory so relative paths under `sample-data/` resolve. Alternatively, select each file manually in the request's **Body → form-data → file** field.
4. Keep the collection variable `baseUrl` at `http://localhost:8081`, or change it to match your server.
5. Run the requests in order and inspect both the import response and the following product retrieval response.

The collection expects `400` for invalid and duplicate-containing imports, and compares the full catalog with the snapshot captured after the valid import.

Let Postman set the multipart `Content-Type` and boundary automatically. For the web client, use the Desktop Agent to access localhost. Restart the application before repeating the full collection to reset the data.

## Structure

```text
pom.xml
src/main/java/com/example/productimport/
  ProductImportApplication.java
  controller/     Multipart upload and product HTTP endpoints
  service/        CSV parsing, product validation, import operations
  entity/         JPA product entity
  repository/     Spring Data product repository
  dto/            Import rows, input values, reports, and responses
  exception/      Application exceptions and JSON error responses
src/main/resources/application.properties
src/test/java/com/example/productimport/
  ImportTestSupport.java
  ProductImportServiceTests.java
  ProductImportAcceptanceIT.java
sample-data/
postman/product-import.postman_collection.json
```

## License

Licensed under the [MIT License](LICENSE).
