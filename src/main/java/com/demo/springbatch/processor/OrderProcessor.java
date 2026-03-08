package com.demo.springbatch.processor;

import com.demo.springbatch.model.Order;
import com.demo.springbatch.model.OrderEntity;
import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.item.ItemProcessor;

import java.time.LocalDate;

/**
 * OrderProcessor - Transforms Order DTO to OrderEntity
 *
 * This processor is used in partitioned step to demonstrate:
 * 1. Processing in parallel partitions
 * 2. Each partition processes a subset of data
 */
@Slf4j
public class OrderProcessor implements ItemProcessor<Order, OrderEntity> {

    private final String partitionName;

    public OrderProcessor(String partitionName) {
        this.partitionName = partitionName;
    }

    @Override
    public OrderEntity process(Order order) throws Exception {
        log.info("[{}] Processing order: {}", partitionName, order.getOrderId());

        OrderEntity entity = new OrderEntity();
        entity.setOrderId(order.getOrderId());
        entity.setCustomerId(order.getCustomerId());
        entity.setCustomerName(order.getCustomerName());
        entity.setProductName(order.getProductName());

        // Parse numeric fields
        int quantity = Integer.parseInt(order.getQuantity());
        double unitPrice = Double.parseDouble(order.getUnitPrice());

        entity.setQuantity(quantity);
        entity.setUnitPrice(unitPrice);
        entity.setTotalAmount(quantity * unitPrice);
        entity.setOrderDate(LocalDate.parse(order.getOrderDate()));
        entity.setRegion(order.getRegion());

        // Track which partition processed this record
        entity.setProcessedByPartition(partitionName);

        return entity;
    }
}

