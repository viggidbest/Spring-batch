package com.demo.springbatch.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Employee DTO - Used for reading CSV data
 * This represents the raw data from the input file
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Employee {

    private String employeeId;
    private String firstName;
    private String lastName;
    private String email;
    private String department;
    private String salary;
}

