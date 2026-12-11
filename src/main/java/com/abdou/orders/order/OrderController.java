package com.abdou.orders.order;

import com.abdou.orders.order.dto.CreateOrderRequest;
import com.abdou.orders.order.dto.OrderResponse;
import com.abdou.orders.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orders")
@Tag(name = "Commandes", description = "Passer et consulter des commandes")
@SecurityRequirement(name = "bearerAuth")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    /**
     * {@code @AuthenticationPrincipal} donne l'utilisateur posé par le filtre
     * JWT. La commande est donc toujours rattachée à l'appelant : le client
     * ne choisit pas pour qui il commande.
     */
    @PostMapping
    @Operation(summary = "Passer une commande",
            description = "Refuse la commande entière en 409 si le stock d'un seul produit est insuffisant")
    public ResponseEntity<OrderResponse> create(@AuthenticationPrincipal UserPrincipal principal,
                                                @Valid @RequestBody CreateOrderRequest request) {
        OrderResponse body = orderService.create(principal.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(body);
    }

    /**
     * PATCH et non DELETE : la commande n'est pas supprimée, elle change de
     * statut et reste dans l'historique du client.
     */
    @PatchMapping("/{id}/cancel")
    @Operation(summary = "Annuler une commande",
            description = "Remet le stock en vente. Possible uniquement depuis le statut EN_ATTENTE")
    public ResponseEntity<OrderResponse> cancel(@PathVariable Long id) {
        return ResponseEntity.ok(orderService.cancel(id));
    }
}
