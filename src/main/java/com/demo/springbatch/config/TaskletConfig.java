package com.demo.springbatch.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.core.*;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.repeat.RepeatStatus;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * TaskletConfig - Demonstrates Tasklet-based processing
 *
 * Tasklets are used for simple, single-operation steps like:
 * - File cleanup
 * - Sending notifications
 * - Database maintenance
 * - Any non-chunk-oriented processing
 */
@Slf4j
@Configuration
public class TaskletConfig {

    /**
     * TASKLET 1 - Simulates data validation before processing
     */
    @Bean
    public Tasklet validationTasklet() {
        return (contribution, chunkContext) -> {
            log.info("========================================");
            log.info("TASKLET: Validating input data...");
            log.info("Checking file existence and format...");

            // Simulate validation logic
            Thread.sleep(1000);

            log.info("Validation completed successfully!");
            log.info("========================================");
            return RepeatStatus.FINISHED;
        };
    }

    /**
     * TASKLET 2 - Simulates cleanup after processing
     */
    @Bean
    public Tasklet cleanupTasklet() {
        return (contribution, chunkContext) -> {
            log.info("========================================");
            log.info("TASKLET: Performing cleanup...");
            log.info("Archiving processed files...");
            log.info("Clearing temporary data...");

            // Simulate cleanup logic
            Thread.sleep(500);

            log.info("Cleanup completed successfully!");
            log.info("========================================");
            return RepeatStatus.FINISHED;
        };
    }

    /**
     * TASKLET 3 - Simulates sending notification
     */
    @Bean
    public Tasklet notificationTasklet() {
        return (contribution, chunkContext) -> {
            log.info("========================================");
            log.info("TASKLET: Sending notification...");

            // Access job parameters
            JobParameters params = chunkContext.getStepContext()
                    .getStepExecution()
                    .getJobParameters();

            String recipient = params.getString("recipient", "admin@company.com");
            log.info("Sending completion email to: {}", recipient);

            // Simulate email sending
            Thread.sleep(300);

            log.info("Notification sent successfully!");
            log.info("========================================");
            return RepeatStatus.FINISHED;
        };
    }

    /**
     * Step definitions using tasklets
     */
    @Bean
    public Step validationStep(JobRepository jobRepository,
                               PlatformTransactionManager transactionManager) {
        return new StepBuilder("validationStep", jobRepository)
                .tasklet(validationTasklet(), transactionManager)
                .build();
    }

    @Bean
    public Step cleanupStep(JobRepository jobRepository,
                            PlatformTransactionManager transactionManager) {
        return new StepBuilder("cleanupStep", jobRepository)
                .tasklet(cleanupTasklet(), transactionManager)
                .build();
    }

    @Bean
    public Step notificationStep(JobRepository jobRepository,
                                  PlatformTransactionManager transactionManager) {
        return new StepBuilder("notificationStep", jobRepository)
                .tasklet(notificationTasklet(), transactionManager)
                .build();
    }

    /**
     * MULTI-STEP JOB - Demonstrates sequential step execution
     * Steps execute in order: validation -> cleanup -> notification
     */
    @Bean
    public Job taskletDemoJob(JobRepository jobRepository,
                              Step validationStep,
                              Step cleanupStep,
                              Step notificationStep) {
        return new JobBuilder("taskletDemoJob", jobRepository)
                .start(validationStep)
                .next(cleanupStep)
                .next(notificationStep)
                .build();
    }
}

