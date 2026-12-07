package pe.sie.inventory.pos.auth;

import java.util.List;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.sie.inventory.pos.audit.AuditService;
import pe.sie.inventory.pos.auth.AuthController.TokenResponse;
import pe.sie.inventory.pos.common.ApiException;
import pe.sie.inventory.pos.security.JwtService;
import pe.sie.inventory.pos.user.Role;
import pe.sie.inventory.pos.user.User;
import pe.sie.inventory.pos.user.UserRepository;

@Service
public class AuthService {

    /** Hash BCrypt de referencia para igualar el tiempo de respuesta cuando el usuario no existe. */
    private final String dummyHash;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuditService audit;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService,
                       AuditService audit) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.audit = audit;
        this.dummyHash = passwordEncoder.encode("dummy-password-for-timing");
    }

    @Transactional(readOnly = true)
    public TokenResponse login(String username, String password) {
        User user = userRepository.findByUsername(username).orElse(null);
        boolean ok = user != null
                ? passwordEncoder.matches(password, user.getPasswordHash())
                : passwordEncoder.matches(password, dummyHash) && false;
        if (!ok || !user.isActive()) {
            audit.logAs(username, user != null ? user.getMerchantId() : null, "LOGIN_FAILED", "user",
                    user != null ? user.getId() : null, null);
            throw ApiException.unauthorized("Credenciales inválidas");
        }
        List<String> roles = user.getRoles().stream().map(Role::getName).sorted().toList();
        var issued = jwtService.issue(user.getUsername(), roles, user.getMerchantId());
        audit.logAs(username, user.getMerchantId(), "LOGIN", "user", user.getId(), null);
        return new TokenResponse(issued.token(), "Bearer", issued.expiresAt(), user.getUsername(), roles,
                user.getMerchantId());
    }
}
