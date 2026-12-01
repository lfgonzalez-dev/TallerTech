package com.tallertech.backend.security;

import com.tallertech.backend.repository.UserRepository;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtService jwt;
    private final UserRepository users;
    private final SecurityErrors errors;
    public JwtAuthenticationFilter(JwtService jwt, UserRepository users, SecurityErrors errors) {
        this.jwt = jwt; this.users = users; this.errors = errors;
    }
    // Endpoints públicos: un token caducado enviado por error no debe bloquearlos.
    static final java.util.Set<String> PUBLIC_POSTS = java.util.Set.of("/api/auth/login", "/api/auth/register",
            "/api/auth/password-reset/request", "/api/auth/password-reset/confirm");
    @Override protected boolean shouldNotFilter(HttpServletRequest request) {
        return request.getMethod().equals("POST") && PUBLIC_POSTS.contains(request.getServletPath());
    }
    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                              FilterChain chain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null) {
            try {
                if (!header.startsWith("Bearer ")) throw new IllegalArgumentException();
                var session = jwt.parse(header.substring(7));
                // Cuentas pendientes/desactivadas o tokens revocados (cambio de contraseña) no se autentican.
                var user = users.findById(session.userId())
                        .filter(u -> u.getPasswordHash() != null && u.isActive() && u.getTokenVersion() == session.tokenVersion())
                        .orElseThrow(IllegalArgumentException::new);
                var auth = new UsernamePasswordAuthenticationToken(user.getId(), null, List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_" + com.tallertech.backend.service.Roles.normalize(user.getRole()))));
                SecurityContextHolder.getContext().setAuthentication(auth);
            } catch (JwtException | IllegalArgumentException ex) {
                SecurityContextHolder.clearContext();
                errors.write(response, 401, "Sesión inválida o expirada");
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
