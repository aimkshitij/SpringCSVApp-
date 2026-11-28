package com.example.productimport.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record ProductInput(
        @NotBlank(message = "SKU is required")
        @Pattern(regexp = "[A-Z0-9][A-Z0-9_-]{0,31}", message = "SKU must contain 1 to 32 uppercase letters, digits, hyphens, or underscores") String sku,
        @NotBlank(message = "Name is required")
        @Size(max = 120, message = "Name must be at most 120 characters") String name,
        @NotNull(message = "Price is required")
        @DecimalMin(value = "0", inclusive = false, message = "Price must be greater than zero")
        @Digits(integer = 10, fraction = 2, message = "Price must have at most 10 integer digits and 2 decimal places") BigDecimal price) {
}
