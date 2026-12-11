package com.abdou.orders.order.dto;

import com.abdou.orders.order.Order;
import com.abdou.orders.order.OrderStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Vue d'une commande. Le nom et l'email du client sont inclus parce que
 * l'ADMIN voit toutes les commandes et doit savoir de qui elles viennent.
 */
public record OrderResponse(
        Long id,
        Long userId,
        String userFullName,
        String userEmail,
        OrderStatus status,
        BigDecimal total,
        List<OrderItemResponse> items,
        Instant createdAt,
        Instant updatedAt
) {

    public static OrderResponse from(Order order) {
        return new OrderResponse(
                order.getId(),
                order.getUser().getId(),
                order.getUser().getFullName(),
                order.getUser().getEmail(),
                order.getStatus(),
                order.getTotal(),
                order.getItems().stream().map(OrderItemResponse::from).toList(),
                order.getCreatedAt(),
                order.getUpdatedAt());
    }
}
