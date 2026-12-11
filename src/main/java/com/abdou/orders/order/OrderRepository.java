package com.abdou.orders.order;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long> {

    /** Les commandes d'un utilisateur : ce que voit un USER. */
    Page<Order> findByUserId(Long userId, Pageable pageable);

    /**
     * Charge la commande avec ses lignes et leurs produits en une requête.
     * Sans cet EntityGraph, sérialiser une commande déclencherait une requête
     * par ligne (problème N+1).
     */
    @EntityGraph(attributePaths = {"items", "items.product"})
    Optional<Order> findWithItemsById(Long id);
}
