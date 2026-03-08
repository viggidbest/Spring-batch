package com.demo.springbatch;

import com.demo.springbatch.config.BatchConfig;
import com.demo.springbatch.processor.EmployeeProcessor;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.*;
import org.springframework.batch.test.JobLauncherTestUtils;
import org.springframework.batch.test.context.SpringBatchTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.*;

/**
 * BatchJobTest - Demonstrates testing Spring Batch jobs
 *
 * Uses SpringBatchTest for:
 * 1. Testing complete jobs
 * 2. Testing individual steps
 * 3. Verifying job parameters and exit status
 */
@SpringBatchTest
@SpringBootTest
@ActiveProfiles("test")
class BatchJobTest {

    @Autowired
    private JobLauncherTestUtils jobLauncherTestUtils;

    @Autowired
    private Job importEmployeeJob;

    /**
     * Test the complete job execution
     */
    @Test
    void testImportEmployeeJob() throws Exception {
        // Given
        jobLauncherTestUtils.setJob(importEmployeeJob);

        JobParameters params = new JobParametersBuilder()
                .addString("jobId", "test-" + System.currentTimeMillis())
                .toJobParameters();

        // When
        JobExecution execution = jobLauncherTestUtils.launchJob(params);

        // Then
        assertEquals(BatchStatus.COMPLETED, execution.getStatus());
        assertEquals(ExitStatus.COMPLETED, execution.getExitStatus());
    }

    /**
     * Test individual step execution
     */
    @Test
    void testImportEmployeeStep() {
        // Given
        jobLauncherTestUtils.setJob(importEmployeeJob);

        // When
        JobExecution execution = jobLauncherTestUtils.launchStep("importEmployeeStep");

        // Then
        StepExecution stepExecution = execution.getStepExecutions().iterator().next();
        assertEquals(BatchStatus.COMPLETED, stepExecution.getStatus());
        assertTrue(stepExecution.getReadCount() > 0, "Should have read records");
        assertTrue(stepExecution.getWriteCount() > 0, "Should have written records");
    }
}

