package pe.sie.inventory.pos.user;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import pe.sie.inventory.pos.audit.AuditService;
import pe.sie.inventory.pos.common.ApiException;
import pe.sie.inventory.pos.common.PageResponse;
import pe.sie.inventory.pos.merchant.Merchant;
import pe.sie.inventory.pos.merchant.MerchantRepository;
import pe.sie.inventory.pos.security.MerchantAccessGuard;
import pe.sie.inventory.pos.security.Roles;

@RestController
@RequestMapping("/api/users")
@PreAuthorize("hasAnyRole('ADMIN_GENERAL','ADMIN_COMERCIO')")
@Tag(name = "Usuarios", description = "RF02: usuarios y roles")
public class UserController {

    /** Roles que un ADMIN_COMERCIO puede asignar dentro de su propio comercio. */
    private static final Set<String> MERCHANT_ASSIGNABLE = Set.of(Roles.ADMIN_COMERCIO, Roles.VENDEDOR);
    /** Roles que exigen pertenecer a un comercio. */
    private static final Set<String> MERCHANT_BOUND = Set.of(Roles.ADMIN_COMERCIO, Roles.VENDEDOR);

    public record CreateUserRequest(
            @NotBlank @Size(min = 3, max = 60) @Pattern(regexp = "[a-zA-Z0-9._-]+") String username,
            @NotBlank @Size(min = 8, max = 72) String password,
            @NotBlank @Size(max = 150) String fullName,
            Long merchantId,
            @NotEmpty List<String> roles) {}

    public record UpdateUserRequest(
            @NotBlank @Size(max = 150) String fullName,
            @Size(min = 8, max = 72) String password,
            Boolean active,
            List<String> roles) {}

    public record UserResponse(Long id, String username, String fullName, Long merchantId, boolean active,
                               List<String> roles, Instant createdAt) {
        static UserResponse from(User u) {
            return new UserResponse(u.getId(), u.getUsername(), u.getFullName(), u.getMerchantId(), u.isActive(),
                    u.getRoles().stream().map(Role::getName).sorted().toList(), u.getCreatedAt());
        }
    }

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final MerchantRepository merchantRepository;
    private final PasswordEncoder passwordEncoder;
    private final MerchantAccessGuard guard;
    private final AuditService audit;

    public UserController(UserRepository userRepository, RoleRepository roleRepository,
                          MerchantRepository merchantRepository, PasswordEncoder passwordEncoder,
                          MerchantAccessGuard guard, AuditService audit) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.merchantRepository = merchantRepository;
        this.passwordEncoder = passwordEncoder;
        this.guard = guard;
        this.audit = audit;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public PageResponse<UserResponse> list(@RequestParam(required = false) Long merchantId,
                                           @RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "50") int size) {
        Long effective = guard.resolve(merchantId);
        var pageable = PageRequest.of(page, Math.min(size, 200), Sort.by("username"));
        var result = effective == null ? userRepository.findAll(pageable)
                : userRepository.findByMerchant_Id(effective, pageable);
        return PageResponse.of(result, UserResponse::from);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public UserResponse create(@Valid @RequestBody CreateUserRequest r) {
        if (userRepository.existsByUsername(r.username())) {
            throw ApiException.conflict("USERNAME_EXISTS", "El usuario " + r.username() + " ya existe");
        }
        Set<Role> roles = resolveRoles(r.roles());
        Merchant merchant = null;
        if (r.merchantId() != null || !guard.isGlobal()) {
            Long merchantId = guard.require(r.merchantId());
            merchant = merchantRepository.findById(merchantId)
                    .orElseThrow(() -> ApiException.notFound("Comercio", merchantId));
        }
        validateRoles(roles, merchant);
        User user = new User(r.username(), passwordEncoder.encode(r.password()), r.fullName().trim(), merchant);
        user.getRoles().addAll(roles);
        user = userRepository.save(user);
        audit.log(user.getMerchantId(), "CREATE", "user", user.getId(), "username=" + user.getUsername() + " roles=" + r.roles());
        return UserResponse.from(user);
    }

    @PutMapping("/{id}")
    @Transactional
    public UserResponse update(@PathVariable Long id, @Valid @RequestBody UpdateUserRequest r) {
        User user = userRepository.findById(id).orElseThrow(() -> ApiException.notFound("Usuario", id));
        if (user.getMerchantId() == null && !guard.isGlobal()) {
            throw ApiException.forbidden("No puede modificar usuarios globales");
        }
        guard.check(user.getMerchantId());
        user.setFullName(r.fullName().trim());
        if (r.password() != null) user.setPasswordHash(passwordEncoder.encode(r.password()));
        if (r.active() != null) user.setActive(r.active());
        if (r.roles() != null && !r.roles().isEmpty()) {
            Set<Role> roles = resolveRoles(r.roles());
            validateRoles(roles, user.getMerchant());
            user.getRoles().clear();
            user.getRoles().addAll(roles);
        }
        audit.log(user.getMerchantId(), "UPDATE", "user", id, "username=" + user.getUsername());
        return UserResponse.from(user);
    }

    private Set<Role> resolveRoles(List<String> names) {
        Set<String> wanted = new HashSet<>(names);
        List<Role> found = roleRepository.findByNameIn(wanted);
        if (found.size() != wanted.size()) {
            throw ApiException.badRequest("INVALID_ROLE", "Rol inexistente en " + names);
        }
        return new HashSet<>(found);
    }

    private void validateRoles(Set<Role> roles, Merchant merchant) {
        for (Role role : roles) {
            if (!guard.isGlobal() && !MERCHANT_ASSIGNABLE.contains(role.getName())) {
                throw ApiException.forbidden("No puede asignar el rol " + role.getName());
            }
            if (MERCHANT_BOUND.contains(role.getName()) && merchant == null) {
                throw ApiException.badRequest("MERCHANT_REQUIRED", "El rol " + role.getName() + " requiere merchantId");
            }
        }
    }
}
