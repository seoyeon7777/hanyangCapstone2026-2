package com.capstone.fit.service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.capstone.fit.domain.Product;
import com.capstone.fit.repository.ProductRepository;

/**
 * 상품 목록 (Service). DB에서 한 번 읽어 메모리에 두고 추천 계산마다 다시 쓴다.
 * 상품은 시연용이라 실행 중에 바뀌지 않는다 (바뀌면 reload()).
 */
@Service
public class ProductCatalog {

    private final ProductRepository products;
    private volatile Map<String, Product> byId;
    private volatile Path imageDir;

    public ProductCatalog(ProductRepository products) {
        this.products = products;
    }

    @Transactional(readOnly = true)
    public synchronized void reload() {
        Map<String, Product> map = new LinkedHashMap<>();
        for (Product p : products.findAllByOrderByProductIdAsc()) {
            map.put(p.getProductId(), p);
        }
        byId = map;
    }

    private Map<String, Product> map() {
        if (byId == null) {
            reload();
        }
        return byId;
    }

    public List<Product> all() {
        return List.copyOf(map().values());
    }

    public Optional<Product> find(String productId) {
        return Optional.ofNullable(map().get(productId));
    }

    public void setImageDir(Path imageDir) {
        this.imageDir = imageDir;
    }

    /** 상품에 적힌 사진만 돌려준다 (폴더의 다른 파일은 열 수 없다). 사진은 원본 그대로 */
    public Optional<Path> imagePath(String name) {
        if (imageDir == null || name == null || name.contains("/") || name.contains("\\") || name.contains("..")) {
            return Optional.empty();
        }
        boolean listed = map().values().stream().anyMatch(p -> name.equals(p.getImageFile()));
        Path path = imageDir.resolve(name);
        return listed && Files.isRegularFile(path) ? Optional.of(path) : Optional.empty();
    }
}
