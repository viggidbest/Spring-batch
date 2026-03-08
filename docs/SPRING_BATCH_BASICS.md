# Spring Batch - Quick Reference Guide

## What is Spring Batch?
A framework for processing **large volumes of data** in **batch mode** (not real-time).

**Use Cases:**
- CSV/XML file processing
- Data migration between databases
- ETL (Extract, Transform, Load) operations
- Report generation
- Nightly data processing jobs

---

## Core Concepts

### 1. JOB
The **entire batch process**. A Job contains one or more Steps.

```java
@Bean
public Job importEmployeeJob(JobRepository jobRepository, Step importEmployeeStep) {
    return new JobBuilder("importEmployeeJob", jobRepository)
            .listener(jobExecutionListener())
            .start(importEmployeeStep)
            .build();
}
```

**Multiple Steps:**
```java
.start(step1)
.next(step2)
.next(step3)
.build();
```

---

### 2. STEP
A **single phase** of a Job. Two types:

| Type | Use Case |
|------|----------|
| **Chunk-based** | Process large data in batches (read → process → write) |
| **Tasklet** | Single operation (cleanup, send email, validation) |

**Chunk-based Step:**
```java
@Bean
public Step importEmployeeStep(JobRepository jobRepository,
                                PlatformTransactionManager transactionManager) {
    return new StepBuilder("importEmployeeStep", jobRepository)
            .<Employee, EmployeeEntity>chunk(10, transactionManager)  // Process 10 records at a time
            .reader(reader())
            .processor(processor())
            .writer(writer())
            .build();
}
```

**Tasklet Step:**
```java
@Bean
public Step cleanupStep(JobRepository jobRepository, PlatformTransactionManager transactionManager) {
    return new StepBuilder("cleanupStep", jobRepository)
            .tasklet((contribution, chunkContext) -> {
                // Do one thing
                log.info("Cleanup completed!");
                return RepeatStatus.FINISHED;
            }, transactionManager)
            .build();
}
```

---

### 3. CHUNK Processing
The heart of Spring Batch - processes data in **chunks** (batches).

```
┌─────────────────────────────────────────────────────────────┐
│                    CHUNK SIZE = 10                          │
├─────────────────────────────────────────────────────────────┤
│                                                             │
│   READER          PROCESSOR         WRITER                  │
│   ──────          ─────────         ──────                  │
│   Read 1    →    Process 1                                  │
│   Read 2    →    Process 2                                  │
│   Read 3    →    Process 3                                  │
│   ...            ...                                        │
│   Read 10   →    Process 10   →    Write ALL 10 at once     │
│                                                             │
│                    ↓ COMMIT TRANSACTION ↓                   │
│                                                             │
│   Read 11   →    Process 11                                 │
│   Read 12   →    Process 12                                 │
│   ...            ...                                        │
│   Read 20   →    Process 20   →    Write ALL 10 at once     │
│                                                             │
│                    ↓ COMMIT TRANSACTION ↓                   │
│                                                             │
└─────────────────────────────────────────────────────────────┘
```

---

### 4. READER
Reads data from a source (CSV, database, XML, etc.)

**CSV Reader:**
```java
@Bean
public FlatFileItemReader<Employee> reader() {
    return new FlatFileItemReaderBuilder<Employee>()
            .name("employeeItemReader")
            .resource(new ClassPathResource("employees.csv"))
            .delimited()
            .names("employeeId", "firstName", "lastName", "email", "department", "salary")
            .linesToSkip(1)  // Skip header
            .fieldSetMapper(new BeanWrapperFieldSetMapper<>() {{
                setTargetType(Employee.class);
            }})
            .build();
}
```

**Common Readers:**
| Reader | Source |
|--------|--------|
| `FlatFileItemReader` | CSV, TXT files |
| `JdbcCursorItemReader` | Database (JDBC) |
| `JpaPagingItemReader` | Database (JPA) |
| `JsonItemReader` | JSON files |
| `StaxEventItemReader` | XML files |

---

### 5. PROCESSOR
Transforms/validates data. **Optional** component.

```java
@Component
public class EmployeeProcessor implements ItemProcessor<Employee, EmployeeEntity> {
    
    @Override
    public EmployeeEntity process(Employee employee) throws Exception {
        // Validate
        if (employee.getSalary() < 0) {
            return null;  // Skip this record
        }
        
        // Transform
        EmployeeEntity entity = new EmployeeEntity();
        entity.setFullName(employee.getFirstName() + " " + employee.getLastName());
        entity.setSalary(employee.getSalary());
        entity.setTax(employee.getSalary() * 0.2);
        entity.setNetSalary(employee.getSalary() * 0.8);
        
        return entity;
    }
}
```

**Key Points:**
- Return `null` → Skip the record
- Throw exception → Error handling kicks in

---

### 6. WRITER
Writes processed data to destination (database, file, etc.)

**JPA Writer:**
```java
@Bean
public JpaItemWriter<EmployeeEntity> writer() {
    return new JpaItemWriterBuilder<EmployeeEntity>()
            .entityManagerFactory(entityManagerFactory)
            .build();
}
```

**Common Writers:**
| Writer | Destination |
|--------|-------------|
| `JpaItemWriter` | Database (JPA) |
| `JdbcBatchItemWriter` | Database (JDBC) |
| `FlatFileItemWriter` | CSV, TXT files |
| `JsonFileItemWriter` | JSON files |

---

## Error Handling

### Skip - Skip Bad Records
```java
.faultTolerant()
.skipLimit(10)                              // Max 10 skips
.skip(NumberFormatException.class)          // Skip on this exception
.skip(ValidationException.class)
```

### Retry - Retry Transient Errors
```java
.faultTolerant()
.retryLimit(3)                              // Retry up to 3 times
.retry(DeadlockLoserDataAccessException.class)
```

---

## Listeners

### Job Listener
```java
@Bean
public JobExecutionListener jobListener() {
    return new JobExecutionListener() {
        @Override
        public void beforeJob(JobExecution jobExecution) {
            log.info("Job Started: {}", jobExecution.getJobInstance().getJobName());
        }

        @Override
        public void afterJob(JobExecution jobExecution) {
            if (jobExecution.getStatus() == BatchStatus.COMPLETED) {
                log.info("Job Completed Successfully!");
            } else {
                log.error("Job Failed!");
            }
        }
    };
}
```

### Step Listener
```java
@Bean
public StepExecutionListener stepListener() {
    return new StepExecutionListener() {
        @Override
        public void beforeStep(StepExecution stepExecution) {
            log.info("Step Starting...");
        }

        @Override
        public ExitStatus afterStep(StepExecution stepExecution) {
            log.info("Read: {}, Written: {}, Skipped: {}",
                    stepExecution.getReadCount(),
                    stepExecution.getWriteCount(),
                    stepExecution.getSkipCount());
            return stepExecution.getExitStatus();
        }
    };
}
```

---

## Partitioning (Parallel Processing)

Split work into partitions and process in parallel using multiple threads.

```
┌─────────────────────────────────────────┐
│           Manager Step                  │
│          (Partitioner)                  │
└────────────────┬────────────────────────┘
                 │
     ┌───────────┼───────────┐
     │           │           │
     ▼           ▼           ▼
┌─────────┐ ┌─────────┐ ┌─────────┐
│Thread 1 │ │Thread 2 │ │Thread 3 │
│ NORTH   │ │ SOUTH   │ │ EAST    │
└─────────┘ └─────────┘ └─────────┘
```

**Key Components:**
- `Partitioner` - Divides work into partitions
- `TaskExecutor` - Provides threads
- `@StepScope` - Creates new instance per partition

---

## Database Tables (Auto-created)

| Table | Purpose |
|-------|---------|
| `BATCH_JOB_INSTANCE` | Unique job + parameters combination |
| `BATCH_JOB_EXECUTION` | Each run of a job |
| `BATCH_STEP_EXECUTION` | Each step execution |
| `BATCH_JOB_EXECUTION_PARAMS` | Job parameters |

---

## Job Status

| Status | Meaning |
|--------|---------|
| `STARTING` | Job is starting |
| `STARTED` | Job is running |
| `COMPLETED` | Job finished successfully |
| `FAILED` | Job failed |
| `STOPPED` | Job was stopped |
| `ABANDONED` | Job was abandoned |

---

## Quick Comparison

| Concept | Purpose | Example |
|---------|---------|---------|
| **Job** | Entire batch process | Import all employees |
| **Step** | Single phase of job | Read CSV → Write to DB |
| **Chunk** | Batch of records | 10 records at a time |
| **Tasklet** | Single task | Send email |
| **Reader** | Data source | Read from CSV |
| **Processor** | Transform data | Calculate tax |
| **Writer** | Data destination | Write to database |
| **Listener** | Monitor events | Log on complete |
| **Partitioner** | Split for parallel | By region |

---

## Minimal Configuration

```java
@Configuration
@RequiredArgsConstructor
public class BatchConfig {

    private final EntityManagerFactory entityManagerFactory;

    @Bean
    public FlatFileItemReader<Employee> reader() { /* ... */ }

    @Bean
    public ItemProcessor<Employee, EmployeeEntity> processor() { /* ... */ }

    @Bean
    public JpaItemWriter<EmployeeEntity> writer() { /* ... */ }

    @Bean
    public Step myStep(JobRepository jobRepository, PlatformTransactionManager txManager) {
        return new StepBuilder("myStep", jobRepository)
                .<Employee, EmployeeEntity>chunk(10, txManager)
                .reader(reader())
                .processor(processor())
                .writer(writer())
                .build();
    }

    @Bean
    public Job myJob(JobRepository jobRepository, Step myStep) {
        return new JobBuilder("myJob", jobRepository)
                .start(myStep)
                .build();
    }
}
```

---

## Dependencies (pom.xml)

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-batch</artifactId>
</dependency>
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-data-jpa</artifactId>
</dependency>
```

---

## Run a Job via REST API

```java
@RestController
@RequestMapping("/api/jobs")
public class JobController {

    @Autowired
    private JobLauncher jobLauncher;
    
    @Autowired
    private Job importEmployeeJob;

    @GetMapping("/import")
    public String runJob() throws Exception {
        JobParameters params = new JobParametersBuilder()
                .addLong("time", System.currentTimeMillis())
                .toJobParameters();
        
        jobLauncher.run(importEmployeeJob, params);
        return "Job started!";
    }
}
```

---

## Key Takeaways

1. **Job** = Container for Steps
2. **Step** = Chunk-based (read-process-write) OR Tasklet (single task)
3. **Chunk** = Process N records, then commit
4. **Skip/Retry** = Error handling
5. **Listeners** = Monitor job/step events
6. **Partitioning** = Parallel processing

---

*Generated for Spring Batch Demo Project*

