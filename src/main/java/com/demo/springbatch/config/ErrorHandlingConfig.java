package com.demo.springbatch.config;

import com.demo.springbatch.model.Employee;
import com.demo.springbatch.model.EmployeeEntity;
import jakarta.persistence.EntityManagerFactory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.core.*;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.item.ItemProcessor;
import org.springframework.batch.item.database.JpaItemWriter;
import org.springframework.batch.item.database.builder.JpaItemWriterBuilder;
import org.springframework.batch.item.file.FlatFileItemReader;
import org.springframework.batch.item.file.FlatFileParseException;
import org.springframework.batch.item.file.builder.FlatFileItemReaderBuilder;
import org.springframework.batch.item.file.mapping.BeanWrapperFieldSetMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * ErrorHandlingConfig - Demonstrates Error Handling & Robustness
 *
 * This configuration shows:
 * 1. SKIP LOGIC - Skip bad records and continue processing
 * 2. RETRY LOGIC - Retry transient failures (deadlocks, timeouts)
 * 3. SKIP LISTENER - Log/track skipped records
 * 4. JOB LISTENER - Send notifications on completion/failure
 *
 * Real-world scenarios handled:
 * - FlatFileParseException: Malformed CSV records
 * - DeadlockLoserDataAccessException: Database deadlocks
 * - NumberFormatException: Invalid numeric data
 */
@Slf4j
@Configuration
@RequiredArgsConstructor
public class ErrorHandlingConfig {

    private final EntityManagerFactory entityManagerFactory;

    // ==================== READER ====================

    @Bean
    public FlatFileItemReader<Employee> errorDemoReader() {
        return new FlatFileItemReaderBuilder<Employee>()
                .name("errorDemoReader")
                .resource(new ClassPathResource("employees_with_errors.csv"))
                .delimited()
                .names("employeeId", "firstName", "lastName", "email", "department", "salary")
                .linesToSkip(1)
                .fieldSetMapper(new BeanWrapperFieldSetMapper<>() {{
                    setTargetType(Employee.class);
                }})
                .build();
    }

    // ==================== PROCESSOR (Simulates Errors) ====================

    @Bean
    public ItemProcessor<Employee, EmployeeEntity> errorDemoProcessor() {
        return employee -> {
            log.info("Processing: {} {}", employee.getFirstName(), employee.getLastName());

            // Simulate validation error for specific records
            if (employee.getEmployeeId() == null || employee.getEmployeeId().isEmpty()) {
                log.warn("SKIPPING: Employee with missing ID");
                throw new IllegalArgumentException("Employee ID is required");
            }

            // Simulate invalid salary format
            if (employee.getSalary() == null || employee.getSalary().equals("INVALID")) {
                log.warn("SKIPPING: Invalid salary for employee {}", employee.getEmployeeId());
                throw new NumberFormatException("Invalid salary: " + employee.getSalary());
            }

            // Simulate transient failure (will be retried)
            if (employee.getEmployeeId().equals("EMP-RETRY")) {
                log.warn("TRANSIENT ERROR: Simulating database timeout for retry demo");
                throw new TransientDataAccessException("Simulated transient error - will retry") {};
            }

            // Normal processing
            EmployeeEntity entity = new EmployeeEntity();
            entity.setEmployeeId(employee.getEmployeeId());
            entity.setFullName(employee.getFirstName() + " " + employee.getLastName());
            entity.setEmail(employee.getEmail());
            entity.setDepartment(employee.getDepartment());

            double salary = Double.parseDouble(employee.getSalary());
            entity.setSalary(salary);
            entity.setTax(salary * 0.20);
            entity.setNetSalary(salary * 0.80);

            return entity;
        };
    }

    // ==================== WRITER ====================

    @Bean
    public JpaItemWriter<EmployeeEntity> errorDemoWriter() {
        return new JpaItemWriterBuilder<EmployeeEntity>()
                .entityManagerFactory(entityManagerFactory)
                .build();
    }

    // ==================== SKIP LISTENER ====================

    /**
     * SkipListener - Logs all skipped records for audit/debugging
     *
     * In production, you might:
     * - Write skipped records to a separate error table
     * - Send to a dead-letter queue
     * - Generate an error report
     */
    @Bean
    public SkipListener<Employee, EmployeeEntity> skipListener() {
        return new SkipListener<>() {
            @Override
            public void onSkipInRead(Throwable t) {
                log.error("╔═══════════════════════════════════════╗");
                log.error("║ SKIP IN READ                          ║");
                log.error("║ Error: {}                             ", t.getMessage());
                log.error("╚═══════════════════════════════════════╝");
            }

            @Override
            public void onSkipInProcess(Employee item, Throwable t) {
                log.error("╔═══════════════════════════════════════╗");
                log.error("║ SKIP IN PROCESS                       ║");
                log.error("║ Employee: {} {}                       ", item.getFirstName(), item.getLastName());
                log.error("║ Error: {}                             ", t.getMessage());
                log.error("╚═══════════════════════════════════════╝");
            }

            @Override
            public void onSkipInWrite(EmployeeEntity item, Throwable t) {
                log.error("╔═══════════════════════════════════════╗");
                log.error("║ SKIP IN WRITE                         ║");
                log.error("║ Employee: {}                          ", item.getFullName());
                log.error("║ Error: {}                             ", t.getMessage());
                log.error("╚═══════════════════════════════════════╝");
            }
        };
    }


    // ==================== JOB LISTENER (Notifications) ====================

    /**
     * NotificationJobListener - Sends alerts on job completion/failure
     *
     * Demonstrates integration points for:
     * - Email notifications
     * - Slack/Teams alerts
     * - Monitoring systems (Datadog, Prometheus)
     */
    @Bean
    public JobExecutionListener notificationJobListener() {
        return new JobExecutionListener() {
            @Override
            public void beforeJob(JobExecution jobExecution) {
                log.info("╔═══════════════════════════════════════════════════════════════╗");
                log.info("║  ERROR HANDLING DEMO JOB STARTED                              ║");
                log.info("║  Job: {}                                  ", jobExecution.getJobInstance().getJobName());
                log.info("║  Start: {}                                ", jobExecution.getStartTime());
                log.info("╚═══════════════════════════════════════════════════════════════╝");
            }

            @Override
            public void afterJob(JobExecution jobExecution) {
                // Collect statistics
                int totalRead = 0, totalWritten = 0, totalSkipped = 0;
                for (StepExecution step : jobExecution.getStepExecutions()) {
                    totalRead += step.getReadCount();
                    totalWritten += step.getWriteCount();
                    totalSkipped += step.getSkipCount();
                }

                log.info("╔═══════════════════════════════════════════════════════════════╗");
                log.info("║  ERROR HANDLING DEMO JOB COMPLETED                            ║");
                log.info("╠═══════════════════════════════════════════════════════════════╣");
                log.info("║  Status: {}                                             ", jobExecution.getStatus());
                log.info("║  Records Read:    {}                                    ", totalRead);
                log.info("║  Records Written: {}                                    ", totalWritten);
                log.info("║  Records Skipped: {}                                    ", totalSkipped);
                log.info("╠═══════════════════════════════════════════════════════════════╣");

                // Simulate notification based on status
                if (jobExecution.getStatus() == BatchStatus.COMPLETED) {
                    sendSuccessNotification(jobExecution, totalWritten, totalSkipped);
                } else if (jobExecution.getStatus() == BatchStatus.FAILED) {
                    sendFailureNotification(jobExecution);
                }

                log.info("╚═══════════════════════════════════════════════════════════════╝");
            }

            private void sendSuccessNotification(JobExecution execution, int written, int skipped) {
                log.info("║  📧 NOTIFICATION: Sending success email...                    ║");
                log.info("║  📱 SLACK: Job completed - {} records processed, {} skipped   ", written, skipped);
                // In production:
                // emailService.send("batch-alerts@company.com", "Job Success", ...);
                // slackService.postMessage("#batch-monitoring", "✅ Job completed", ...);
            }

            private void sendFailureNotification(JobExecution execution) {
                log.error("║  🚨 ALERT: Sending failure notification!                      ║");
                log.error("║  📧 EMAIL: Critical - Batch job failed                        ║");
                log.error("║  📱 SLACK: @oncall Job failed: {}        ", execution.getExitStatus().getExitDescription());
                // In production:
                // emailService.sendUrgent("oncall@company.com", "CRITICAL: Job Failed", ...);
                // slackService.postMessage("#incidents", "🔥 @oncall Job failed", ...);
                // pagerDutyService.trigger("batch-job-failure", ...);
            }
        };
    }

    // ==================== STEP WITH SKIP & RETRY ====================

    @Bean
    public Step errorHandlingStep(JobRepository jobRepository,
                                   PlatformTransactionManager transactionManager) {
        return new StepBuilder("errorHandlingStep", jobRepository)
                .<Employee, EmployeeEntity>chunk(5, transactionManager)
                .reader(errorDemoReader())
                .processor(errorDemoProcessor())
                .writer(errorDemoWriter())

                // Enable fault tolerance
                .faultTolerant()

                // SKIP CONFIGURATION
                .skipLimit(10)  // Maximum records to skip before failing
                .skip(FlatFileParseException.class)      // Skip malformed CSV lines
                .skip(NumberFormatException.class)       // Skip invalid numbers
                .skip(IllegalArgumentException.class)    // Skip validation errors

                // RETRY CONFIGURATION
                .retryLimit(3)  // Maximum retry attempts
                .retry(TransientDataAccessException.class)  // Retry on transient DB errors

                // LISTENERS
                .listener(skipListener())

                .build();
    }

    // ==================== JOB ====================

    @Bean
    public Job errorHandlingDemoJob(JobRepository jobRepository,
                                    Step errorHandlingStep) {
        return new JobBuilder("errorHandlingDemoJob", jobRepository)
                .listener(notificationJobListener())
                .start(errorHandlingStep)
                .build();
    }
}

