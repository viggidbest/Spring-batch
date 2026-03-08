package com.demo.springbatch.controller;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.core.*;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.*;

/**
 * JobController - REST API for triggering batch jobs
 *
 * Demonstrates how to:
 * 1. Trigger jobs via HTTP endpoints
 * 2. Pass parameters to jobs dynamically
 * 3. Return job execution status
 * 4. Handle errors gracefully
 */
@Slf4j
@RestController
@RequestMapping("/api/jobs")
@RequiredArgsConstructor
public class JobController {

    private final JobLauncher jobLauncher;
    private final Job importEmployeeJob;
    private final Job taskletDemoJob;
    private final Job partitionedOrderJob;
    private final Job errorHandlingDemoJob;

    // ==================== SCENARIO 1: SIMPLE CHUNK PROCESSING ====================

    /**
     * Trigger the employee import job with optional dynamic parameters
     *
     * GET /api/jobs/import
     * GET /api/jobs/import?filePath=employees.csv&date=2026-03-01
     */
    @GetMapping("/import")
    public ResponseEntity<Map<String, Object>> runImportJob(
            @RequestParam(defaultValue = "employees.csv") String filePath,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {

        try {
            JobParametersBuilder paramsBuilder = new JobParametersBuilder()
                    .addString("jobId", String.valueOf(System.currentTimeMillis()))
                    .addString("filePath", filePath);

            // Demonstrate dynamic date parameter
            if (date != null) {
                paramsBuilder.addLocalDate("processDate", date);
            } else {
                paramsBuilder.addLocalDate("processDate", LocalDate.now());
            }

            JobParameters params = paramsBuilder.toJobParameters();
            log.info("Starting Import Job with parameters: filePath={}, date={}", filePath, date);

            JobExecution execution = jobLauncher.run(importEmployeeJob, params);
            return buildResponse(execution, "Import Employee Job", params);

        } catch (Exception e) {
            return buildErrorResponse(e);
        }
    }

    // ==================== SCENARIO 2: TASKLET PROCESSING ====================

    /**
     * Trigger the tasklet demo job
     *
     * GET /api/jobs/tasklet
     * GET /api/jobs/tasklet?recipient=team@company.com
     */
    @GetMapping("/tasklet")
    public ResponseEntity<Map<String, Object>> runTaskletJob(
            @RequestParam(defaultValue = "admin@company.com") String recipient) {

        try {
            JobParameters params = new JobParametersBuilder()
                    .addString("jobId", String.valueOf(System.currentTimeMillis()))
                    .addString("recipient", recipient)
                    .toJobParameters();

            log.info("Starting Tasklet Job with recipient: {}", recipient);
            JobExecution execution = jobLauncher.run(taskletDemoJob, params);
            return buildResponse(execution, "Tasklet Demo Job", params);

        } catch (Exception e) {
            return buildErrorResponse(e);
        }
    }

    // ==================== SCENARIO 3: PARTITIONED PARALLEL PROCESSING ====================

    /**
     * Trigger the PARTITIONED order processing job
     *
     * GET /api/jobs/partitioned
     *
     * This job processes orders in PARALLEL by region (NORTH, SOUTH, EAST, WEST)
     */
    @GetMapping("/partitioned")
    public ResponseEntity<Map<String, Object>> runPartitionedJob() {
        try {
            JobParameters params = new JobParametersBuilder()
                    .addString("jobId", String.valueOf(System.currentTimeMillis()))
                    .toJobParameters();

            log.info("Starting Partitioned Job - 4 parallel threads by region");
            JobExecution execution = jobLauncher.run(partitionedOrderJob, params);
            return buildResponse(execution, "Partitioned Order Job (4 parallel regions)", params);

        } catch (Exception e) {
            return buildErrorResponse(e);
        }
    }

    // ==================== SCENARIO 4: ERROR HANDLING DEMO ====================

    /**
     * Trigger the error handling demo job
     *
     * GET /api/jobs/error-demo
     * GET /api/jobs/error-demo?skipLimit=10&retryLimit=3
     *
     * This job demonstrates:
     * - Skip logic for bad records
     * - Retry logic for transient failures
     * - Skip listeners for logging skipped items
     */
    @GetMapping("/error-demo")
    public ResponseEntity<Map<String, Object>> runErrorHandlingJob(
            @RequestParam(defaultValue = "5") int skipLimit,
            @RequestParam(defaultValue = "3") int retryLimit) {

        try {
            JobParameters params = new JobParametersBuilder()
                    .addString("jobId", String.valueOf(System.currentTimeMillis()))
                    .addLong("skipLimit", (long) skipLimit)
                    .addLong("retryLimit", (long) retryLimit)
                    .toJobParameters();

            log.info("Starting Error Handling Demo - skipLimit={}, retryLimit={}", skipLimit, retryLimit);
            JobExecution execution = jobLauncher.run(errorHandlingDemoJob, params);

            // Include skip/retry statistics in response
            Map<String, Object> response = buildResponseMap(execution, "Error Handling Demo Job", params);

            // Add step-level statistics
            for (StepExecution stepExecution : execution.getStepExecutions()) {
                response.put("readCount", stepExecution.getReadCount());
                response.put("writeCount", stepExecution.getWriteCount());
                response.put("skipCount", stepExecution.getSkipCount());
                response.put("rollbackCount", stepExecution.getRollbackCount());
            }

            return ResponseEntity.ok(response);

        } catch (Exception e) {
            return buildErrorResponse(e);
        }
    }

    // ==================== SCENARIO 5: RUN ALL JOBS SEQUENTIALLY ====================

    /**
     * Run all demo jobs sequentially
     *
     * GET /api/jobs/run-all
     *
     * Useful for demonstrating all scenarios in one go
     */
    @GetMapping("/run-all")
    public ResponseEntity<Map<String, Object>> runAllJobs() {
        Map<String, Object> results = new LinkedHashMap<>();
        List<Map<String, Object>> jobResults = new ArrayList<>();

        try {
            log.info("========================================");
            log.info("RUNNING ALL DEMO SCENARIOS");
            log.info("========================================");

            // Job 1: Import
            log.info("\n>>> Scenario 1: Chunk Processing");
            JobExecution exec1 = jobLauncher.run(importEmployeeJob,
                    createParams("source", "employees.csv"));
            jobResults.add(createJobResult("1. Chunk Processing (Import)", exec1));

            // Job 2: Tasklet
            log.info("\n>>> Scenario 2: Tasklet Processing");
            JobExecution exec2 = jobLauncher.run(taskletDemoJob,
                    createParams("recipient", "demo@company.com"));
            jobResults.add(createJobResult("2. Tasklet Processing", exec2));

            // Job 3: Partitioned
            log.info("\n>>> Scenario 3: Partitioned Processing");
            JobExecution exec3 = jobLauncher.run(partitionedOrderJob,
                    createParams("mode", "parallel"));
            jobResults.add(createJobResult("3. Partitioned Processing (4 threads)", exec3));

            // Job 4: Error Handling
            log.info("\n>>> Scenario 4: Error Handling");
            JobExecution exec4 = jobLauncher.run(errorHandlingDemoJob,
                    createParams("demo", "error-handling"));
            jobResults.add(createJobResult("4. Error Handling Demo", exec4));

            log.info("========================================");
            log.info("ALL SCENARIOS COMPLETED");
            log.info("========================================");

            results.put("message", "All scenarios completed");
            results.put("totalJobs", jobResults.size());
            results.put("jobs", jobResults);

            return ResponseEntity.ok(results);

        } catch (Exception e) {
            results.put("error", e.getMessage());
            results.put("completedJobs", jobResults);
            return ResponseEntity.internalServerError().body(results);
        }
    }

    // ==================== SCENARIO 6: JOB STATUS CHECK ====================

    /**
     * Get information about available jobs
     *
     * GET /api/jobs/info
     */
    @GetMapping("/info")
    public ResponseEntity<Map<String, Object>> getJobInfo() {
        Map<String, Object> info = new LinkedHashMap<>();

        List<Map<String, String>> endpoints = new ArrayList<>();
        endpoints.add(createEndpointInfo("GET /api/jobs/import",
                "Chunk processing - reads CSV, transforms, writes to DB",
                "?filePath=custom.csv&date=2026-03-01"));
        endpoints.add(createEndpointInfo("GET /api/jobs/tasklet",
                "Tasklet processing - validation, cleanup, notification steps",
                "?recipient=team@company.com"));
        endpoints.add(createEndpointInfo("GET /api/jobs/partitioned",
                "Parallel processing - 4 threads process 4 regions",
                ""));
        endpoints.add(createEndpointInfo("GET /api/jobs/error-demo",
                "Error handling - skip/retry with bad records",
                "?skipLimit=10&retryLimit=3"));
        endpoints.add(createEndpointInfo("GET /api/jobs/run-all",
                "Run all scenarios sequentially",
                ""));

        info.put("application", "Spring Batch Demo");
        info.put("endpoints", endpoints);
        info.put("database", "PostgreSQL - batchdb");
        info.put("tables", Arrays.asList("employees", "orders", "batch_job_execution", "batch_step_execution"));

        return ResponseEntity.ok(info);
    }

    // ==================== HELPER METHODS ====================

    private JobParameters createParams(String key, String value) {
        return new JobParametersBuilder()
                .addString("jobId", String.valueOf(System.currentTimeMillis()))
                .addString(key, value)
                .toJobParameters();
    }

    private Map<String, Object> createJobResult(String name, JobExecution execution) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("name", name);
        result.put("status", execution.getStatus().toString());
        result.put("duration", calculateDuration(execution));
        return result;
    }

    private Map<String, String> createEndpointInfo(String endpoint, String description, String params) {
        Map<String, String> info = new LinkedHashMap<>();
        info.put("endpoint", endpoint);
        info.put("description", description);
        if (!params.isEmpty()) {
            info.put("optionalParams", params);
        }
        return info;
    }

    private String calculateDuration(JobExecution execution) {
        if (execution.getStartTime() != null && execution.getEndTime() != null) {
            long millis = java.time.Duration.between(execution.getStartTime(), execution.getEndTime()).toMillis();
            return millis + " ms";
        }
        return "N/A";
    }

    private ResponseEntity<Map<String, Object>> buildResponse(JobExecution execution, String description, JobParameters params) {
        return ResponseEntity.ok(buildResponseMap(execution, description, params));
    }

    private Map<String, Object> buildResponseMap(JobExecution execution, String description, JobParameters params) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("job", description);
        response.put("executionId", execution.getId());
        response.put("status", execution.getStatus().toString());
        response.put("startTime", execution.getStartTime());
        response.put("endTime", execution.getEndTime());
        response.put("duration", calculateDuration(execution));
        response.put("parameters", params.getParameters());

        log.info("Job '{}' completed with status: {}", description, execution.getStatus());
        return response;
    }

    private ResponseEntity<Map<String, Object>> buildErrorResponse(Exception e) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("error", e.getMessage());
        response.put("type", e.getClass().getSimpleName());
        response.put("timestamp", java.time.LocalDateTime.now());

        log.error("Job execution failed", e);
        return ResponseEntity.internalServerError().body(response);
    }
}

