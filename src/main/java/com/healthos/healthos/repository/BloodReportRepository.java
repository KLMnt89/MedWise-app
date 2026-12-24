package com.healthos.healthos.repository;

import com.healthos.healthos.entity.BloodReport;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface BloodReportRepository extends JpaRepository<BloodReport, Long> {

    List<BloodReport> findByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<BloodReport> findByIdAndUserId(Long id, Long userId);

    void deleteByUserId(Long userId);

    long deleteByUserIdAndSource(Long userId, String source);

    List<BloodReport> findByUserIdAndCreatedAtGreaterThanEqualOrderByCreatedAtDesc(Long userId, Instant from);
}
