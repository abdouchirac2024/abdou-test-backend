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
import com.abdou.orders.user.User;
import com.abdou.orders.user.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Logique métier des commandes.
 *
 * <p>Comme tous les services de l'application, celui-ci renvoie des DTO et
 * jamais des entités. C'est ici une nécessité et pas seulement une
 * convention : une commande porte des relations LAZY (son utilisateur, ses
 * lignes, leurs produits) et {@code open-in-view} est désactivé. La
 * conversion doit donc avoir lieu pendant que la transaction est ouverte,
 * sinon le contrôleur déclencherait une {@code LazyInitializationException}.
 */
@Service
public class OrderService {

    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;

    public OrderService(OrderRepository orderRepository,
                        ProductRepository productRepository,
                        UserRepository userRepository) {
        this.orderRepository = orderRepository;
        this.productRepository = productRepository;
        this.userRepository = userRepository;
    }

    /**
     * Crée une commande et décrémente le stock, le tout dans une seule
     * transaction.
     *
     * <p>Le point délicat est la concurrence. Entre « je lis le stock » et
     * « je l'écris », une autre commande peut passer et vendre les mêmes
     * unités : les deux liraient 2 en stock, les deux accepteraient d'en
     * vendre 2, et le stock finirait négatif. On charge donc les produits
     * avec un verrou pessimiste ({@code SELECT ... FOR UPDATE}) : la
     * deuxième transaction attend la fin de la première et relit un stock
     * déjà à jour.
     *
     * <p>Si un seul produit manque, l'exception remonte et {@code @Transactional}
     * annule tout : aucune ligne écrite, aucun stock décrémenté. Une commande
     * est acceptée en entier ou pas du tout.
     */
    @Transactional
    public OrderResponse create(Long userId, CreateOrderRequest request) {
        Map<Long, Integer> quantities = groupQuantitiesByProduct(request.items());

        // Les identifiants sont triés : deux commandes simultanées portant sur
        // les mêmes produits les verrouillent dans le même ordre, ce qui évite
        // qu'elles s'attendent mutuellement (interblocage).
        List<Long> productIds = quantities.keySet().stream().sorted().toList();
        List<Product> products = productRepository.findAllByIdForUpdate(productIds);

        if (products.size() != productIds.size()) {
            throw new ResourceNotFoundException("Produit", missingIds(productIds, products));
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Utilisateur", userId));

        Order order = new Order(user);
        for (Product product : products) {
            int requested = quantities.get(product.getId());

            if (product.getStock() < requested) {
                throw new InsufficientStockException(product.getName(), requested, product.getStock());
            }

            product.decreaseStock(requested);
            order.addItem(new OrderItem(product, requested));
        }

        return OrderResponse.from(orderRepository.save(order));
    }

    /**
     * Annule une commande et remet les quantités en stock, dans la même
     * transaction que le changement de statut : il est impossible que le
     * statut passe à ANNULEE sans que le stock revienne, ou l'inverse.
     *
     * <p>Seule une commande EN_ATTENTE est annulable. Une commande PAYEE a
     * donné lieu à un encaissement : la remettre en stock ici reviendrait à
     * rendre la marchandise sans rembourser, ce qui relève d'un
     * remboursement et non d'une annulation. Une commande déjà ANNULEE ne
     * doit pas pouvoir recréditer le stock une seconde fois.
     *
     * <p>Les produits sont rechargés avec un verrou pessimiste pour la même
     * raison qu'à la création : deux écritures simultanées sur le même stock
     * doivent se mettre en file.
     */
    @Transactional
    public OrderResponse cancel(UserPrincipal caller, Long orderId) {
        Order order = findVisibleOrder(caller, orderId);

        if (order.getStatus() != OrderStatus.EN_ATTENTE) {
            throw new InvalidOrderStateException(
                    "Seule une commande EN_ATTENTE peut être annulée ; celle-ci est %s"
                            .formatted(order.getStatus()));
        }

        Map<Long, Integer> quantities = new LinkedHashMap<>();
        for (OrderItem item : order.getItems()) {
            quantities.merge(item.getProduct().getId(), item.getQuantity(), Integer::sum);
        }

        List<Long> productIds = quantities.keySet().stream().sorted().toList();
        for (Product product : productRepository.findAllByIdForUpdate(productIds)) {
            product.increaseStock(quantities.get(product.getId()));
        }

        order.setStatus(OrderStatus.ANNULEE);
        return OrderResponse.from(order);
    }

    /**
     * Marque une commande comme payée. Réservé à l'ADMIN : c'est lui qui
     * constate l'encaissement, le client ne peut pas se déclarer payeur.
     *
     * <p>Le stock n'est pas touché : il a déjà été décrémenté à la création
     * de la commande. Payer ne fait que constater l'encaissement.
     *
     * <p>Seule une commande EN_ATTENTE est payable. Une commande ANNULEE a
     * rendu son stock — la payer vendrait une marchandise remise en rayon.
     * Une commande déjà PAYEE ne doit pas pouvoir l'être deux fois.
     */
    @Transactional
    public OrderResponse markAsPaid(UserPrincipal caller, Long orderId) {
        Order order = findVisibleOrder(caller, orderId);

        if (order.getStatus() != OrderStatus.EN_ATTENTE) {
            throw new InvalidOrderStateException(
                    "Seule une commande EN_ATTENTE peut être marquée payée ; celle-ci est %s"
                            .formatted(order.getStatus()));
        }

        order.setStatus(OrderStatus.PAYEE);
        return OrderResponse.from(order);
    }

    /**
     * Liste les commandes : les siennes pour un USER, toutes pour un ADMIN.
     * Le filtrage est fait ici et non par un paramètre de requête, sinon il
     * suffirait d'appeler {@code ?userId=autre} pour lire les commandes
     * d'autrui.
     */
    @Transactional(readOnly = true)
    public Page<OrderResponse> list(UserPrincipal caller, Pageable pageable) {
        Page<Order> orders = caller.isAdmin()
                ? orderRepository.findAll(pageable)
                : orderRepository.findByUserId(caller.getId(), pageable);

        return orders.map(OrderResponse::from);
    }

    @Transactional(readOnly = true)
    public OrderResponse getOne(UserPrincipal caller, Long orderId) {
        return OrderResponse.from(findVisibleOrder(caller, orderId));
    }

    /**
     * Charge une commande en refusant celles qui ne regardent pas l'appelant.
     *
     * <p>Le refus est un 404 et non un 403 : répondre « interdit » confirmerait
     * que la commande existe, et un utilisateur pourrait énumérer les
     * identifiants pour deviner le volume de commandes du site. Pour lui,
     * une commande qui ne lui appartient pas n'existe tout simplement pas.
     */
    private Order findVisibleOrder(UserPrincipal caller, Long orderId) {
        Order order = orderRepository.findWithItemsById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Commande", orderId));

        if (!caller.isAdmin() && !order.getUser().getId().equals(caller.getId())) {
            throw new ResourceNotFoundException("Commande", orderId);
        }

        return order;
    }

    /**
     * Additionne les quantités d'un même produit envoyé sur plusieurs lignes.
     * Sans ce regroupement, deux lignes du même produit passeraient chacune
     * leur propre contrôle de stock : 2 × 3 unités seraient acceptées alors
     * qu'il n'en reste que 4.
     */
    private Map<Long, Integer> groupQuantitiesByProduct(List<OrderItemRequest> items) {
        Map<Long, Integer> quantities = new LinkedHashMap<>();
        for (OrderItemRequest item : items) {
            quantities.merge(item.productId(), item.quantity(), Integer::sum);
        }
        return quantities;
    }

    /** Les identifiants demandés qu'aucun produit en base ne porte. */
    private List<Long> missingIds(List<Long> requested, List<Product> found) {
        List<Long> foundIds = found.stream().map(Product::getId).toList();
        return requested.stream().filter(id -> !foundIds.contains(id)).toList();
    }
}
