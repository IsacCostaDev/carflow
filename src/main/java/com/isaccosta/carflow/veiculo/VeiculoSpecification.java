package com.isaccosta.carflow.veiculo;

import com.isaccosta.carflow.veiculo.dto.VeiculoFiltro;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

public final class VeiculoSpecification {

    private static final char LIKE_ESCAPE_CHAR = '\\';

    private VeiculoSpecification() {
    }

    public static Specification<Veiculo> comFiltro(VeiculoFiltro filtro) {
        return (root, query, cb) -> {
            if (filtro == null) {
                return cb.conjunction();
            }

            List<Predicate> predicates = new ArrayList<>();

            if (filtro.status() != null) {
                predicates.add(cb.equal(root.get("status"), filtro.status()));
            }
            if (filtro.marca() != null && !filtro.marca().isBlank()) {
                predicates.add(cb.like(
                        cb.lower(root.get("marca")),
                        "%" + escapeLike(filtro.marca().trim().toLowerCase()) + "%",
                        LIKE_ESCAPE_CHAR));
            }
            if (filtro.modelo() != null && !filtro.modelo().isBlank()) {
                predicates.add(cb.like(
                        cb.lower(root.get("modelo")),
                        "%" + escapeLike(filtro.modelo().trim().toLowerCase()) + "%",
                        LIKE_ESCAPE_CHAR));
            }
            if (filtro.anoMin() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("anoModelo"), filtro.anoMin()));
            }
            if (filtro.precoMax() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("precoAnuncio"), filtro.precoMax()));
            }
            if (filtro.combustivel() != null) {
                predicates.add(cb.equal(root.get("combustivel"), filtro.combustivel()));
            }
            if (filtro.cambio() != null) {
                predicates.add(cb.equal(root.get("cambio"), filtro.cambio()));
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static String escapeLike(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
