package com.demo.springbatch.config;

import com.demo.springbatch.model.Order;
import com.demo.springbatch.model.OrderEntity;
import jakarta.persistence.EntityManagerFactory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.core.*;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.partition.support.Partitioner;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.item.ExecutionContext;
import org.springframework.batch.item.database.JpaItemWriter;
import org.springframework.batch.item.database.builder.JpaItemWriterBuilder;
import org.springframework.batch.item.file.FlatFileItemReader;
import org.springframework.batch.item.file.builder.FlatFileItemReaderBuilder;
import org.springframework.batch.item.file.mapping.BeanWrapperFieldSetMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.task.TaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.HashMap;
import java.util.Map;

/**
 * PartitioningConfig - Demonstrates Parallel Processing with Partitioning
 *
 * PARTITIONING CONCEPT:
 * - Splits data into multiple partitions
 * - Each partition is processed by a separate thread
 * - Enables parallel processing for large datasets
 *
 * This example partitions orders by REGION (NORTH, SOUTH, EAST, WEST)
 * Each partition processes orders for one region in parallel
 */
@Slf4j
@Configuration
@RequiredArgsConstructor
public class PartitioningConfig {

    private final EntityManagerFactory entityManagerFactory;

    // ==================== PARTITIONER ====================

    /**
     * PARTITIONER - Divides work into partitions
     *
     * Each partition gets its own ExecutionContext with:
     * - Partition name
     * - Region filter
     * - Start/end line numbers (for file-based partitioning)
     */
    @Bean
    public Partitioner regionPartitioner() {
        return gridSize -> {
            log.info("========================================");
            log.info("CREATING {} PARTITIONS BY REGION", gridSize);
            log.info("========================================");

            Map<String, ExecutionContext> partitions = new HashMap<>();

            // Define regions - each becomes a partition
            String[] regions = {"NORTH", "SOUTH", "EAST", "WEST"};

            for (int i = 0; i < regions.length; i++) {
                ExecutionContext context = new ExecutionContext();
                context.putString("region", regions[i]);
                context.putString("partitionName", "partition-" + regions[i]);

                String partitionKey = "partition" + i;
                partitions.put(partitionKey, context);

                log.info("Created partition: {} for region: {}", partitionKey, regions[i]);
            }

            return partitions;
        };
    }

    // ==================== TASK EXECUTOR ====================

    /**
     * TASK EXECUTOR - Provides threads for parallel execution
     *
     * Configuration:
     * - Core pool size: Number of concurrent threads
     * - Max pool size: Maximum threads under load
     * - Queue capacity: Tasks waiting when all threads busy
     */
    @Bean
    public TaskExecutor partitionTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(4);      // 4 parallel threads (one per region)
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(10);
        executor.setThreadNamePrefix("partition-thread-");
        executor.initialize();

        log.info("TaskExecutor created with {} threads", executor.getCorePoolSize());
        return executor;
    }

    // ==================== READER (Step-Scoped) ====================

    /**
     * PARTITION-AWARE READER
     *
     * NOTE: In a real scenario, you would filter data based on partition context.
     * For this demo, we read all data and let the processor handle region filtering.
     *
     * For production, consider:
     * - Database partitioning with WHERE clause
     * - Separate files per partition
     * - Line number ranges for file splitting
     */
    @Bean
    @org.springframework.batch.core.configuration.annotation.StepScope
    public FlatFileItemReader<Order>



    partitionedOrderReader(
            @org.springframework.beans.factory.annotation.Value("#{stepExecutionContext['region']}") String region) {

        log.info("Creating reader for region: {}", region);

        return new FlatFileItemReaderBuilder<Order>()
                .name("orderItemReader-" + region)
                .resource(new ClassPathResource("orders.csv"))
                .delimited()
                .names("orderId", "customerId", "customerName", "productName",
                       "quantity", "unitPrice", "orderDate", "region")
                .linesToSkip(1)
                .fieldSetMapper(new BeanWrapperFieldSetMapper<>() {{
                    setTargetType(Order.class);
                }})
                .build();
    }

    // ==================== PROCESSOR (Step-Scoped) ====================

    /**
     * PARTITION-AWARE PROCESSOR
     *
     * Filters orders by region and processes only matching records.
     * Returns null for non-matching records (skips them).
     */
    @Bean
    @org.springframework.batch.core.configuration.annotation.StepScope
    public OrderFilterProcessor partitionedOrderProcessor(
            @org.springframework.beans.factory.annotation.Value("#{stepExecutionContext['region']}") String region,
            @org.springframework.beans.factory.annotation.Value("#{stepExecutionContext['partitionName']}") String partitionName) {

        log.info("Creating processor for partition: {}, region: {}", partitionName, region);
        return new OrderFilterProcessor(region, partitionName);
    }

    /**
     * Custom processor that filters by region
     */
    public static class OrderFilterProcessor implements org.springframework.batch.item.ItemProcessor<Order, OrderEntity> {

        private final String targetRegion;
        private final String partitionName;

        public OrderFilterProcessor(String targetRegion, String partitionName) {
            this.targetRegion = targetRegion;
            this.partitionName = partitionName;
        }

        @Override
        public OrderEntity process(Order order) throws Exception {
            // Filter: Only process orders matching this partition's region
            if (!order.getRegion().equalsIgnoreCase(targetRegion)) {
                return null; // Skip - not for this partition
            }

            // Transform the order
            OrderEntity entity = new OrderEntity();
            entity.setOrderId(order.getOrderId());
            entity.setCustomerId(order.getCustomerId());
            entity.setCustomerName(order.getCustomerName());
            entity.setProductName(order.getProductName());

            int quantity = Integer.parseInt(order.getQuantity());
            double unitPrice = Double.parseDouble(order.getUnitPrice());

            entity.setQuantity(quantity);
            entity.setUnitPrice(unitPrice);
            entity.setTotalAmount(quantity * unitPrice);
            entity.setOrderDate(java.time.LocalDate.parse(order.getOrderDate()));
            entity.setRegion(order.getRegion());
            entity.setProcessedByPartition(partitionName);

            return entity;
        }
    }

    // ==================== WRITER ====================

    @Bean
    public JpaItemWriter<OrderEntity> orderWriter() {
        return new JpaItemWriterBuilder<OrderEntity>()
                .entityManagerFactory(entityManagerFactory)
                .build();
    }

    // ==================== WORKER STEP ====================

    /**
     * WORKER STEP - The actual processing step run by each partition
     *
     * Each partition thread executes this step independently
     */
    @Bean
    public Step orderProcessingWorkerStep(JobRepository jobRepository,
                                          PlatformTransactionManager transactionManager) {
        return new StepBuilder("orderProcessingWorkerStep", jobRepository)
                .<Order, OrderEntity>chunk(10, transactionManager)
                .reader(partitionedOrderReader(null))  // Region injected at runtime
                .processor(partitionedOrderProcessor(null, null))  // Injected at runtime
                .writer(orderWriter())
                .listener(partitionStepListener())
                .build();
    }

    // ==================== MANAGER STEP (PARTITIONED) ====================

    /**
     * MANAGER STEP - Orchestrates the partitioned execution
     *
     * The manager step:
     * 1. Calls the partitioner to create partitions
     * 2. Assigns each partition to a thread
     * 3. Monitors completion of all partitions
     */
    @Bean
    public Step orderProcessingManagerStep(JobRepository jobRepository,
                                           Step orderProcessingWorkerStep) {
        return new StepBuilder("orderProcessingManagerStep", jobRepository)
                .partitioner("orderProcessingWorkerStep", regionPartitioner())
                .step(orderProcessingWorkerStep)
                .gridSize(4)  // Number of partitions (4 regions)
                .taskExecutor(partitionTaskExecutor())
                .build();
    }

    // ==================== JOB ====================

    /**
     * PARTITIONED JOB - Main job demonstrating partitioning
     */
    @Bean
    public Job partitionedOrderJob(JobRepository jobRepository,
                                   Step orderProcessingManagerStep) {
        return new JobBuilder("partitionedOrderJob", jobRepository)
                .listener(partitionJobListener())
                .start(orderProcessingManagerStep)
                .build();
    }

    // ==================== LISTENERS ====================

    @Bean
    public JobExecutionListener partitionJobListener() {
        return new JobExecutionListener() {
            private long startTime;

            @Override
            public void beforeJob(JobExecution jobExecution) {
                startTime = System.currentTimeMillis();
                log.info("╔══════════════════════════════════════════════════════════╗");
                log.info("║     PARTITIONED JOB STARTED: {}      ║", jobExecution.getJobInstance().getJobName());
                log.info("║     Processing orders in PARALLEL by REGION              ║");
                log.info("╚══════════════════════════════════════════════════════════╝");
            }

            @Override
            public void afterJob(JobExecution jobExecution) {
                long duration = System.currentTimeMillis() - startTime;
                log.info("╔══════════════════════════════════════════════════════════╗");
                log.info("║     PARTITIONED JOB COMPLETED                            ║");
                log.info("║     Status: {}                                     ║", jobExecution.getStatus());
                log.info("║     Duration: {} ms                                  ║", duration);
                log.info("║     Check 'processed_by_partition' column in DB          ║");
                log.info("╚══════════════════════════════════════════════════════════╝");
            }
        };
    }

    @Bean
    public StepExecutionListener partitionStepListener() {
        return new StepExecutionListener() {
            @Override
            public void beforeStep(StepExecution stepExecution) {
                String partition = stepExecution.getExecutionContext().getString("partitionName", "unknown");
                log.info("[{}] Starting partition processing...", partition);
            }

            @Override
            public ExitStatus afterStep(StepExecution stepExecution) {
                String partition = stepExecution.getExecutionContext().getString("partitionName", "unknown");
                log.info("[{}] Completed - Read: {}, Written: {}, Skipped: {}",
                        partition,
                        stepExecution.getReadCount(),
                        stepExecution.getWriteCount(),
                        stepExecution.getSkipCount());
                return stepExecution.getExitStatus();
            }
        };
    }
}

