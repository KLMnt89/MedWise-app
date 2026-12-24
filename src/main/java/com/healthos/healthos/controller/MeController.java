package com.healthos.healthos.controller;

import com.healthos.healthos.service.UserDataService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/me")
public class MeController {

    private final UserDataService userDataService;

    public MeController(UserDataService userDataService) {
        this.userDataService = userDataService;
    }

    @PostMapping("/sample-data")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void addSampleData() {
        userDataService.addSampleDataForCurrentUser();
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteEverything() {
        userDataService.deleteEverything();
    }
}
