package com.campus.canteen.web;

import com.campus.canteen.domain.AppUser;
import com.campus.canteen.security.AuthContext;
import com.campus.canteen.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/register")
    public Dtos.AuthResponse register(@Valid @RequestBody Dtos.RegisterRequest req) {
        AppUser user = auth.register(req.name(), req.email(), req.password());
        AuthService.LoginResult result = auth.login(req.email(), req.password());
        return new Dtos.AuthResponse(result.token(), Dtos.UserView.of(user));
    }

    @PostMapping("/login")
    public Dtos.AuthResponse login(@Valid @RequestBody Dtos.LoginRequest req) {
        AuthService.LoginResult result = auth.login(req.email(), req.password());
        return new Dtos.AuthResponse(result.token(), Dtos.UserView.of(result.user()));
    }

    @GetMapping("/me")
    public Dtos.UserView me() {
        Long id = AuthContext.requireUserId();
        return Dtos.UserView.of(auth.requireUser(id));
    }
}
