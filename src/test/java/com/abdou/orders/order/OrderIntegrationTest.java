package com.abdou.orders.order;

import com.abdou.orders.common.exception.InsufficientStockException;
import com.abdou.orders.order.dto.CreateOrderRequest;
import com.abdou.orders.order.dto.OrderItemRequest;
import com.abdou.orders.product.Product;
import com.abdou.orders.product.ProductRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Test d'intégration de bout en bout sur un vrai PostgreSQL lancé par
 * Testcontainers : Flyway applique le schéma, la sécurité et les
 * transactions sont celles de production.
 *
 * <p>Un test sur base en mémoire ne vaudrait rien ici : le verrou
 * {@code SELECT ... FOR UPDATE} et le comportement transactionnel qu'on
 * veut vérifier sont propres à PostgreSQL.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class OrderIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    /** Branche l'application sur le conteneur, dont le port est tiré au hasard. */
    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("app.jwt.secret", () -> "secret-de-test-suffisamment-long-pour-hmac-sha256");
        registry.add("app.jwt.expiration-ms", () -> "3600000");
        registry.add("app.cors.allowed-origins", () -> "http://localhost:3000");
        registry.add("app.admin.email", () -> "admin@test.local");
        registry.add("app.admin.password", () -> "admin12345");
        // Quota bas : on vérifie le mécanisme, pas la valeur de production.
        registry.add("app.rate-limit.max-attempts", () -> "5");
        registry.add("app.rate-limit.window-seconds", () -> "900");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private OrderService orderService;

    @Autowired
    private com.abdou.orders.user.UserRepository userRepository;

    private String adminToken;

    @BeforeEach
    void setUp() throws Exception {
        // Le compte ADMIN est créé au démarrage par le DataInitializer.
        adminToken = login("admin@test.local", "admin12345");
    }

    @Test
    @DisplayName("un USER passe une commande et le stock est décrémenté en base")
    void commande_decremente_le_stock() throws Exception {
        Long productId = createProduct("Clavier mécanique", "49.90", 5);
        String userToken = registerAndLogin("client1@example.com");

        mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderBody(productId, 2)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("EN_ATTENTE"))
                .andExpect(jsonPath("$.total").value(99.80))
                .andExpect(jsonPath("$.items[0].quantity").value(2));

        assertThat(productRepository.findById(productId).orElseThrow().getStock()).isEqualTo(3);
    }

    @Test
    @DisplayName("une commande au stock insuffisant est refusée en 409 au format ApiError")
    void stock_insuffisant_renvoie_409() throws Exception {
        Long productId = createProduct("Souris", "19.90", 2);
        String userToken = registerAndLogin("client2@example.com");

        mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderBody(productId, 5)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("INSUFFICIENT_STOCK"))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.path").value("/api/orders"))
                .andExpect(jsonPath("$.message").value(
                        "Stock insuffisant pour 'Souris' : demandé 5, disponible 2"));

        // Aucun stock consommé : la transaction a bien été annulée.
        assertThat(productRepository.findById(productId).orElseThrow().getStock()).isEqualTo(2);
    }

    @Test
    @DisplayName("l'annulation remet le stock en vente")
    void annulation_remet_le_stock() throws Exception {
        Long productId = createProduct("Écran", "199.00", 4);
        String userToken = registerAndLogin("client3@example.com");

        String response = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderBody(productId, 3)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        long orderId = objectMapper.readTree(response).get("id").asLong();
        assertThat(productRepository.findById(productId).orElseThrow().getStock()).isEqualTo(1);

        mockMvc.perform(patch("/api/orders/{id}/cancel", orderId)
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ANNULEE"));

        assertThat(productRepository.findById(productId).orElseThrow().getStock()).isEqualTo(4);

        // Deuxième annulation refusée : le stock ne doit pas être recrédité.
        mockMvc.perform(patch("/api/orders/{id}/cancel", orderId)
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("INVALID_ORDER_STATE"));

        assertThat(productRepository.findById(productId).orElseThrow().getStock()).isEqualTo(4);
    }

    @Test
    @DisplayName("l'ADMIN marque une commande payée, le client ne le peut pas")
    void paiement_reserve_a_l_admin() throws Exception {
        Long productId = createProduct("Imprimante", "95000", 5);
        String userToken = registerAndLogin("client7@example.com");

        String response = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderBody(productId, 1)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("EN_ATTENTE"))
                .andReturn().getResponse().getContentAsString();

        long orderId = objectMapper.readTree(response).get("id").asLong();

        // Le client ne peut pas déclarer sa propre commande payée.
        mockMvc.perform(patch("/api/orders/{id}/pay", orderId)
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("FORBIDDEN"));

        // L'ADMIN, si.
        mockMvc.perform(patch("/api/orders/{id}/pay", orderId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAYEE"));

        // Le stock n'a pas bougé : il avait déjà été décrémenté à la commande.
        assertThat(productRepository.findById(productId).orElseThrow().getStock()).isEqualTo(4);

        // Payer deux fois est refusé.
        mockMvc.perform(patch("/api/orders/{id}/pay", orderId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("INVALID_ORDER_STATE"));

        // Et une commande payée ne peut plus être annulée.
        mockMvc.perform(patch("/api/orders/{id}/cancel", orderId)
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("INVALID_ORDER_STATE"));

        assertThat(productRepository.findById(productId).orElseThrow().getStock()).isEqualTo(4);
    }

    @Test
    @DisplayName("un USER ne voit pas la commande d'un autre, l'ADMIN voit tout")
    void visibilite_selon_le_role() throws Exception {
        Long productId = createProduct("Casque", "89.00", 10);
        String premier = registerAndLogin("client4@example.com");
        String second = registerAndLogin("client5@example.com");

        String response = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + premier)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderBody(productId, 1)))
                .andReturn().getResponse().getContentAsString();
        long orderId = objectMapper.readTree(response).get("id").asLong();

        // Le propriétaire lit sa commande.
        mockMvc.perform(get("/api/orders/{id}", orderId)
                        .header("Authorization", "Bearer " + premier))
                .andExpect(status().isOk());

        // Un autre USER reçoit 404, pas 403 : la commande n'existe pas pour lui.
        mockMvc.perform(get("/api/orders/{id}", orderId)
                        .header("Authorization", "Bearer " + second))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("RESOURCE_NOT_FOUND"));

        // L'ADMIN la lit sans en être propriétaire.
        mockMvc.perform(get("/api/orders/{id}", orderId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        // La liste du second ne contient pas la commande du premier.
        mockMvc.perform(get("/api/orders").header("Authorization", "Bearer " + second))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty());
    }

    @Test
    @DisplayName("un USER ne peut pas créer de produit")
    void creation_produit_reservee_a_l_admin() throws Exception {
        String userToken = registerAndLogin("client6@example.com");

        mockMvc.perform(post("/api/products")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Interdit","description":"x","price":1.00,"stock":1}"""))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("l'inscription refuse un nom absent ou trop court")
    void inscription_exige_un_nom() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"sansnom@example.com","password":"motdepasse123"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.details[0].field").value("fullName"));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"A","email":"nomcourt@example.com","password":"motdepasse123"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));
    }

    @Test
    @DisplayName("le nom du client est renvoyé à l'inscription et dans ses commandes")
    void le_nom_est_renvoye() throws Exception {
        Long productId = createProduct("Lampe", "15.00", 3);

        String registration = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Awa Diallo","email":"awa@example.com","password":"motdepasse123"}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.fullName").value("Awa Diallo"))
                .andReturn().getResponse().getContentAsString();

        String token = objectMapper.readTree(registration).get("token").asText();

        mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderBody(productId, 1)))
                .andExpect(status().isCreated())
                // L'ADMIN voit toutes les commandes : il lui faut le nom du client.
                .andExpect(jsonPath("$.userFullName").value("Awa Diallo"))
                .andExpect(jsonPath("$.userEmail").value("awa@example.com"));
    }

    @Test
    @DisplayName("refuse un mot de passe trop courant")
    void refuse_un_mot_de_passe_courant() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Jean Faible","email":"faible@example.com","password":"motdepasse"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.details[0].field").value("password"));
    }

    @Test
    @DisplayName("refuse un mot de passe dérivé de l'email")
    void refuse_un_mot_de_passe_derive_de_l_email() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Boris Martin","email":"boris@example.com","password":"boris2026"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("password"));
    }

    @Test
    @DisplayName("bloque en 429 après trop de connexions ratées")
    void bloque_apres_trop_de_tentatives() throws Exception {
        String corps = """
                {"email":"inexistant@example.com","password":"mauvaisMotDePasse"}""";

        // Adresse dédiée : la limitation compte par origine, et ce test
        // épuise volontairement son quota. Le partager avec les autres tests
        // les ferait échouer en 429 pour une raison sans rapport.
        RequestPostProcessor attaquant = request -> {
            request.setRemoteAddr("203.0.113.7");
            return request;
        };

        // Les 5 premières échouent normalement en 401.
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/auth/login")
                            .with(attaquant)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(corps))
                    .andExpect(status().isUnauthorized());
        }

        // La sixième est refusée avant même d'être vérifiée.
        mockMvc.perform(post("/api/auth/login")
                        .with(attaquant)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corps))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error").value("TOO_MANY_ATTEMPTS"))
                // Retry-After indique au client quand réessayer.
                .andExpect(header().exists("Retry-After"));
    }

    @Test
    @DisplayName("une route protégée sans jeton renvoie 401 au format ApiError")
    void sans_jeton_401() throws Exception {
        mockMvc.perform(get("/api/orders"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHENTICATED"));
    }

    @Test
    @DisplayName("le catalogue est public et filtrable sans authentification")
    void catalogue_public() throws Exception {
        createProduct("Tapis", "9.90", 50);
        createProduct("Webcam", "120.00", 50);

        mockMvc.perform(get("/api/products").param("search", "web").param("minPrice", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].name").value("Webcam"))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    @DisplayName("deux commandes simultanées ne vendent pas le même stock")
    void le_verrou_empeche_la_survente() throws Exception {
        // Une seule unité disponible, deux acheteurs qui partent en même temps.
        Long productId = createProduct("Dernière pièce", "10.00", 1);
        Long premierId = registerAndGetId("concurrent1@example.com");
        Long secondId = registerAndGetId("concurrent2@example.com");

        CreateOrderRequest request = new CreateOrderRequest(List.of(new OrderItemRequest(productId, 1)));
        CountDownLatch depart = new CountDownLatch(1);
        AtomicInteger reussites = new AtomicInteger();
        AtomicInteger refus = new AtomicInteger();

        Callable<Void> acheteur = () -> {
            // Les deux threads attendent le même signal pour maximiser le
            // recouvrement des deux transactions.
            depart.await();
            try {
                orderService.create(premierId, request);
                reussites.incrementAndGet();
            } catch (InsufficientStockException ex) {
                refus.incrementAndGet();
            }
            return null;
        };
        Callable<Void> autreAcheteur = () -> {
            depart.await();
            try {
                orderService.create(secondId, request);
                reussites.incrementAndGet();
            } catch (InsufficientStockException ex) {
                refus.incrementAndGet();
            }
            return null;
        };

        ExecutorService pool = Executors.newFixedThreadPool(2);
        Future<Void> a = pool.submit(acheteur);
        Future<Void> b = pool.submit(autreAcheteur);
        depart.countDown();
        a.get(30, TimeUnit.SECONDS);
        b.get(30, TimeUnit.SECONDS);
        pool.shutdown();

        // Sans le verrou pessimiste, les deux liraient un stock de 1 et
        // vendraient chacun leur unité : le stock finirait à -1.
        assertThat(reussites.get()).isEqualTo(1);
        assertThat(refus.get()).isEqualTo(1);
        assertThat(productRepository.findById(productId).orElseThrow().getStock()).isZero();
    }

    // --- Utilitaires ----------------------------------------------------

    private Long createProduct(String name, String price, int stock) {
        Product product = productRepository.save(
                new Product(name, name, new BigDecimal(price), stock));
        return product.getId();
    }

    private String orderBody(Long productId, int quantity) {
        return """
                {"items":[{"productId":%d,"quantity":%d}]}""".formatted(productId, quantity);
    }

    private String registerAndLogin(String email) throws Exception {
        String response = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Client de test","email":"%s","password":"motdepasse123"}"""
                                .formatted(email)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        return objectMapper.readTree(response).get("token").asText();
    }

    private Long registerAndGetId(String email) throws Exception {
        String response = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Client de test","email":"%s","password":"motdepasse123"}"""
                                .formatted(email)))
                .andReturn().getResponse().getContentAsString();

        return objectMapper.readTree(response).get("user").get("id").asLong();
    }

    private String login(String email, String password) throws Exception {
        String response = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}""".formatted(email, password)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        JsonNode body = objectMapper.readTree(response);
        return body.get("token").asText();
    }
}
