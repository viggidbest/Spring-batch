package com.demo.springbatch.config;

import com.demo.springbatch.model.Employee;
import com.demo.springbatch.model.EmployeeEntity;
import com.demo.springbatch.processor.EmployeeProcessor;
import jakarta.persistence.EntityManagerFactory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.core.*;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.item.database.JpaItemWriter;
import org.springframework.batch.item.database.builder.JpaItemWriterBuilder;
import org.springframework.batch.item.file.FlatFileItemReader;
import org.springframework.batch.item.file.builder.FlatFileItemReaderBuilder;
import org.springframework.batch.item.file.mapping.BeanWrapperFieldSetMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * BatchConfig - Main Spring Batch Configuration
 *
 * This class demonstrates:
 * 1. Job configuration
 * 2. Step configuration with chunk processing
 * 3. ItemReader - Reading from CSV
 * 4. ItemProcessor - Transforming data
 * 5. ItemWriter - Writing to database
 * 6. Listeners for monitoring
 */
@Slf4j
@Configuration
@RequiredArgsConstructor
public class BatchConfig {

    private final EntityManagerFactory entityManagerFactory;
    private final EmployeeProcessor employeeProcessor;

    /**
     * ITEM READER - Reads data from CSV file
     * FlatFileItemReader is used for reading flat files (CSV, fixed-width, etc.)
     */
    @Bean
    public FlatFileItemReader<Employee> reader() {
        return new FlatFileItemReaderBuilder<Employee>()
                .name("employeeItemReader")
                .resource(new ClassPathResource("employees.csv"))
                .delimited()
                .names("employeeId", "firstName", "lastName", "email", "department", "salary")
                .linesToSkip(1) // Skip header row
                .fieldSetMapper(new BeanWrapperFieldSetMapper<>() {{
                    setTargetType(Employee.class);
                }})
                .build();
    }

    /**
     * ITEM WRITER - Writes data to database using JPA
     * JpaItemWriter persists entities to the database
     */
    @Bean
    public JpaItemWriter<EmployeeEntity> writer() {
        return new JpaItemWriterBuilder<EmployeeEntity>()
                .entityManagerFactory(entityManagerFactory)
                .build();
    }

    /**
     * STEP - A single step in the batch job
     * Uses chunk-oriented processing with:
     * - Chunk size of 10 (processes 10 records at a time)
     * - Reader, Processor, Writer pipeline
     * - Skip policy for handling errors
     */
    @Bean
    public Step importEmployeeStep(JobRepository jobRepository,
                                    PlatformTransactionManager transactionManager) {
        return new StepBuilder("importEmployeeStep", jobRepository)
                .<Employee, EmployeeEntity>chunk(10, transactionManager)
                .reader(reader())
                .processor(employeeProcessor)
                .writer(writer())
                .faultTolerant()
                .skipLimit(5) // Allow up to 5 records to be skipped
                .skip(Exception.class) // Skip on any exception
                .listener(stepExecutionListener())
                .build();
    }

    /**
     * JOB - The main batch job containing one or more steps
     */
    @Bean
    public Job importEmployeeJob(JobRepository jobRepository, Step importEmployeeStep) {
        return new JobBuilder("importEmployeeJob", jobRepository)
                .listener(jobExecutionListener())
                .start(importEmployeeStep)
                .build();
    }

    /**
     * JOB LISTENER - Monitors job execution
     */
    @Bean
    public JobExecutionListener jobExecutionListener() {
        return new JobExecutionListener() {
            @Override
            public void beforeJob(JobExecution jobExecution) {
                log.info("========================================");
                log.info("JOB STARTED: {}", jobExecution.getJobInstance().getJobName());
                log.info("Start Time: {}", jobExecution.getStartTime());
                log.info("========================================");
            }

            @Override
            public void afterJob(JobExecution jobExecution) {
                log.info("========================================");
                log.info("JOB FINISHED: {}", jobExecution.getJobInstance().getJobName());
                log.info("Status: {}", jobExecution.getStatus());
                log.info("End Time: {}", jobExecution.getEndTime());
                if (jobExecution.getStatus() == BatchStatus.COMPLETED) {
                    log.info("JOB COMPLETED SUCCESSFULLY!");
                } else if (jobExecution.getStatus() == BatchStatus.FAILED) {
                    log.error("JOB FAILED!");
                }
                log.info("========================================");
            }
        };
    }

    /**
     * STEP LISTENER - Monitors step execution
     */
    @Bean
    public StepExecutionListener stepExecutionListener() {
        return new StepExecutionListener() {
            @Override
            public void beforeStep(StepExecution stepExecution) {
                log.info("Step '{}' starting...", stepExecution.getStepName());
            }

            @Override
            public ExitStatus afterStep(StepExecution stepExecution) {
                log.info("Step '{}' completed.", stepExecution.getStepName());
                log.info("Read: {}, Written: {}, Skipped: {}",
                        stepExecution.getReadCount(),
                        stepExecution.getWriteCount(),
                        stepExecution.getSkipCount());
                return stepExecution.getExitStatus();
            }
        };
    }
}

