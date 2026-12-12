package com.isaccosta.carflow.tenant;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface LojaMembroRepository extends JpaRepository<LojaMembro, UUID> {

    @Query("""
            SELECT m FROM LojaMembro m
            JOIN FETCH m.loja l
            WHERE m.usuario.id = :usuarioId
              AND m.ativo = true
              AND l.ativo = true
            ORDER BY m.createdAt ASC
            """)
    List<LojaMembro> findActiveMembershipsByUsuarioId(@Param("usuarioId") UUID usuarioId);

    @Query("""
            SELECT m FROM LojaMembro m
            JOIN FETCH m.usuario u
            JOIN FETCH m.loja l
            WHERE u.id = :usuarioId
              AND l.id = :lojaId
              AND u.ativo = true
              AND m.ativo = true
              AND l.ativo = true
            """)
    Optional<LojaMembro> findActiveMembership(@Param("usuarioId") UUID usuarioId, @Param("lojaId") UUID lojaId);

    boolean existsByLojaIdAndUsuarioIdAndAtivoTrue(UUID lojaId, UUID usuarioId);
}