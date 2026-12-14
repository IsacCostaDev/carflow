package com.isaccosta.carflow.security;

import com.isaccosta.carflow.common.util.IdGenerator;
import com.isaccosta.carflow.tenant.Usuario;
import com.isaccosta.carflow.tenant.LojaMembro;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;

@Service
public class JwtService {

    private static final String CLAIM_TOKEN_TYPE = "token_type";
    private static final String TYPE_ACCESS = "ACCESS";
    private static final String TYPE_REFRESH = "REFRESH";

    public record TokenPayload(UUID userId, UUID lojaId, String email, String role) {
    }

    @Value("${security.jwt.secret}")
    private String secretKey;

    @Value("${security.jwt.access-token-expiration-ms}")
    private long accessTokenExpirationMs;

    @Value("${security.jwt.refresh-token-expiration-ms}")
    private long refreshTokenExpirationMs;

    public long getRefreshTokenExpirationMs() {
        return refreshTokenExpirationMs;
    }

    public String generateAccessToken(Usuario usuario, LojaMembro membro) {
        return buildToken(usuario, membro, accessTokenExpirationMs, TYPE_ACCESS);
    }

    public String generateRefreshToken(Usuario usuario, LojaMembro membro) {
        return buildToken(usuario, membro, refreshTokenExpirationMs, TYPE_REFRESH);
    }

    public Optional<TokenPayload> parseAccessToken(String token) {
        return parseTokenOfType(token, TYPE_ACCESS);
    }

    public Optional<TokenPayload> parseRefreshToken(String token) {
        return parseTokenOfType(token, TYPE_REFRESH);
    }

    private Optional<TokenPayload> parseTokenOfType(String token, String expectedType) {
        try {
            Claims claims = extractAllClaims(token);
            String tokenType = claims.get(CLAIM_TOKEN_TYPE, String.class);
            if (!expectedType.equals(tokenType)) {
                return Optional.empty();
            }

            String sub = claims.getSubject();
            String lojaId = claims.get("loja_id", String.class);
            String email = claims.get("email", String.class);
            String role = claims.get("role", String.class);
            if (sub == null || lojaId == null || email == null || role == null) {
                return Optional.empty();
            }

            return Optional.of(new TokenPayload(
                    UUID.fromString(sub),
                    UUID.fromString(lojaId),
                    email,
                    role));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private String buildToken(Usuario usuario, LojaMembro membro, long expirationMs, String tokenType) {
        long now = System.currentTimeMillis();

        return Jwts.builder()
                .id(IdGenerator.v7().toString())
                .subject(usuario.getId().toString())
                .claim("loja_id", membro.getLoja().getId().toString())
                .claim("email", usuario.getEmail())
                .claim("nome", usuario.getNome())
                .claim("role", membro.getRole().name())
                .claim(CLAIM_TOKEN_TYPE, tokenType)
                .issuedAt(new Date(now))
                .expiration(new Date(now + expirationMs))
                .signWith(getSigningKey())
                .compact();
    }

    private Claims extractAllClaims(String token) {
        return Jwts.parser()
                .verifyWith(getSigningKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    private SecretKey getSigningKey() {
        byte[] keyBytes = Decoders.BASE64.decode(secretKey);
        return Keys.hmacShaKeyFor(keyBytes);
    }
}