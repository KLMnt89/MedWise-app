package com.healthos.healthos.repository;

import com.healthos.healthos.entity.WaterCheck;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface WaterCheckRepository extends JpaRepository<WaterCheck, Long> {

    List<WaterCheck> findByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<WaterCheck> findByIdAndUserId(Long id, Long userId);

    Optional<WaterCheck> findFirstByUserIdOrderByCreatedAtDesc(Long userId);

    void deleteByUserId(Long userId);

    long deleteByUserIdAndSource(Long userId, String source);

    List<WaterCheck> findByUserIdAndCreatedAtGreaterThanEqualOrderByCreatedAtDesc(Long userId, Instant from);
}
