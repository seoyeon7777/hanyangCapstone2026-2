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

    public Path dataDirPath() {
        return resolve(dataDir);
    }

    public Path itemsFilePath() {
        return resolve(itemsFile);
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
