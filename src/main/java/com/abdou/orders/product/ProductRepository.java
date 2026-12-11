package com.abdou.orders.product;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface ProductRepository extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product> {

    /**
     * Charge les produits d'une commande en posant un verrou d'écriture
     * (SELECT ... FOR UPDATE). Toute autre transaction qui veut les mêmes
     * lignes attend la fin de celle-ci : deux commandes simultanées ne
     * peuvent donc pas vendre le même stock.
     *
     * <p>Les identifiants sont triés par la requête : si deux commandes
     * portent sur les mêmes produits dans un ordre différent, elles les
     * verrouillent quand même dans le même ordre, ce qui évite l'interblocage.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Product p WHERE p.id IN :ids ORDER BY p.id")
    List<Product> findAllByIdForUpdate(List<Long> ids);
}
