package com.tallertech.backend.security;

import com.tallertech.backend.entity.User;
import io.jsonwebtoken.*;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import javax.crypto.SecretKey;
import java.util.Date;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class JwtService {
    public record Session(String userId, int tokenVersion) {}
    private final SecretKey key;
    private final long expiration;
    // Sesión con "Recordarme": dura más, pero cada petición sigue validando estado y versión del token,
    // así que desactivar la cuenta o cambiar la contraseña la revoca igual.
    private final long rememberExpiration;
    public JwtService(@Value("${app.jwt.secret}") String secret,
                      @Value("${app.jwt.expiration-ms}") long expiration,
                      @Value("${app.jwt.remember-expiration-ms:2592000000}") long rememberExpiration) {
        key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(secret));
        if (expiration <= 0 || rememberExpiration <= 0) throw new IllegalArgumentException("JWT expiration must be positive");
        this.expiration = expiration;
        this.rememberExpiration = Math.max(expiration, rememberExpiration);
    }
    public long getExpiration() { return expiration; }
    public long getExpiration(boolean remember) { return remember ? rememberExpiration : expiration; }
    public String issue(User user) { return issue(user, false); }
    public String issue(User user, boolean remember) {
        long expiration = getExpiration(remember);
        long now = System.currentTimeMillis();
        return Jwts.builder().subject(user.getId()).issuer("tallertech")
                .claim("email", user.getEmail()).claim("role", user.getRole())
                .claim("ver", user.getTokenVersion())
                .issuedAt(new Date(now)).expiration(new Date(now + expiration))
                .signWith(key, Jwts.SIG.HS256).compact();
    }
    public String userId(String token) { return parse(token).userId(); }
    /** Los tokens emitidos antes de existir "ver" cuentan como versión 0. */
    public Session parse(String token) {
        Claims claims = Jwts.parser().verifyWith(key).requireIssuer("tallertech").build()
                .parseSignedClaims(token).getPayload();
        Integer version = claims.get("ver", Integer.class);
        return new Session(claims.getSubject(), version == null ? 0 : version);
    }
}
