package com.healthos.healthos.controller;

import com.healthos.healthos.dto.MedicineResponse;
import com.healthos.healthos.service.MedicineService;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/medicine")
public class MedicineController {

    private final MedicineService medicineService;

    public MedicineController(MedicineService medicineService) {
        this.medicineService = medicineService;
    }

    @PostMapping("/scan")
    public MedicineResponse scan(
            @RequestParam(value = "name", required = false) String name,
            @RequestPart(value = "image", required = false) MultipartFile image
    ) {
        return medicineService.scan(name, image);
    }

    @PostMapping("/{id}/taken")
    public MedicineResponse taken(@PathVariable Long id, @RequestParam(value = "requestId", required = false) String requestId) {
        return medicineService.markTaken(id, requestId);
    }

    @DeleteMapping("/{id}/taken")
    public MedicineResponse undoTaken(@PathVariable Long id, @RequestParam(value = "takenAt", required = false) Instant takenAt) {
        return medicineService.undoTaken(id, takenAt);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        medicineService.delete(id);
    }

    @GetMapping
    public List<MedicineResponse> list() {
        return medicineService.list();
    }
}
