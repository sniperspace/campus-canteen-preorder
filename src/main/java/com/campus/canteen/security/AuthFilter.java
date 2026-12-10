package com.campus.canteen.security;

import com.campus.canteen.domain.AppUser;
import com.campus.canteen.repo.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class AuthFilter extends OncePerRequestFilter {

    private final TokenService tokens;
    private final UserRepository users;

    public AuthFilter(TokenService tokens, UserRepository users) {
        this.tokens = tokens;
        this.users = users;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return !path.startsWith("/api/") || path.startsWith("/api/auth/login") || path.startsWith("/api/auth/register");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            TokenService.Claims claims = tokens.verify(header.substring(7).trim());
            if (claims != null) {
                AppUser user = users.findById(claims.userId()).orElse(null);
                if (user != null) {
                    AuthContext.set(new AuthContext.Principal(user.getId(), user.getEmail(), user.getRole().name()));
                }
            }
        }
        try {
            chain.doFilter(request, response);
        } finally {
            AuthContext.clear();
        }
    }
}
