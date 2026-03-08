# 📚 Teaching Guide: Import Employee Job (`/api/jobs/import`)

## Complete Flow Diagram

```
┌──────────────────────────────────────────────────────────────────────────────────────┐
│                              SPRING BATCH ARCHITECTURE                                │
└──────────────────────────────────────────────────────────────────────────────────────┘

   HTTP Request                                                        
   GET /api/jobs/import?filePath=employees.csv&date=2026-03-01         
          │                                                             
          ▼                                                             
┌─────────────────────┐                                                 
│   JobController     │  ◄── Entry point (REST API)                     
│   (REST Endpoint)   │                                                 
└─────────┬───────────┘                                                 
          │                                                             
          │ 1. Create JobParameters                                     
          │ 2. Call jobLauncher.run()                                   
          ▼                                                             
┌─────────────────────┐      ┌─────────────────────┐                    
│    JobLauncher      │─────►│    JobRepository    │                    
│ (Starts the job)    │      │ (Stores metadata)   │                    
└─────────┬───────────┘      │ - Job status        │                    
          │                  │ - Step progress     │                    
          ▼                  │ - Restart info      │                    
┌─────────────────────┐      └─────────────────────┘                    
│        JOB          │                                                 
│  "importEmployeeJob"│                                                 
│                     │                                                 
│  ┌───────────────┐  │                                                 
│  │ JobListener   │  │  ◄── beforeJob() / afterJob()                   
│  │ (Monitoring)  │  │                                                 
│  └───────────────┘  │                                                 
└─────────┬───────────┘                                                 
          │                                                             
          ▼                                                             
┌─────────────────────┐                                                 
│       STEP          │                                                 
│"importEmployeeStep" │                                                 
│                     │                                                 
│  ┌───────────────┐  │                                                 
│  │ StepListener  │  │  ◄── beforeStep() / afterStep()                 
│  └───────────────┘  │                                                 
└─────────┬───────────┘                                                 
          │                                                             
          ▼                                                             
┌──────────────────────────────────────────────────────────────────────┐
│                      CHUNK PROCESSING (Size: 10)                      │
│                                                                       │
│   ┌─────────────┐      ┌─────────────┐      ┌─────────────┐          │
│   │   READER    │─────►│  PROCESSOR  │─────►│   WRITER    │          │
│   │             │      │             │      │             │          │
│   │ CSV File    │      │ Transform   │      │ Database    │          │
│   │ employees   │      │ Employee →  │      │ JPA/        │          │
│   │ .csv        │      │ EmployeeEn  │      │ PostgreSQL  │          │
│   │             │      │ tity        │      │             │          │
│   └─────────────┘      └─────────────┘      └─────────────┘          │
│                                                                       │
│   Read 10 records ──► Process each ──► Write batch ──► COMMIT        │
│   Read 10 more    ──► Process each ──► Write batch ──► COMMIT        │
│   ... until EOF                                                       │
└──────────────────────────────────────────────────────────────────────┘
```

---

## 🎯 What to Show (Step by Step)

### STEP 1: The REST Endpoint (JobController.java)

**File:** `JobController.java` (Lines 37-62)

**Show them:**
```java
@GetMapping("/import")
public ResponseEntity<Map<String, Object>> runImportJob(
        @RequestParam(defaultValue = "employees.csv") String filePath,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
    
    // 1. Build Job Parameters - these make each job run UNIQUE
    JobParametersBuilder paramsBuilder = new JobParametersBuilder()
            .addString("jobId", String.valueOf(System.currentTimeMillis()))
            .addString("filePath", filePath);
    
    if (date != null) {
        paramsBuilder.addLocalDate("processDate", date);
    }
    
    // 2. Launch the job
    JobExecution execution = jobLauncher.run(importEmployeeJob, params);
    
    // 3. Return the result
    return buildResponse(execution, "Import Employee Job", params);
}
```

**Key Teaching Points:**
| Concept | Explanation |
|---------|-------------|
| `@RequestParam` | Dynamic parameters passed at runtime |
| `JobParameters` | Makes each job instance unique. Same params = won't run again |
| `jobLauncher.run()` | Starts the job and waits for completion |
| `JobExecution` | Contains status, start/end time, exit code |

**Demo:** Show what happens if you call the same endpoint twice with identical parameters!

---

### STEP 2: The Job Configuration (BatchConfig.java)

**File:** `BatchConfig.java` (Lines 90-95)

**Show them:**
```java
@Bean
public Job importEmployeeJob(JobRepository jobRepository, Step importEmployeeStep) {
    return new JobBuilder("importEmployeeJob", jobRepository)
            .listener(jobExecutionListener())  // Monitoring
            .start(importEmployeeStep)         // First (and only) step
            .build();
}
```

**Key Teaching Points:**
| Concept | Explanation |
|---------|-------------|
| `Job` | Container for steps. Has a unique name. |
| `JobRepository` | Stores execution metadata (auto-configured by Spring Boot) |
| `.listener()` | Hooks for before/after job events |
| `.start()` | First step to execute |

**Advanced:** Show `.next()` for multiple steps, `.on()` for conditional flow

---

### STEP 3: The Step Configuration (BatchConfig.java)

**File:** `BatchConfig.java` (Lines 72-86)

**Show them:**
```java
@Bean
public Step importEmployeeStep(JobRepository jobRepository,
                                PlatformTransactionManager transactionManager) {
    return new StepBuilder("importEmployeeStep", jobRepository)
            .<Employee, EmployeeEntity>chunk(10, transactionManager)  // ⭐ CHUNK SIZE
            .reader(reader())                    // Read from CSV
            .processor(employeeProcessor)        // Transform
            .writer(writer())                    // Write to DB
            .faultTolerant()                     // Enable error handling
            .skipLimit(5)                        // Skip up to 5 bad records
            .skip(Exception.class)               // Skip on any exception
            .listener(stepExecutionListener())   // Monitoring
            .build();
}
```

**Key Teaching Points:**
| Concept | Explanation |
|---------|-------------|
| `chunk(10)` | Process 10 records, then commit. Transaction boundary! |
| `<Employee, EmployeeEntity>` | Input type → Output type |
| `reader()` | ItemReader bean |
| `processor()` | ItemProcessor bean |
| `writer()` | ItemWriter bean |
| `.faultTolerant()` | Enable skip/retry |
| `.skipLimit(5)` | Max records to skip before failing |

**⭐ CRITICAL DEMO:** Explain chunk size impact:
- `chunk(1)` = 1 record per transaction (slow, safe)
- `chunk(100)` = 100 records per transaction (fast, but rollback affects 100 records)
- `chunk(10)` = Good balance

---

### STEP 4: The ItemReader (BatchConfig.java)

**File:** `BatchConfig.java` (Lines 44-56)

**Show them:**
```java
@Bean
public FlatFileItemReader<Employee> reader() {
    return new FlatFileItemReaderBuilder<Employee>()
            .name("employeeItemReader")
            .resource(new ClassPathResource("employees.csv"))  // File location
            .delimited()                                       // CSV format
            .names("employeeId", "firstName", "lastName", "email", "department", "salary")
            .linesToSkip(1)                                    // Skip header row
            .fieldSetMapper(new BeanWrapperFieldSetMapper<>() {{
                setTargetType(Employee.class);                 // Map to DTO
            }})
            .build();
}
```

**Show the CSV file:**
```csv
employeeId,firstName,lastName,email,department,salary
EMP001,John,Doe,john.doe@company.com,Engineering,75000
EMP002,Jane,Smith,jane.smith@company.com,Marketing,65000
...
```

**Show the DTO:**
```java
public class Employee {
    private String employeeId;
    private String firstName;
    private String lastName;
    private String email;
    private String department;
    private String salary;  // Note: String, not Double!
}
```

**Key Teaching Points:**
| Concept | Explanation |
|---------|-------------|
| `FlatFileItemReader` | Reads flat files (CSV, fixed-width) |
| `.resource()` | Where to find the file |
| `.delimited()` | Comma-separated |
| `.names()` | Column names (must match CSV header order) |
| `.linesToSkip(1)` | Skip the header row |
| `BeanWrapperFieldSetMapper` | Auto-maps columns to DTO fields |

**Other Readers to mention:**
- `JdbcCursorItemReader` - Read from database
- `JpaPagingItemReader` - Read with pagination
- `JsonItemReader` - Read JSON files
- `StaxEventItemReader` - Read XML files

---

### STEP 5: The ItemProcessor (EmployeeProcessor.java)

**File:** `EmployeeProcessor.java`

**Show them:**
```java
@Component
public class EmployeeProcessor implements ItemProcessor<Employee, EmployeeEntity> {

    private static final double TAX_RATE = 0.20;

    @Override
    public EmployeeEntity process(Employee employee) throws Exception {
        
        // VALIDATION - return null to SKIP record
        if (employee.getEmployeeId() == null || employee.getEmployeeId().isEmpty()) {
            return null;  // ⭐ This record will be skipped!
        }

        // TRANSFORMATION
        EmployeeEntity entity = new EmployeeEntity();
        entity.setEmployeeId(employee.getEmployeeId());
        entity.setFullName(employee.getFirstName() + " " + employee.getLastName());  // Combine names
        entity.setEmail(employee.getEmail().toLowerCase());                          // Normalize
        entity.setDepartment(employee.getDepartment().toUpperCase());               // Normalize

        // BUSINESS LOGIC
        double salary = Double.parseDouble(employee.getSalary());
        entity.setSalary(salary);
        entity.setTax(salary * TAX_RATE);           // Calculate 20% tax
        entity.setNetSalary(salary * 0.80);         // Net = Gross - Tax

        return entity;
    }
}
```

**Key Teaching Points:**
| Concept | Explanation |
|---------|-------------|
| `ItemProcessor<I, O>` | Input type, Output type |
| `return null` | **SKIPS** the record (doesn't write it) |
| Transformation | Change data format, combine fields |
| Business Logic | Calculations, validations |
| `@Component` | Make it a Spring bean |

**⭐ IMPORTANT:** Processor is OPTIONAL! You can go directly from Reader to Writer.

---

### STEP 6: The ItemWriter (BatchConfig.java)

**File:** `BatchConfig.java` (Lines 61-66)

**Show them:**
```java
@Bean
public JpaItemWriter<EmployeeEntity> writer() {
    return new JpaItemWriterBuilder<EmployeeEntity>()
            .entityManagerFactory(entityManagerFactory)
            .build();
}
```

**Show the Entity:**
```java
@Entity
@Table(name = "employees")
public class EmployeeEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "employee_id", unique = true)
    private String employeeId;

    @Column(name = "full_name")
    private String fullName;
    
    // ... other fields
}
```

**Key Teaching Points:**
| Concept | Explanation |
|---------|-------------|
| `JpaItemWriter` | Writes entities using JPA/Hibernate |
| `entityManagerFactory` | Provided by Spring Data JPA |
| Batch Write | Writes entire chunk at once (efficient!) |

**Other Writers to mention:**
- `JdbcBatchItemWriter` - Direct JDBC (faster than JPA)
- `FlatFileItemWriter` - Write to CSV/text file
- `JsonFileItemWriter` - Write to JSON
- `CompositeItemWriter` - Write to multiple destinations

---

### STEP 7: The Listeners (BatchConfig.java)

**File:** `BatchConfig.java` (Lines 100-155)

**JobExecutionListener:**
```java
@Bean
public JobExecutionListener jobExecutionListener() {
    return new JobExecutionListener() {
        @Override
        public void beforeJob(JobExecution jobExecution) {
            log.info("JOB STARTED: {}", jobExecution.getJobInstance().getJobName());
        }

        @Override
        public void afterJob(JobExecution jobExecution) {
            log.info("JOB FINISHED with status: {}", jobExecution.getStatus());
            
            if (jobExecution.getStatus() == BatchStatus.FAILED) {
                // Send alert, notify on-call, etc.
            }
        }
    };
}
```

**StepExecutionListener:**
```java
@Bean
public StepExecutionListener stepExecutionListener() {
    return new StepExecutionListener() {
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

**Key Teaching Points:**
| Listener | When It's Called |
|----------|------------------|
| `beforeJob()` | Before job starts |
| `afterJob()` | After job completes (success or failure) |
| `beforeStep()` | Before step starts |
| `afterStep()` | After step completes |

**Use Cases:**
- Send Slack/Email notifications
- Update external dashboards
- Log audit information
- Clean up resources

---

## 🖥️ Live Demo Script

### 1. Start the Application
```bash
mvn spring-boot:run
```

### 2. Show the Info Endpoint
```bash
curl http://localhost:8080/api/jobs/info
```

### 3. Run the Import Job
```bash
curl http://localhost:8080/api/jobs/import
```

**Point out in logs:**
```
JOB STARTED: importEmployeeJob
Step 'importEmployeeStep' starting...
Processing employee: John Doe
Processing employee: Jane Smith
... (10 records)
[COMMIT] ← Transaction committed!
Processing employee: Ivan Anderson
... (5 more records)
[COMMIT] ← Transaction committed!
Step 'importEmployeeStep' completed.
Read: 15, Written: 15, Skipped: 0
JOB FINISHED: importEmployeeJob
Status: COMPLETED
```

### 4. Show Data in PostgreSQL
```sql
SELECT employee_id, full_name, salary, tax, net_salary 
FROM employees;
```

**Expected Output:**
| employee_id | full_name | salary | tax | net_salary |
|-------------|-----------|--------|-----|------------|
| EMP001 | John Doe | 75000 | 15000 | 60000 |
| EMP002 | Jane Smith | 65000 | 13000 | 52000 |
| ... | ... | ... | ... | ... |

### 5. Show Batch Metadata
```sql
SELECT job_name, status, start_time, end_time 
FROM batch_job_execution bje
JOIN batch_job_instance bji ON bje.job_instance_id = bji.job_instance_id;
```

### 6. Try Running Same Job Again (Same Parameters)
```bash
curl http://localhost:8080/api/jobs/import
```

**Point out:** Job won't run again with same parameters! Use unique `jobId`.

### 7. Run with Dynamic Parameters
```bash
curl "http://localhost:8080/api/jobs/import?date=2026-03-01"
```

---

## ❓ Common Questions to Prepare For

| Question | Answer |
|----------|--------|
| "What if the job fails halfway?" | Job state is saved in JobRepository. Can restart from where it failed. |
| "What's the right chunk size?" | Depends on data. Start with 100-1000, tune based on memory/performance. |
| "Can I run jobs in parallel?" | Yes! Use AsyncJobLauncher or partition the step. |
| "How do I schedule jobs?" | Use @Scheduled annotation or external scheduler (Quartz, cron). |
| "What if I need to write to multiple tables?" | Use CompositeItemWriter or add multiple steps. |

---

## 📊 Data Flow Summary

```
employees.csv                    Employee (DTO)                 EmployeeEntity (JPA)              PostgreSQL
┌───────────────┐               ┌───────────────┐               ┌───────────────┐               ┌───────────────┐
│ EMP001        │               │ employeeId:   │               │ id: 1         │               │ id | emp_id   │
│ John          │   READER      │   "EMP001"    │   PROCESSOR   │ employeeId:   │   WRITER      │ 1  | EMP001   │
│ Doe           │ ───────────►  │ firstName:    │ ───────────►  │   "EMP001"    │ ───────────►  │    | John Doe │
│ john@...      │               │   "John"      │               │ fullName:     │               │    | 75000    │
│ Engineering   │               │ lastName:     │               │   "John Doe"  │               │    | 15000    │
│ 75000         │               │   "Doe"       │               │ salary: 75000 │               │    | 60000    │
└───────────────┘               │ salary:       │               │ tax: 15000    │               └───────────────┘
                                │   "75000"     │               │ netSalary:    │
                                └───────────────┘               │   60000       │
                                                                └───────────────┘
```

---

## ⏱️ Time Allocation (for this section: ~15 minutes)

| Topic | Time |
|-------|------|
| Show REST endpoint + JobParameters | 2 min |
| Explain Job & Step structure | 3 min |
| Walk through Reader → Processor → Writer | 5 min |
| Live demo with curl + SQL | 4 min |
| Q&A | 1 min |

Good luck with your session! 🎉

