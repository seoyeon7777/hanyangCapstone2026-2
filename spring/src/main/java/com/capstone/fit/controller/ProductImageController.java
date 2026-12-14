package com.capstone.fit.controller;

import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import com.capstone.fit.service.ProductCatalog;

/**
 * 상품 사진. 상품 파일에 적힌 사진만 원본 그대로 보낸다 (ETRI 이용 조건: 자르거나 편집하지 않는다).
 */
@RestController
public class ProductImageController {

    private final ProductCatalog catalog;

    public ProductImageController(ProductCatalog catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/product-images/{name}")
    public ResponseEntity<Resource> image(@PathVariable String name) {
        Path path = catalog.imagePath(name).orElse(null);
        if (path == null) {
            return ResponseEntity.notFound().build();
        }
        Resource file = new FileSystemResource(path);
        MediaType type = MediaTypeFactory.getMediaType(file).orElse(MediaType.APPLICATION_OCTET_STREAM);
        return ResponseEntity.ok().contentType(type).cacheControl(CacheControl.maxAge(1, TimeUnit.DAYS)).body(file);
    }
}
