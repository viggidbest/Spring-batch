package com.demo.springbatch;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Main Spring Boot Application
 *
 * Spring Batch Demo - Training Session
 * This application demonstrates:
 * 1. Reading data from CSV file
 * 2. Processing/transforming data
 * 3. Writing data to H2 database
 */
@SpringBootApplication
public class SpringBatchDemoApplication {

    public static void main(String[] args) {
        SpringApplication.run(SpringBatchDemoApplication.class, args);
    }
}

