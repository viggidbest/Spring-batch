package com.demo.springbatch.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Order DTO - Used for reading CSV data (Partitioning Demo)
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Order {

    private String orderId;
    private String customerId;
    private String customerName;
    private String productName;
    private String quantity;
    private String unitPrice;
    private String orderDate;
    private String region;
}

