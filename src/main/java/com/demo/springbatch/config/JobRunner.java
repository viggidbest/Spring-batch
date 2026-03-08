package com.demo.springbatch.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * JobRunner - Demonstrates how to programmatically launch batch jobs
 *
 * This class shows:
 * 1. Using JobLauncher to run jobs
 * 2. Passing JobParameters
 * 3. Running multiple jobs sequentially
 *
 * NOTE: Jobs are now triggered via REST API endpoints instead of auto-run.
 * See JobController for available endpoints.
 */
@Slf4j
@Configuration
@RequiredArgsConstructor
public class JobRunner {

    /**
     * Startup message showing available endpoints
     */
    @Bean
    @Profile("!test")
    public CommandLineRunner showAvailableEndpoints() {
        return args -> {
            log.info("\n");
            log.info("╔══════════════════════════════════════════════════════════════════╗");
            log.info("║           SPRING BATCH DEMO - TRAINING SESSION                   ║");
            log.info("╠══════════════════════════════════════════════════════════════════╣");
            log.info("║  Available REST Endpoints:                                       ║");
            log.info("║                                                                  ║");
            log.info("║  1. CHUNK PROCESSING (Simple):                                   ║");
            log.info("║     GET /api/jobs/import                                         ║");
            log.info("║                                                                  ║");
            log.info("║  2. TASKLET PROCESSING (Multi-step):                             ║");
            log.info("║     GET /api/jobs/tasklet                                        ║");
            log.info("║                                                                  ║");
            log.info("║  3. PARTITIONING (Parallel processing):                          ║");
            log.info("║     GET /api/jobs/partitioned                                    ║");
            log.info("║                                                                  ║");
            log.info("║  4. ERROR HANDLING DEMO:                                         ║");
            log.info("║     GET /api/jobs/error-demo                                     ║");
            log.info("║                                                                  ║");
            log.info("║  5. DYNAMIC PARAMETERS:                                          ║");
            log.info("║     GET /api/jobs/import?filePath=data.csv&date=2026-03-01       ║");
            log.info("║                                                                  ║");
            log.info("║  6. RUN ALL SCENARIOS:                                           ║");
            log.info("║     GET /api/jobs/run-all                                        ║");
            log.info("╚══════════════════════════════════════════════════════════════════╝");
            log.info("\n");
        };
    }
}

