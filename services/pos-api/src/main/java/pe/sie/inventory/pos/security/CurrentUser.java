package pe.sie.inventory.pos.security;

import java.util.Collection;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/** Acceso a la identidad del token de la petición en curso. */
@Component
public class CurrentUser {

    public String username() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.isAuthenticated() ? auth.getName() : "system";
    }

    public Long merchantId() {
        Jwt jwt = jwt();
        if (jwt == null) return null;
        Object value = jwt.getClaim("merchantId");
        return value instanceof Number n ? n.longValue() : null;
    }

    public boolean hasRole(String role) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return false;
        String authority = "ROLE_" + role;
        return auth.getAuthorities().stream().anyMatch(a -> authority.equals(a.getAuthority()));
    }

    public boolean hasAnyRole(String... roles) {
        for (String r : roles) {
            if (hasRole(r)) return true;
        }
        return false;
    }

    public List<String> roles() {
        Jwt jwt = jwt();
        if (jwt == null) return List.of();
        Collection<String> roles = jwt.getClaimAsStringList("roles");
        return roles == null ? List.of() : List.copyOf(roles);
    }

    private Jwt jwt() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth instanceof JwtAuthenticationToken t ? t.getToken() : null;
    }
}
