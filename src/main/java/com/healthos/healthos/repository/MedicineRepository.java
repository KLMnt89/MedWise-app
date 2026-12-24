package com.healthos.healthos.repository;

import com.healthos.healthos.entity.Medicine;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface MedicineRepository extends JpaRepository<Medicine, Long> {

    List<Medicine> findByUserIdOrderByCreatedAtDesc(Long userId);

    /** Locks the row, so two taps on "taken" or "undo" are handled one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Medicine> findByIdAndUserId(Long id, Long userId);

    void deleteByUserId(Long userId);

    long deleteByUserIdAndSource(Long userId, String source);

    List<Medicine> findByUserIdAndCreatedAtGreaterThanEqualOrderByCreatedAtDesc(Long userId, Instant from);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Medicine> findFirstByUserIdAndNameIgnoreCase(Long userId, String name);
}
