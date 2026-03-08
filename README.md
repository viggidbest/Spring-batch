# Spring Batch Demo Project

## 🎯 Training Session: Spring Batch in 1 Hour

This project demonstrates core Spring Batch concepts for batch processing with PostgreSQL and Partitioning.

---

## 📁 Project Structure

```
src/main/java/com/demo/springbatch/
├── SpringBatchDemoApplication.java    # Main application
├── config/
│   ├── BatchConfig.java               # Job & Step configuration (Chunk processing)
│   ├── TaskletConfig.java             # Tasklet-based processing
│   ├── PartitioningConfig.java        # ⭐ PARTITIONING DEMO (Parallel processing)
│   ├── ErrorHandlingConfig.java       # ⭐ ERROR HANDLING DEMO (Skip/Retry)
│   └── JobRunner.java                 # Startup message with endpoints
├── controller/
│   └── JobController.java             # REST API for triggering jobs
├── model/
│   ├── Employee.java                  # Employee input DTO
│   ├── EmployeeEntity.java            # Employee database entity
│   ├── Order.java                     # Order input DTO (Partitioning)
│   └── OrderEntity.java               # Order database entity (Partitioning)
└── processor/
    ├── EmployeeProcessor.java         # Employee transformation
    └── OrderProcessor.java            # Order transformation (Partitioning)

src/main/resources/
├── application.properties             # PostgreSQL configuration
├── employees.csv                      # Employee data (15 records)
├── employees_with_errors.csv          # ⭐ Employee data WITH ERRORS (for skip demo)
└── orders.csv                         # ⭐ Order data (100 records, 4 regions)
```

---

## 🐘 PostgreSQL Setup

### 1. Create Database
```sql
CREATE DATABASE batchdb;
```

### 2. Update Connection (if needed)
Edit `src/main/resources/application.properties`:
```properties
spring.datasource.url=jdbc:postgresql://localhost:5432/batchdb
spring.datasource.username=postgres
spring.datasource.password=postgres
```

### 3. Tables (Auto-created by Hibernate)
- `employees` - Employee records
- `orders` - Order records with `processed_by_partition` column
- `batch_*` - Spring Batch metadata tables

---

## 🚀 Running the Application

### Option 1: Using Maven
```bash
mvn spring-boot:run
```

### Option 2: Using IDE
Run `SpringBatchDemoApplication.java`

---

## 📊 What Happens When You Run

The application starts and displays available REST endpoints. **No jobs run automatically** - you trigger them via REST API.

### Job 1: Import Employee Job (Simple Chunk Processing)
- Reads 15 employees from `employees.csv`
- Processes each record (combines name, calculates tax)
- Writes to PostgreSQL `employees` table

### Job 2: Tasklet Demo Job (Multi-Step Tasklets)
- Step 1: Validation tasklet
- Step 2: Cleanup tasklet
- Step 3: Notification tasklet

### Job 3: ⭐ Partitioned Order Job (PARALLEL Processing)
- Partitions 100 orders by REGION (NORTH, SOUTH, EAST, WEST)
- **4 threads process 4 regions in PARALLEL**
- Each record shows which partition processed it

### Job 4: ⭐ Error Handling Demo Job
- Reads `employees_with_errors.csv` with intentional bad data
- **Skips** records with missing IDs or invalid salaries
- **Logs** all skipped records via SkipListener
- **Sends notifications** on job completion/failure

---

## 🌐 REST API Endpoints

| Endpoint | Description | Parameters |
|----------|-------------|------------|
| `GET /api/jobs/info` | List all available endpoints | - |
| `GET /api/jobs/import` | Chunk processing demo | `?filePath=...&date=2026-03-01` |
| `GET /api/jobs/tasklet` | Tasklet processing demo | `?recipient=email@test.com` |
| `GET /api/jobs/partitioned` | Parallel partitioned processing | - |
| `GET /api/jobs/error-demo` | ⭐ Skip/Retry error handling | `?skipLimit=10&retryLimit=3` |
| `GET /api/jobs/run-all` | Run all scenarios sequentially | - |

### Example Calls:
```bash
# Simple import
curl http://localhost:8080/api/jobs/import

# Import with dynamic parameters
curl "http://localhost:8080/api/jobs/import?filePath=custom.csv&date=2026-03-01"

# Error handling with custom limits
curl "http://localhost:8080/api/jobs/error-demo?skipLimit=10&retryLimit=3"

# Run all demos
curl http://localhost:8080/api/jobs/run-all
```
- Step 2: Cleanup tasklet
- Step 3: Notification tasklet

### Job 3: ⭐ Partitioned Order Job (PARALLEL Processing)
- Partitions 100 orders by REGION (NORTH, SOUTH, EAST, WEST)
- **4 threads process 4 regions in PARALLEL**
- Each record shows which partition processed it
- Demonstrates scalable batch processing

---

## 🌐 REST API Endpoints

| Endpoint | Description |
|----------|-------------|
| `GET /api/jobs/import` | Run employee import job |
| `GET /api/jobs/tasklet` | Run tasklet demo job |
| `GET /api/jobs/partitioned` | ⭐ Run partitioned order job (PARALLEL) |

---

## 🔄 Partitioning Explained

### What is Partitioning?
Partitioning splits a large dataset into smaller chunks that can be processed **in parallel** by multiple threads.

### How It Works (PartitioningConfig.java)

```
                    ┌─────────────────────┐
                    │   MANAGER STEP      │
                    │   (Orchestrator)    │
                    └─────────┬───────────┘
                              │
              ┌───────────────┼───────────────┐
              │               │               │
    ┌─────────▼─────┐ ┌───────▼───────┐ ┌─────▼─────────┐
    │ Partition 0   │ │ Partition 1   │ │ Partition 2   │ ...
    │ NORTH Region  │ │ SOUTH Region  │ │ EAST Region   │
    │ Thread-1      │ │ Thread-2      │ │ Thread-3      │
    └───────────────┘ └───────────────┘ └───────────────┘
```

### Key Components:

1. **Partitioner** - Divides work into partitions
   ```java
   @Bean
   public Partitioner regionPartitioner() {
       // Creates 4 partitions: NORTH, SOUTH, EAST, WEST
   }
   ```

2. **TaskExecutor** - Provides thread pool for parallel execution
   ```java
   executor.setCorePoolSize(4); // 4 parallel threads
   ```

3. **Worker Step** - Actual processing logic (runs in each thread)

4. **Manager Step** - Coordinates all partitions
   ```java
   .partitioner("workerStep", partitioner)
   .gridSize(4)
   .taskExecutor(taskExecutor)
   ```

### Verify Partitioning in PostgreSQL:
```sql
-- See which partition processed each order
SELECT region, processed_by_partition, COUNT(*) 
FROM orders 
GROUP BY region, processed_by_partition;
```

---

## 🛡️ Error Handling & Robustness

A production batch system must handle failures gracefully. See `ErrorHandlingConfig.java`.

### Skip Logic
Skip bad records and continue processing:
```java
.faultTolerant()
.skipLimit(10)                              // Max records to skip
.skip(FlatFileParseException.class)         // Malformed CSV lines
.skip(NumberFormatException.class)          // Invalid numbers
.skip(IllegalArgumentException.class)       // Validation errors
```

### Retry Logic
Retry transient failures (deadlocks, timeouts):
```java
.retryLimit(3)                              // Max retry attempts
.retry(TransientDataAccessException.class)  // Retry on DB errors
```

### Skip Listener
Log all skipped records for audit:
```java
@Bean
public SkipListener<Employee, EmployeeEntity> skipListener() {
    return new SkipListener<>() {
        @Override
        public void onSkipInRead(Throwable t) {
            log.error("SKIP IN READ: {}", t.getMessage());
        }
        @Override
        public void onSkipInProcess(Employee item, Throwable t) {
            log.error("SKIP IN PROCESS: {} - {}", item.getEmployeeId(), t.getMessage());
        }
        @Override
        public void onSkipInWrite(EmployeeEntity item, Throwable t) {
            log.error("SKIP IN WRITE: {} - {}", item.getFullName(), t.getMessage());
        }
    };
}
```

### Job Listener (Notifications)
Send alerts on completion/failure:
```java
@Override
public void afterJob(JobExecution jobExecution) {
    if (jobExecution.getStatus() == BatchStatus.COMPLETED) {
        // Send success email/Slack
        emailService.send("Job completed successfully");
    } else if (jobExecution.getStatus() == BatchStatus.FAILED) {
        // Send failure alert to on-call
        slackService.postMessage("#incidents", "@oncall Job failed!");
        pagerDutyService.trigger("batch-failure");
    }
}
```

### Test Data with Errors
The file `employees_with_errors.csv` contains:
- Records with missing Employee ID (will be skipped)
- Records with `INVALID` salary (will be skipped)
- Valid records (will be processed)

---

## 🔑 Key Concepts Demonstrated

### 1. Core Components
- **Job:** Complete batch process
- **Step:** Independent phase
- **ItemReader:** Reads from CSV
- **ItemProcessor:** Transforms data
- **ItemWriter:** Writes to database

### 2. Processing Models
- **Chunk Processing:** Read-Process-Write in batches (BatchConfig.java)
- **Tasklet Processing:** Single operation per step (TaskletConfig.java)
- **⭐ Partitioning:** Parallel processing (PartitioningConfig.java)

### 3. Error Handling
- Skip policy (up to 5 failures allowed)
- Fault tolerance configuration

### 4. Listeners
- JobExecutionListener
- StepExecutionListener

### 5. Job Parameters
- Passing runtime parameters
- Unique job instances

---

## 📝 Talking Points for Session

### Chunk Processing (BatchConfig.java)
```java
.<Employee, EmployeeEntity>chunk(10, transactionManager)
.reader(reader())
.processor(employeeProcessor)
.writer(writer())
```
- Chunk size = 10 (processes 10 records, then commits)
- Transaction per chunk

### Tasklet Processing (TaskletConfig.java)
```java
.tasklet((contribution, chunkContext) -> {
    // Single operation
    return RepeatStatus.FINISHED;
}, transactionManager)
```
- For simple, non-chunk operations
- Returns FINISHED or CONTINUABLE

### ⭐ Partitioning (PartitioningConfig.java)
```java
// 1. Define partitioner
@Bean
public Partitioner regionPartitioner() {
    return gridSize -> {
        Map<String, ExecutionContext> partitions = new HashMap<>();
        // Create partition for each region
        return partitions;
    };
}

// 2. Configure parallel execution
@Bean
public Step managerStep() {
    return new StepBuilder("managerStep", jobRepository)
        .partitioner("workerStep", regionPartitioner())
        .step(workerStep)
        .gridSize(4)                    // 4 partitions
        .taskExecutor(taskExecutor())   // Thread pool
        .build();
}
```

### Skip & Retry
```java
.faultTolerant()
.skipLimit(5)
.skip(Exception.class)
```

---

## 🗄️ PostgreSQL Queries for Demo

```sql
-- View imported employees with calculated tax
SELECT employee_id, full_name, salary, tax, net_salary FROM employees;

-- View orders processed by partitions
SELECT * FROM orders ORDER BY region;

-- ⭐ Verify parallel processing - each region processed by different partition
SELECT region, processed_by_partition, COUNT(*) as record_count
FROM orders 
GROUP BY region, processed_by_partition
ORDER BY region;

-- View batch job execution history
SELECT job_name, status, start_time, end_time 
FROM batch_job_execution bje
JOIN batch_job_instance bji ON bje.job_instance_id = bji.job_instance_id
ORDER BY start_time DESC;

-- View step execution details
SELECT step_name, status, read_count, write_count, commit_count
FROM batch_step_execution
ORDER BY start_time DESC;
```

---

## 🧪 Running Tests

```bash
mvn test
```

---

## 📚 Next Steps (Advanced Topics)

1. **Remote Chunking** - Distributed processing across nodes
2. **Job Scheduling** - Using @Scheduled or Quartz
3. **Database Partitioning** - Split by ID range or hash
4. **Async Processing** - AsyncItemProcessor/Writer
5. **Job Restart** - Checkpointing and recovery

---

## 💡 Tips for Demo

1. **Start PostgreSQL** and create `batchdb` database
2. **Run the application** - watch console logs for parallel execution
3. **Query PostgreSQL**:
   - Show `employees` table
   - Show `orders` table with `processed_by_partition`
   - Highlight that 4 regions were processed in parallel
4. **Use REST API** to trigger jobs again
5. **Walk through PartitioningConfig.java** explaining each component

Good luck with your session! 🎉

