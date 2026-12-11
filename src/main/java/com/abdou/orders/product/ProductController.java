package com.abdou.orders.product;

import com.abdou.orders.common.dto.PageResponse;
import com.abdou.orders.product.dto.ProductResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.DecimalMin;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

@RestController
@RequestMapping("/api/products")
@Validated
@Tag(name = "Produits", description = "Catalogue public et gestion réservée à l'ADMIN")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    /**
     * Liste publique paginée. {@code @PageableDefault} impose une taille par
     * défaut et {@code spring.data.web.pageable.max-page-size} plafonne ce que
     * le client peut demander : sans cela, {@code ?size=100000} ferait tomber
     * l'API.
     */
    @GetMapping
    @Operation(summary = "Lister les produits",
            description = "Liste paginée, publique, avec recherche par nom et filtres de prix")
    public ResponseEntity<PageResponse<ProductResponse>> list(
            @Parameter(description = "Recherche partielle sur le nom, insensible à la casse")
            @RequestParam(required = false) String search,

            @Parameter(description = "Prix minimum inclus")
            @RequestParam(required = false) @DecimalMin("0.0") BigDecimal minPrice,

            @Parameter(description = "Prix maximum inclus")
            @RequestParam(required = false) @DecimalMin("0.0") BigDecimal maxPrice,

            @PageableDefault(size = 12, sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {

        return ResponseEntity.ok(PageResponse.from(
                productService.search(search, minPrice, maxPrice, pageable),
                ProductResponse::from));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter un produit")
    public ResponseEntity<ProductResponse> getOne(@PathVariable Long id) {
        return ResponseEntity.ok(ProductResponse.from(productService.getById(id)));
    }
}
