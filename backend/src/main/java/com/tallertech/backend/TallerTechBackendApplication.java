package com.tallertech.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@org.springframework.scheduling.annotation.EnableScheduling
public class TallerTechBackendApplication {
    public static void main(String[] args) {
        SpringApplication.run(TallerTechBackendApplication.class, args);
    }
}

