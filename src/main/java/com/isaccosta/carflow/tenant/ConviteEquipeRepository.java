package com.isaccosta.carflow.tenant;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ConviteEquipeRepository extends JpaRepository<ConviteEquipe, UUID> {

    boolean existsByLojaIdAndEmailConvidadoIgnoreCaseAndStatusAndExpiresAtAfter(
            UUID lojaId,
            String emailConvidado,
            StatusConvite status,
            Instant now);

    @Query("""
            SELECT c FROM ConviteEquipe c
            JOIN FETCH c.loja l
            WHERE LOWER(c.emailConvidado) = LOWER(:email)
              AND c.status = com.isaccosta.carflow.tenant.StatusConvite.PENDENTE
              AND c.expiresAt > :now
              AND l.ativo = true
            ORDER BY c.createdAt DESC
            """)
    List<ConviteEquipe> findPendingByEmail(@Param("email") String email, @Param("now") Instant now);

    @Query("""
            SELECT c FROM ConviteEquipe c
            JOIN FETCH c.loja l
            WHERE c.id = :id
            """)
    Optional<ConviteEquipe> findByIdWithLoja(@Param("id") UUID id);
}
