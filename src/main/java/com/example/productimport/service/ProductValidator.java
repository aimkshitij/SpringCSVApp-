package com.example.productimport.service;

import com.example.productimport.dto.CsvProductRow;
import com.example.productimport.dto.ProductInput;
import com.example.productimport.exception.ProductValidationException;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.stream.Collectors;

@Component
public class ProductValidator {
    private final Validator validator;

    public ProductValidator(Validator validator) {
        this.validator = validator;
    }

    public ProductInput validate(CsvProductRow row) {
        BigDecimal price;
        try {
            price = new BigDecimal(row.price());
        } catch (NumberFormatException exception) {
            throw new ProductValidationException("Row " + row.rowNumber() + ": price must be a number");
        }
        ProductInput input = new ProductInput(row.sku(), row.name(), price);
        String errors = validator.validate(input).stream()
                .map(violation -> violation.getPropertyPath() + ": " + violation.getMessage())
                .sorted().collect(Collectors.joining("; "));
        if (!errors.isEmpty()) {
            throw new ProductValidationException("Row " + row.rowNumber() + ": " + errors);
        }
        return input;
    }
}
