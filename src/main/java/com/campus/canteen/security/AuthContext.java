package com.campus.canteen.security;

/** Per-request authenticated identity, filled by AuthFilter. */
public final class AuthContext {
    public record Principal(Long userId, String email, String role) {}

    private static final ThreadLocal<Principal> CURRENT = new ThreadLocal<>();

    private AuthContext() {}

    public static void set(Principal p) { CURRENT.set(p); }
    public static Principal get() { return CURRENT.get(); }
    public static void clear() { CURRENT.remove(); }

    public static Long requireUserId() {
        Principal p = CURRENT.get();
        if (p == null) throw new ApiException(401, "UNAUTHENTICATED", "Login required");
        return p.userId();
    }

    public static String requireRole(String... allowed) {
        Principal p = CURRENT.get();
        if (p == null) throw new ApiException(401, "UNAUTHENTICATED", "Login required");
        for (String a : allowed) if (a.equals(p.role())) return p.role();
        throw new ApiException(403, "FORBIDDEN", "You do not have access to this action");
    }
}
