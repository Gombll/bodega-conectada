package pe.sie.inventory.pos.merchant;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import pe.sie.inventory.pos.audit.AuditService;
import pe.sie.inventory.pos.common.ApiException;
import pe.sie.inventory.pos.security.CurrentUser;
import pe.sie.inventory.pos.security.MerchantAccessGuard;

@RestController
@RequestMapping("/api/merchants")
@Tag(name = "Comercios", description = "RF03")
public class MerchantController {

    public record MerchantRequest(
            @NotBlank @Size(max = 150) String name,
            @NotBlank @Pattern(regexp = "\\d{11}", message = "el RUC debe tener 11 dígitos") String ruc,
            @Size(max = 250) String address,
            @Size(max = 30) String phone,
            Boolean active) {}

    public record MerchantResponse(Long id, String name, String ruc, String address, String phone,
                                   boolean active, Instant createdAt) {
        static MerchantResponse from(Merchant m) {
            return new MerchantResponse(m.getId(), m.getName(), m.getRuc(), m.getAddress(), m.getPhone(),
                    m.isActive(), m.getCreatedAt());
        }
    }

    private final MerchantRepository repository;
    private final MerchantAccessGuard guard;
    private final CurrentUser currentUser;
    private final AuditService audit;

    public MerchantController(MerchantRepository repository, MerchantAccessGuard guard, CurrentUser currentUser,
                              AuditService audit) {
        this.repository = repository;
        this.guard = guard;
        this.currentUser = currentUser;
        this.audit = audit;
    }

    @GetMapping
    public List<MerchantResponse> list() {
        if (guard.isGlobal()) {
            return repository.findAll(Sort.by("name")).stream().map(MerchantResponse::from).toList();
        }
        Long own = currentUser.merchantId();
        return own == null ? List.of() : repository.findById(own).map(MerchantResponse::from).stream().toList();
    }

    @GetMapping("/{id}")
    public MerchantResponse get(@PathVariable Long id) {
        guard.check(id);
        return repository.findById(id).map(MerchantResponse::from)
                .orElseThrow(() -> ApiException.notFound("Comercio", id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN_GENERAL')")
    @Transactional
    public MerchantResponse create(@Valid @RequestBody MerchantRequest r) {
        if (repository.existsByRuc(r.ruc())) {
            throw ApiException.conflict("RUC_EXISTS", "Ya existe un comercio con RUC " + r.ruc());
        }
        Merchant m = repository.save(new Merchant(r.name().trim(), r.ruc(), r.address(), r.phone()));
        audit.log(m.getId(), "CREATE", "merchant", m.getId(), m.getName());
        return MerchantResponse.from(m);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN_GENERAL')")
    @Transactional
    public MerchantResponse update(@PathVariable Long id, @Valid @RequestBody MerchantRequest r) {
        Merchant m = repository.findById(id).orElseThrow(() -> ApiException.notFound("Comercio", id));
        if (!m.getRuc().equals(r.ruc()) && repository.existsByRuc(r.ruc())) {
            throw ApiException.conflict("RUC_EXISTS", "Ya existe un comercio con RUC " + r.ruc());
        }
        m.setName(r.name().trim());
        m.setRuc(r.ruc());
        m.setAddress(r.address());
        m.setPhone(r.phone());
        if (r.active() != null) m.setActive(r.active());
        audit.log(id, "UPDATE", "merchant", id, m.getName());
        return MerchantResponse.from(m);
    }
}
