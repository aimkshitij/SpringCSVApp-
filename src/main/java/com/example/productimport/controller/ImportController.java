package com.example.productimport.controller;

import com.example.productimport.dto.ImportReport;
import com.example.productimport.service.ProductService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/products")
public class ImportController {
    private final ProductService service;

    public ImportController(ProductService service) {
        this.service = service;
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ImportReport importProducts(@RequestParam("file") MultipartFile file) {
        return service.importProducts(file);
    }
}
