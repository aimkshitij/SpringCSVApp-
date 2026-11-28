package com.example.productimport.service;

import com.example.productimport.dto.CsvProductRow;
import com.example.productimport.dto.ImportReport;
import com.example.productimport.dto.ProductInput;
import com.example.productimport.entity.Product;
import com.example.productimport.exception.ProductNotFoundException;
import com.example.productimport.exception.ProductValidationException;
import com.example.productimport.repository.ProductRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class ProductService {
    private static final Logger log = LoggerFactory.getLogger(ProductService.class);
    private final ProductRepository repository;
    private final CsvParser parser;
    private final ProductValidator validator;

    public ProductService(ProductRepository repository, CsvParser parser, ProductValidator validator) {
        this.repository = repository;
        this.parser = parser;
        this.validator = validator;
    }

    public ImportReport importProducts(MultipartFile file) {
        List<CsvProductRow> rows = parser.parse(file);
        Set<String> seenSkus = new HashSet<>();
        int importedRows = 0;
        int skippedRows = 0;
        for (CsvProductRow row : rows) {
            try {
                ProductInput input = validator.validate(row);
                if (!seenSkus.add(input.sku())) {
                    throw new ProductValidationException("Row " + row.rowNumber() + ": duplicate SKU " + input.sku());
                }
                if (repository.existsBySku(input.sku())) {
                    skippedRows++;
                    continue;
                }
                repository.saveAndFlush(new Product(input.sku(), input.name(), input.price()));
                importedRows++;
            } catch (RuntimeException exception) {
                log.warn("Import processing stopped at CSV row {}: {}", row.rowNumber(), exception.getMessage());
                break;
            }
        }
        return new ImportReport("COMPLETED", rows.size(), importedRows, skippedRows, "Import processed");
    }

    public List<Product> findAll() {
        return repository.findAll(Sort.by("id"));
    }

    public Product findById(Long id) {
        return repository.findById(id).orElseThrow(() -> new ProductNotFoundException("with ID " + id));
    }

    public Product findBySku(String sku) {
        return repository.findBySku(sku).orElseThrow(() -> new ProductNotFoundException("with SKU " + sku));
    }
}
