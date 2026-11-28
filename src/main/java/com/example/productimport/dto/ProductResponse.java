package com.example.productimport.dto;

import com.example.productimport.entity.Product;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record ProductResponse(Long id, String sku, String name, BigDecimal price, LocalDateTime createdAt) {
    public static ProductResponse from(Product product) {
        return new ProductResponse(product.getId(), product.getSku(), product.getName(),
                product.getPrice(), product.getCreatedAt());
    }
}
