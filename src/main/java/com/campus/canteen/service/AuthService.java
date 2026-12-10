package com.campus.canteen.service;

import com.campus.canteen.domain.AppUser;
import com.campus.canteen.domain.Role;
import com.campus.canteen.repo.UserRepository;
import com.campus.canteen.security.ApiException;
import com.campus.canteen.security.PasswordHasher;
import com.campus.canteen.security.TokenService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
public class AuthService {

    public record LoginResult(String token, AppUser user) {}

    private final UserRepository users;
    private final TokenService tokens;

    public AuthService(UserRepository users, TokenService tokens) {
        this.users = users;
        this.tokens = tokens;
    }

    @Transactional
    public AppUser register(String name, String email, String rawPassword) {
        String clean = email == null ? "" : email.trim().toLowerCase();
        if (name == null || name.isBlank()) throw new ApiException(400, "INVALID_NAME", "Name is required");
        if (!clean.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$"))
            throw new ApiException(400, "INVALID_EMAIL", "Enter a valid email address");
        if (rawPassword == null || rawPassword.length() < 6)
            throw new ApiException(400, "WEAK_PASSWORD", "Password must be at least 6 characters");
        if (users.existsByEmailIgnoreCase(clean))
            throw new ApiException(409, "EMAIL_TAKEN", "This email is already registered");

        AppUser user = new AppUser();
        user.setName(name.trim());
        user.setEmail(clean);
        user.setPasswordHash(PasswordHasher.hash(rawPassword));
        user.setRole(Role.STUDENT);
        user.setWalletBalance(new BigDecimal("250.00")); // demo starting balance
        return users.save(user);
    }

    public LoginResult login(String email, String rawPassword) {
        AppUser user = users.findByEmailIgnoreCase(email == null ? "" : email.trim())
                .orElseThrow(() -> new ApiException(401, "BAD_CREDENTIALS", "Email or password is wrong"));
        if (!PasswordHasher.matches(rawPassword, user.getPasswordHash()))
            throw new ApiException(401, "BAD_CREDENTIALS", "Email or password is wrong");
        return new LoginResult(tokens.issue(user.getId(), user.getRole().name()), user);
    }

    public AppUser requireUser(Long id) {
        return users.findById(id).orElseThrow(() -> new ApiException(401, "UNKNOWN_USER", "Please log in again"));
    }
}
