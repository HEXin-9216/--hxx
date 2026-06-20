package com.example.enterprisedocumentstorageandsharingplatform;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class EnterpriseDocumentStorageAndSharingPlatformApplication {

    public static void main(String[] args) {
        SpringApplication.run(EnterpriseDocumentStorageAndSharingPlatformApplication.class, args);
    }

}
