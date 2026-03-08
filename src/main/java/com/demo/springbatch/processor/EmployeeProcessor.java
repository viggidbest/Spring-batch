package com.demo.springbatch.processor;

import com.demo.springbatch.model.Employee;
import com.demo.springbatch.model.EmployeeEntity;
import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.item.ItemProcessor;
import org.springframework.stereotype.Component;

/**
 * EmployeeProcessor - Transforms Employee DTO to EmployeeEntity
 *
 * This processor demonstrates:
 * 1. Data transformation (combining first + last name)
 * 2. Business logic (calculating tax and net salary)
 * 3. Data validation (returning null skips the record)
 */
@Slf4j
@Component
public class EmployeeProcessor implements ItemProcessor<Employee, EmployeeEntity> {

    private static final double TAX_RATE = 0.20; // 20% tax rate

    @Override
    public EmployeeEntity process(Employee employee) throws Exception {
        log.info("Processing employee: {} {}", employee.getFirstName(), employee.getLastName());

        // Validate - skip records with missing data
        if (employee.getEmployeeId() == null || employee.getEmployeeId().isEmpty()) {
            log.warn("Skipping employee with missing ID");
            return null; // Returning null skips this record
        }

        // Transform the data
        EmployeeEntity entity = new EmployeeEntity();
        entity.setEmployeeId(employee.getEmployeeId());
        entity.setFullName(employee.getFirstName() + " " + employee.getLastName());
        entity.setEmail(employee.getEmail().toLowerCase());
        entity.setDepartment(employee.getDepartment().toUpperCase());

        // Business logic - Calculate salary details
        double salary = Double.parseDouble(employee.getSalary());
        double tax = salary * TAX_RATE;
        double netSalary = salary - tax;

        entity.setSalary(salary);
        entity.setTax(tax);
        entity.setNetSalary(netSalary);

        log.info("Processed: {} -> Net Salary: {}", entity.getFullName(), entity.getNetSalary());
        return entity;
    }
}

