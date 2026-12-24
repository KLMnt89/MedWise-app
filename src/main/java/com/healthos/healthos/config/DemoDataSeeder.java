package com.healthos.healthos.config;

import com.healthos.healthos.service.CurrentUserService;
import com.healthos.healthos.service.UserDataService;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Gives the default user (requests without a device key, such as curl) something to look at. */
@Component
@ConditionalOnProperty(name = "healthos.seed-demo", havingValue = "true")
public class DemoDataSeeder implements ApplicationRunner {

    private final CurrentUserService currentUserService;
    private final UserDataService userDataService;

    public DemoDataSeeder(CurrentUserService currentUserService, UserDataService userDataService) {
        this.currentUserService = currentUserService;
        this.userDataService = userDataService;
    }

    @Override
    public void run(ApplicationArguments args) {
        currentUserService.findDefaultUserId().ifPresent(userDataService::addSampleData);
    }
}
