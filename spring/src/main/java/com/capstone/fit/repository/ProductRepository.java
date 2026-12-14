package com.capstone.fit.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.capstone.fit.domain.Product;

/** 상품 저장소 (Repository) */
public interface ProductRepository extends JpaRepository<Product, String> {

    List<Product> findAllByOrderByProductIdAsc();

    boolean existsByImageFile(String imageFile);
}
