package com.capstone.fit;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * 골격 맞춤 추천 웹사이트 (Spring Boot).
 *
 * 파이썬 서버(app.py: A 체형 분류 + B 옷 매칭 + C 추천 피드)를 그대로 옮긴 웹 버전이다.
 * 실행: spring 폴더에서 mvn spring-boot:run → http://localhost:8080
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class FitApplication {

    public static void main(String[] args) {
        SpringApplication.run(FitApplication.class, args);
    }
}
