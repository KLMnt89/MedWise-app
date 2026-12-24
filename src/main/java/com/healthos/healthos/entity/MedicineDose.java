package com.healthos.healthos.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "medicine_doses")
@Getter
@Setter
@NoArgsConstructor
public class MedicineDose {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "medicine_id", nullable = false)
    private Long medicineId;

    @Column(name = "taken_at", nullable = false)
    private Instant takenAt;

    /** Chosen by the app, the same when it tries again. */
    @Column(name = "request_id", length = 64)
    private String requestId;

    public MedicineDose(Long userId, Long medicineId, Instant takenAt) {
        this.userId = userId;
        this.medicineId = medicineId;
        this.takenAt = takenAt;
    }
}
