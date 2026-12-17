package com.capstone.fit.config;

import java.nio.file.Files;
import java.nio.file.Path;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 저장소에 있는 원본 데이터 위치 (application.properties의 app.*).
 *
 * @param dataDir   B 파트 규칙 파일 폴더 (tag_weight.json·reasons.json·balance.json·config.json)
 * @param itemsFile 시연 상품 파일 (products.json, 사진 폴더는 파일 안 image_dir)
 */
@ConfigurationProperties(prefix = "app")
public record AppProperties(String dataDir, String itemsFile) {

    public AppProperties {
        if (dataDir == null || dataDir.isBlank()) {
            dataDir = "../data";
        }
        if (itemsFile == null || itemsFile.isBlank()) {
            itemsFile = "../recommend/data/demo270/products.json";
        }
    }

    /** spring 폴더만 따로 압축해 냈을 때 쓰는 복사본 위치 (저장소 원본이 없을 때만 쓴다) */
    static final String BUNDLED_DATA_DIR = "demo-data/rules";
    static final String BUNDLED_ITEMS_FILE = "demo-data/demo270/products.json";

    public Path dataDirPath() {
        return orBundled(resolve(dataDir), BUNDLED_DATA_DIR);
    }

    public Path itemsFilePath() {
        return orBundled(resolve(itemsFile), BUNDLED_ITEMS_FILE);
    }

    /** 설정한 경로가 없으면 spring 폴더 안의 복사본을 쓴다. */
    static Path orBundled(Path configured, String bundled) {
        if (Files.exists(configured)) {
            return configured;
        }
        Path copy = Path.of(bundled).toAbsolutePath().normalize();
        return Files.exists(copy) ? copy : configured;
    }

    /** spring 폴더에서 실행하면 "../" 경로가 맞고, 저장소 맨 위에서 실행하면 "../"를 뺀 경로가 맞다. 있는 쪽을 쓴다. */
    static Path resolve(String raw) {
        Path p = Path.of(raw);
        if (Files.exists(p) || p.isAbsolute() || !raw.startsWith("../")) {
            return p.toAbsolutePath().normalize();
        }
        Path fromRoot = Path.of(raw.substring(3));
        return (Files.exists(fromRoot) ? fromRoot : p).toAbsolutePath().normalize();
    }
}
