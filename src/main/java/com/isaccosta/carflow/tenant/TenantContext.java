package com.isaccosta.carflow.tenant;

import java.util.UUID;
import java.util.function.Supplier;

public final class TenantContext {

    private static final ThreadLocal<UUID> CURRENT_TENANT = new ThreadLocal<>();

    private TenantContext() {
    }

    public static void setTenantId(UUID tenantId) {
        CURRENT_TENANT.set(tenantId);
    }

    public static UUID getTenantId() {
        return CURRENT_TENANT.get();
    }

    public static void clear() {
        CURRENT_TENANT.remove();
    }

    /**
     * Executa a ação com o tenant informado e, ao final, RESTAURA o tenant
     * anterior (em vez de apagá-lo).
     *
     * IMPORTANTE: o Hibernate lê o tenant no momento em que a Session é aberta.
     * Por isso, a ação deve ABRIR a transação (ex.: TransactionTemplate) depois
     * que este método já definiu o tenant. Chamar isto de dentro de um método
     * já anotado com @Transactional não tem efeito na Session corrente.
     */
    public static <T> T callAs(UUID tenantId, Supplier<T> action) {
        UUID previous = CURRENT_TENANT.get();
        CURRENT_TENANT.set(tenantId);
        try {
            return action.get();
        } finally {
            if (previous == null) {
                CURRENT_TENANT.remove();
            } else {
                CURRENT_TENANT.set(previous);
            }
        }
    }
}
