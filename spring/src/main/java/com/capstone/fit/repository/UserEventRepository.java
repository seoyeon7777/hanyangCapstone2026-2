package com.capstone.fit.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.capstone.fit.domain.UserEvent;

/** 반응 기록 저장소 (Repository) */
public interface UserEventRepository extends JpaRepository<UserEvent, Long> {

    /** 오래된 것 → 최근 순 */
    List<UserEvent> findByUser_IdOrderByIdAsc(String userId);

    boolean existsByUser_IdAndProduct_ProductIdAndEvent(String userId, String productId, String event);

    Optional<UserEvent> findTopByUser_IdOrderByIdDesc(String userId);

    /** 찜 해제: 그 상품의 찜 기록을 지운다 */
    @Modifying
    @Query("delete from UserEvent e where e.user.id = :userId and e.product.productId = :productId and e.event = 'like'")
    int deleteLikes(@Param("userId") String userId, @Param("productId") String productId);
}
