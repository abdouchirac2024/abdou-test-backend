package com.abdou.orders.order;

import com.abdou.orders.common.dto.PageResponse;
import com.abdou.orders.order.dto.CreateOrderRequest;
import com.abdou.orders.order.dto.OrderResponse;
import com.abdou.orders.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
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
    public ResponseEntity<OrderResponse> cancel(@AuthenticationPrincipal UserPrincipal principal,
                                                @PathVariable Long id) {
        return ResponseEntity.ok(orderService.cancel(principal, id));
    }

    /**
     * Réservé à l'ADMIN : c'est lui qui constate l'encaissement. Un client
     * ne peut pas déclarer sa propre commande payée.
     */
    @PatchMapping("/{id}/pay")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Marquer une commande comme payée",
            description = "Réservé au rôle ADMIN. Possible uniquement depuis le statut EN_ATTENTE")
    public ResponseEntity<OrderResponse> markAsPaid(@AuthenticationPrincipal UserPrincipal principal,
                                                    @PathVariable Long id) {
        return ResponseEntity.ok(orderService.markAsPaid(principal, id));
    }

    @GetMapping
    @Operation(summary = "Lister les commandes",
            description = "Un USER ne voit que les siennes, un ADMIN les voit toutes")
    public ResponseEntity<PageResponse<OrderResponse>> list(
            @AuthenticationPrincipal UserPrincipal principal,
            @PageableDefault(size = 10, sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {

        return ResponseEntity.ok(PageResponse.from(orderService.list(principal, pageable), order -> order));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter une commande",
            description = "Renvoie 404 si la commande appartient à quelqu'un d'autre")
    public ResponseEntity<OrderResponse> getOne(@AuthenticationPrincipal UserPrincipal principal,
                                                @PathVariable Long id) {
        return ResponseEntity.ok(orderService.getOne(principal, id));
    }
}
