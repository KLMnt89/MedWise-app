package com.healthos.healthos.controller;

import com.healthos.healthos.dto.BloodScanResponse;
import com.healthos.healthos.service.BloodService;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/blood")
public class BloodController {

    private final BloodService bloodService;

    public BloodController(BloodService bloodService) {
        this.bloodService = bloodService;
    }

    @PostMapping("/scan")
    public BloodScanResponse scan(
            @RequestParam(value = "values", required = false) String values,
            @RequestPart(value = "image", required = false) MultipartFile image
    ) {
        return bloodService.scan(values, image);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        bloodService.delete(id);
    }

    @GetMapping
    public List<BloodScanResponse> list() {
        return bloodService.list();
    }
}
