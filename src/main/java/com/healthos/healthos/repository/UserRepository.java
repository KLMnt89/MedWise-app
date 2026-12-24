package com.healthos.healthos.repository;

import com.healthos.healthos.entity.AppUser;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<AppUser, Long> {

    Optional<AppUser> findByDeviceKeyHash(String deviceKeyHash);

    Optional<AppUser> findFirstByDeviceKeyHashIsNullOrderById();
}
