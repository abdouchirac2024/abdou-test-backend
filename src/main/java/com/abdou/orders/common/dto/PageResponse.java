package com.abdou.orders.common.dto;

import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

/**
 * Enveloppe de pagination renvoyée par l'API.
 *
 * <p>On ne sérialise pas directement le {@code Page} de Spring Data : sa
 * structure JSON n'est pas garantie stable d'une version à l'autre, et elle
 * expose des détails internes (pageable, sort) dont le frontend n'a pas
 * besoin. Ce record fixe un contrat clair et minimal.
 */
public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last
) {

    /** Convertit une page d'entités en page de DTO via {@code mapper}. */
    public static <E, T> PageResponse<T> from(Page<E> page, Function<E, T> mapper) {
        return new PageResponse<>(
                page.getContent().stream().map(mapper).toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isFirst(),
                page.isLast());
    }
}
