package com.capstone.fit.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.capstone.fit.domain.Product;
import com.capstone.fit.repository.ProductRepository;
import com.capstone.fit.service.ProductCatalog;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * 서버가 켜질 때 시연 상품 파일(recommend/data/demo270/products.json)을 DB에 넣는다.
 * DB에 상품이 이미 있으면 다시 넣지 않는다. 사진 폴더 위치도 여기서 정한다.
 */
@Component
public class DataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final AppProperties props;
    private final ProductRepository products;
    private final ProductCatalog catalog;
    private final ObjectMapper om = new ObjectMapper();

    public DataSeeder(AppProperties props, ProductRepository products, ProductCatalog catalog) {
        this.props = props;
        this.products = products;
        this.catalog = catalog;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) throws IOException {
        Path file = props.itemsFilePath();
        if (!Files.exists(file)) {
            throw new IllegalStateException("상품 파일이 없습니다: " + file + " (app.items-file을 확인해 주십시오)");
        }
        JsonNode root = om.readTree(Files.readString(file));
        Path imageDir = file.getParent().resolve(root.path("image_dir").asText("images")).normalize();
        catalog.setImageDir(imageDir);

        if (products.count() > 0) {
            log.info("상품 {}개가 이미 DB에 있어 넣지 않습니다", products.count());
        } else {
            List<Product> list = readProducts(root);
            products.saveAll(list);
            log.info("시연 상품 {}개를 DB에 넣었습니다 ({})", list.size(), file);
        }
        catalog.reload();
    }

    /** products.json의 items → Product 목록 (테스트도 같이 쓴다) */
    public static List<Product> readProducts(JsonNode root) throws IOException {
        List<Product> list = new ArrayList<>();
        for (JsonNode n : root.path("items")) {
            list.add(toProduct(n));
        }
        return list;
    }

    private static Product toProduct(JsonNode n) throws IOException {
        Product p = new Product(n.path("product_id").asText(), n.path("product_name").asText(),
                n.path("clothing_type").asText(), strings(n.path("tags")), strings(n.path("seasons")),
                n.path("popularity").asDouble());
        p.setPrice(n.path("price").asInt(0));
        p.setBrand(n.path("brand").asText(null));
        p.setNewArrival(n.path("is_new").asBoolean(false));
        p.setDescription(n.path("description").asText(null));
        p.setColors(strings(n.path("colors")));
        if (n.hasNonNull("size_table")) {
            p.setSizeTableJson(new ObjectMapper().writeValueAsString(n.get("size_table")));
        }
        p.setImageFile(n.path("image_file").asText(null));
        p.setDataSource(n.path("data_source").asText(null));
        return p;
    }

    private static List<String> strings(JsonNode arr) {
        List<String> out = new ArrayList<>();
        arr.forEach(x -> out.add(x.asText()));
        return out;
    }
}
