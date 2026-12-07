package pe.sie.inventory.pos.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "security.jwt")
public record JwtProperties(String secret, long expirationMinutes, String issuer) {
    public JwtProperties {
        if (secret == null || secret.length() < 32) {
            throw new IllegalStateException(
                    "security.jwt.secret (JWT_SECRET) es obligatorio y debe tener al menos 32 caracteres");
        }
    }
}
