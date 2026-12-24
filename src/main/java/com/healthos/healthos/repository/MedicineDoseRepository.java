package com.healthos.healthos.repository;

import com.healthos.healthos.entity.MedicineDose;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface MedicineDoseRepository extends JpaRepository<MedicineDose, Long> {

    List<MedicineDose> findByUserIdAndTakenAtGreaterThanEqualOrderByTakenAtDesc(Long userId, Instant from);

    Optional<MedicineDose> findFirstByMedicineIdOrderByTakenAtDesc(Long medicineId);

    boolean existsByMedicineIdAndRequestId(Long medicineId, String requestId);

    void deleteByMedicineId(Long medicineId);

    void deleteByUserId(Long userId);
}
