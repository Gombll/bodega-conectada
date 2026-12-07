package pe.sie.inventory.pos.security;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/** Emite JWT HS256 con roles y comercio del usuario. */
@Service
public class JwtService {

    private final JwtEncoder encoder;
    private final JwtProperties props;

    public JwtService(JwtEncoder encoder, JwtProperties props) {
        this.encoder = encoder;
        this.props = props;
    }

    public IssuedToken issue(String username, List<String> roles, Long merchantId) {
        return issue(username, roles, merchantId, Duration.ofMinutes(props.expirationMinutes()));
    }

    /** Token corto para llamadas servicio a servicio (outbox relay -> middleware). */
    public String issueServiceToken(String serviceName) {
        return issue(serviceName, List.of(Roles.SISTEMA_EXTERNO), null, Duration.ofMinutes(10)).token();
    }

    private IssuedToken issue(String subject, List<String> roles, Long merchantId, Duration ttl) {
        Instant now = Instant.now();
        Instant exp = now.plus(ttl);
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(props.issuer())
                .subject(subject)
                .issuedAt(now)
                .expiresAt(exp)
                .claim("roles", roles);
        if (merchantId != null) {
            claims.claim("merchantId", merchantId);
        }
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
        return new IssuedToken(token, exp);
    }

    public record IssuedToken(String token, Instant expiresAt) {}
}
