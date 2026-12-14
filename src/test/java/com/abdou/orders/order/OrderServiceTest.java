package com.abdou.orders.order;

import com.abdou.orders.common.exception.InsufficientStockException;
import com.abdou.orders.common.exception.InvalidOrderStateException;
import com.abdou.orders.common.exception.ResourceNotFoundException;
import com.abdou.orders.order.dto.CreateOrderRequest;
import com.abdou.orders.order.dto.OrderItemRequest;
import com.abdou.orders.order.dto.OrderResponse;
import com.abdou.orders.product.Product;
import com.abdou.orders.product.ProductRepository;
import com.abdou.orders.security.UserPrincipal;
import com.abdou.orders.user.Role;
import com.abdou.orders.user.User;
import com.abdou.orders.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Tests unitaires de la logique de commande, sans base ni contexte Spring :
 * les dépôts sont simulés, on vérifie uniquement les règles métier.
 */
@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private OrderService orderService;

    private User client;
    private UserPrincipal clientPrincipal;
    private UserPrincipal adminPrincipal;
    private Product clavier;
    private Product souris;

    @BeforeEach
    void setUp() {
        client = user(1L, "client@example.com", Role.USER);
        clientPrincipal = new UserPrincipal(1L, "client@example.com", "hash", Role.USER, "Jean Client");
        adminPrincipal = new UserPrincipal(99L, "admin@example.com", "hash", Role.ADMIN, "Administrateur");
        clavier = product(10L, "Clavier", "49.90", 5);
        souris = product(20L, "Souris", "19.90", 3);
    }

    @Nested
    @DisplayName("Création d'une commande")
    class Creation {

        @Test
        @DisplayName("décrémente le stock et calcule le total")
        void decremente_le_stock_et_calcule_le_total() {
            when(productRepository.findAllByIdForUpdate(anyList())).thenReturn(List.of(clavier, souris));
            when(userRepository.findById(1L)).thenReturn(Optional.of(client));
            when(orderRepository.save(any(Order.class))).thenAnswer(call -> call.getArgument(0));

            OrderResponse response = orderService.create(1L, request(line(10L, 2), line(20L, 1)));

            assertThat(clavier.getStock()).isEqualTo(3);   // 5 - 2
            assertThat(souris.getStock()).isEqualTo(2);    // 3 - 1
            // 2 x 49,90 + 1 x 19,90
            assertThat(response.total()).isEqualByComparingTo("119.70");
            assertThat(response.status()).isEqualTo(OrderStatus.EN_ATTENTE);
            assertThat(response.items()).hasSize(2);
        }

        @Test
        @DisplayName("fige le prix unitaire au moment de la commande")
        void fige_le_prix_unitaire() {
            when(productRepository.findAllByIdForUpdate(anyList())).thenReturn(List.of(clavier));
            when(userRepository.findById(1L)).thenReturn(Optional.of(client));
            when(orderRepository.save(any(Order.class))).thenAnswer(call -> call.getArgument(0));

            OrderResponse response = orderService.create(1L, request(line(10L, 1)));

            assertThat(response.items().getFirst().unitPrice()).isEqualByComparingTo("49.90");
        }

        @Test
        @DisplayName("refuse toute la commande si un seul produit manque de stock")
        void refuse_si_stock_insuffisant() {
            when(productRepository.findAllByIdForUpdate(anyList())).thenReturn(List.of(clavier, souris));
            when(userRepository.findById(1L)).thenReturn(Optional.of(client));

            // Le clavier passe (2 sur 5), la souris non (10 sur 3).
            assertThatThrownBy(() -> orderService.create(1L, request(line(10L, 2), line(20L, 10))))
                    .isInstanceOf(InsufficientStockException.class)
                    .hasMessageContaining("Souris")
                    .hasMessageContaining("demandé 10")
                    .hasMessageContaining("disponible 3");

            // Rien n'est enregistré : la transaction sera annulée en entier.
            verify(orderRepository, never()).save(any());
        }

        @Test
        @DisplayName("additionne les quantités d'un même produit envoyé sur deux lignes")
        void regroupe_les_lignes_du_meme_produit() {
            when(productRepository.findAllByIdForUpdate(anyList())).thenReturn(List.of(clavier));
            when(userRepository.findById(1L)).thenReturn(Optional.of(client));
            when(orderRepository.save(any(Order.class))).thenAnswer(call -> call.getArgument(0));

            OrderResponse response = orderService.create(1L, request(line(10L, 2), line(10L, 3)));

            // 2 + 3 = 5 unités sur une seule ligne, stock à zéro.
            assertThat(clavier.getStock()).isZero();
            assertThat(response.items()).hasSize(1);
            assertThat(response.items().getFirst().quantity()).isEqualTo(5);
        }

        @Test
        @DisplayName("refuse si le total regroupé dépasse le stock, même si chaque ligne passe")
        void refuse_quand_le_cumul_depasse_le_stock() {
            when(productRepository.findAllByIdForUpdate(anyList())).thenReturn(List.of(souris));
            when(userRepository.findById(1L)).thenReturn(Optional.of(client));

            // 2 + 2 = 4 pour un stock de 3 : chaque ligne prise seule passerait.
            assertThatThrownBy(() -> orderService.create(1L, request(line(20L, 2), line(20L, 2))))
                    .isInstanceOf(InsufficientStockException.class)
                    .hasMessageContaining("demandé 4");

            assertThat(souris.getStock()).isEqualTo(3);
        }

        @Test
        @DisplayName("échoue si un produit demandé n'existe pas")
        void echoue_si_produit_inexistant() {
            when(productRepository.findAllByIdForUpdate(anyList())).thenReturn(List.of(clavier));

            assertThatThrownBy(() -> orderService.create(1L, request(line(10L, 1), line(777L, 1))))
                    .isInstanceOf(ResourceNotFoundException.class)
                    .hasMessageContaining("777");
        }

        @Test
        @DisplayName("charge les produits avec un verrou pessimiste")
        void utilise_le_verrou_pessimiste() {
            when(productRepository.findAllByIdForUpdate(anyList())).thenReturn(List.of(clavier));
            when(userRepository.findById(1L)).thenReturn(Optional.of(client));
            when(orderRepository.save(any(Order.class))).thenAnswer(call -> call.getArgument(0));

            orderService.create(1L, request(line(10L, 1)));

            // C'est la méthode verrouillante qui doit être appelée, pas findAllById.
            verify(productRepository).findAllByIdForUpdate(List.of(10L));
            verify(productRepository, never()).findAllById(anyList());
        }
    }

    @Nested
    @DisplayName("Annulation d'une commande")
    class Annulation {

        @Test
        @DisplayName("remet le stock et passe le statut à ANNULEE")
        void remet_le_stock() {
            Order order = orderOf(client, clavier, 2);
            when(orderRepository.findWithItemsById(5L)).thenReturn(Optional.of(order));
            when(productRepository.findAllByIdForUpdate(List.of(10L))).thenReturn(List.of(clavier));

            OrderResponse response = orderService.cancel(clientPrincipal, 5L);

            assertThat(response.status()).isEqualTo(OrderStatus.ANNULEE);
            assertThat(clavier.getStock()).isEqualTo(7);   // 5 + 2 remis
        }

        @Test
        @DisplayName("refuse d'annuler une commande déjà payée")
        void refuse_si_deja_payee() {
            Order order = orderOf(client, clavier, 2);
            order.setStatus(OrderStatus.PAYEE);
            when(orderRepository.findWithItemsById(5L)).thenReturn(Optional.of(order));

            assertThatThrownBy(() -> orderService.cancel(clientPrincipal, 5L))
                    .isInstanceOf(InvalidOrderStateException.class)
                    .hasMessageContaining("PAYEE");

            // Le stock ne bouge pas.
            assertThat(clavier.getStock()).isEqualTo(5);
        }

        @Test
        @DisplayName("refuse d'annuler deux fois, ce qui recréditerait le stock")
        void refuse_si_deja_annulee() {
            Order order = orderOf(client, clavier, 2);
            order.setStatus(OrderStatus.ANNULEE);
            when(orderRepository.findWithItemsById(5L)).thenReturn(Optional.of(order));

            assertThatThrownBy(() -> orderService.cancel(clientPrincipal, 5L))
                    .isInstanceOf(InvalidOrderStateException.class);

            assertThat(clavier.getStock()).isEqualTo(5);
        }

        @Test
        @DisplayName("renvoie 404 quand la commande appartient à quelqu'un d'autre")
        void refuse_la_commande_d_un_autre() {
            Order order = orderOf(user(42L, "autre@example.com", Role.USER), clavier, 2);
            when(orderRepository.findWithItemsById(5L)).thenReturn(Optional.of(order));

            assertThatThrownBy(() -> orderService.cancel(clientPrincipal, 5L))
                    .isInstanceOf(ResourceNotFoundException.class);

            assertThat(clavier.getStock()).isEqualTo(5);
        }

        @Test
        @DisplayName("laisse l'ADMIN annuler la commande d'un autre")
        void admin_peut_annuler() {
            Order order = orderOf(client, clavier, 2);
            when(orderRepository.findWithItemsById(5L)).thenReturn(Optional.of(order));
            when(productRepository.findAllByIdForUpdate(List.of(10L))).thenReturn(List.of(clavier));

            assertThat(orderService.cancel(adminPrincipal, 5L).status()).isEqualTo(OrderStatus.ANNULEE);
        }
    }

    @Nested
    @DisplayName("Paiement d'une commande")
    class Paiement {

        @Test
        @DisplayName("fait passer une commande EN_ATTENTE à PAYEE")
        void marque_payee() {
            Order order = orderOf(client, clavier, 2);
            when(orderRepository.findWithItemsById(5L)).thenReturn(Optional.of(order));

            OrderResponse response = orderService.markAsPaid(adminPrincipal, 5L);

            assertThat(response.status()).isEqualTo(OrderStatus.PAYEE);
        }

        @Test
        @DisplayName("ne touche pas au stock : il est déjà décrémenté")
        void ne_touche_pas_au_stock() {
            Order order = orderOf(client, clavier, 2);
            when(orderRepository.findWithItemsById(5L)).thenReturn(Optional.of(order));

            orderService.markAsPaid(adminPrincipal, 5L);

            assertThat(clavier.getStock()).isEqualTo(5);
            verify(productRepository, never()).findAllByIdForUpdate(anyList());
        }

        @Test
        @DisplayName("refuse de payer deux fois")
        void refuse_si_deja_payee() {
            Order order = orderOf(client, clavier, 2);
            order.setStatus(OrderStatus.PAYEE);
            when(orderRepository.findWithItemsById(5L)).thenReturn(Optional.of(order));

            assertThatThrownBy(() -> orderService.markAsPaid(adminPrincipal, 5L))
                    .isInstanceOf(InvalidOrderStateException.class)
                    .hasMessageContaining("PAYEE");
        }

        @Test
        @DisplayName("refuse de payer une commande annulée")
        void refuse_si_annulee() {
            Order order = orderOf(client, clavier, 2);
            order.setStatus(OrderStatus.ANNULEE);
            when(orderRepository.findWithItemsById(5L)).thenReturn(Optional.of(order));

            // Le stock a été remis en vente : payer vendrait une marchandise
            // déjà remise en rayon.
            assertThatThrownBy(() -> orderService.markAsPaid(adminPrincipal, 5L))
                    .isInstanceOf(InvalidOrderStateException.class)
                    .hasMessageContaining("ANNULEE");
        }

        @Test
        @DisplayName("une commande payée ne peut plus être annulée")
        void payee_puis_annulation_refusee() {
            Order order = orderOf(client, clavier, 2);
            when(orderRepository.findWithItemsById(5L)).thenReturn(Optional.of(order));

            orderService.markAsPaid(adminPrincipal, 5L);

            assertThatThrownBy(() -> orderService.cancel(clientPrincipal, 5L))
                    .isInstanceOf(InvalidOrderStateException.class);
            assertThat(clavier.getStock()).isEqualTo(5);
        }
    }

    @Nested
    @DisplayName("Visibilité des commandes")
    class Visibilite {

        private final Pageable page = PageRequest.of(0, 10);

        @Test
        @DisplayName("un USER ne voit que ses propres commandes")
        void user_ne_voit_que_les_siennes() {
            when(orderRepository.findByUserId(eq(1L), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(orderOf(client, clavier, 1))));

            Page<OrderResponse> result = orderService.list(clientPrincipal, page);

            assertThat(result).hasSize(1);
            verify(orderRepository).findByUserId(1L, page);
            verify(orderRepository, never()).findAll(any(Pageable.class));
        }

        @Test
        @DisplayName("un ADMIN voit toutes les commandes")
        void admin_voit_tout() {
            when(orderRepository.findAll(any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(orderOf(client, clavier, 1))));

            orderService.list(adminPrincipal, page);

            verify(orderRepository).findAll(page);
            verify(orderRepository, never()).findByUserId(any(), any());
        }

        @Test
        @DisplayName("consulter la commande d'un autre renvoie 404")
        void getOne_masque_la_commande_d_un_autre() {
            Order order = orderOf(user(42L, "autre@example.com", Role.USER), clavier, 1);
            when(orderRepository.findWithItemsById(5L)).thenReturn(Optional.of(order));

            assertThatThrownBy(() -> orderService.getOne(clientPrincipal, 5L))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }

    // --- Fabriques d'objets de test -------------------------------------

    private static CreateOrderRequest request(OrderItemRequest... items) {
        return new CreateOrderRequest(List.of(items));
    }

    private static OrderItemRequest line(Long productId, int quantity) {
        return new OrderItemRequest(productId, quantity);
    }

    /** L'id est posé par réflexion : il est normalement généré par la base. */
    private static Product product(Long id, String name, String price, int stock) {
        Product product = new Product(name, name, new BigDecimal(price), stock);
        ReflectionTestUtils.setField(product, "id", id);
        return product;
    }

    private static User user(Long id, String email, Role role) {
        User user = new User(email, "hash", role, "Jean Client");
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private static Order orderOf(User owner, Product product, int quantity) {
        Order order = new Order(owner);
        order.addItem(new OrderItem(product, quantity));
        ReflectionTestUtils.setField(order, "id", 5L);
        return order;
    }
}
