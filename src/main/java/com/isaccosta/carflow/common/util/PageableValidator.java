package com.isaccosta.carflow.common.util;

import com.isaccosta.carflow.common.exception.ParametroInvalidoException;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.Set;

/**
 * Impede ordenação por campos sigilosos (ex.: precoCompra na vitrine pública ou
 * para perfil VENDEDOR) e evita erros 500 por propriedades inexistentes.
 */
public final class PageableValidator {

    private PageableValidator() {
    }

    public static void validateSort(Pageable pageable, Set<String> allowedProperties) {
        if (pageable == null || pageable.getSort().isUnsorted()) {
            return;
        }
        for (Sort.Order order : pageable.getSort()) {
            if (!allowedProperties.contains(order.getProperty())) {
                throw new ParametroInvalidoException(
                        "Campo de ordenação não permitido: %s".formatted(order.getProperty()));
            }
        }
    }
}
