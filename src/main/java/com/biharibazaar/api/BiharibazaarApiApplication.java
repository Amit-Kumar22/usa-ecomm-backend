package com.biharibazaar.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class BiharibazaarApiApplication {

    public static void main(String[] args) {
        SpringApplication.run(BiharibazaarApiApplication.class, args);
    }
}
