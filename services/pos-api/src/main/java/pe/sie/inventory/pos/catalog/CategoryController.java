package pe.sie.inventory.pos.catalog;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import pe.sie.inventory.pos.audit.AuditService;
import pe.sie.inventory.pos.catalog.CatalogDtos.CategoryRequest;
import pe.sie.inventory.pos.catalog.CatalogDtos.CategoryResponse;
import pe.sie.inventory.pos.common.ApiException;
import pe.sie.inventory.pos.merchant.MerchantRepository;
import pe.sie.inventory.pos.security.MerchantAccessGuard;

@RestController
@RequestMapping("/api/categories")
@Tag(name = "Categorías", description = "RF04")
public class CategoryController {

    private final CategoryRepository repository;
    private final MerchantRepository merchantRepository;
    private final MerchantAccessGuard guard;
    private final AuditService audit;

    public CategoryController(CategoryRepository repository, MerchantRepository merchantRepository,
                              MerchantAccessGuard guard, AuditService audit) {
        this.repository = repository;
        this.merchantRepository = merchantRepository;
        this.guard = guard;
        this.audit = audit;
    }

    @GetMapping
    public List<CategoryResponse> list(@RequestParam(required = false) Long merchantId) {
        return repository.findByMerchantIdOrderByName(guard.require(merchantId)).stream()
                .map(CategoryResponse::from).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN_GENERAL','ADMIN_COMERCIO')")
    @Transactional
    public CategoryResponse create(@Valid @RequestBody CategoryRequest request) {
        Long merchantId = guard.require(request.merchantId());
        if (!merchantRepository.existsById(merchantId)) throw ApiException.notFound("Comercio", merchantId);
        if (repository.existsByMerchantIdAndNameIgnoreCase(merchantId, request.name().trim())) {
            throw ApiException.conflict("CATEGORY_EXISTS", "Ya existe la categoría " + request.name());
        }
        Category saved = repository.save(new Category(merchantId, request.name().trim()));
        audit.log(merchantId, "CREATE", "category", saved.getId(), saved.getName());
        return CategoryResponse.from(saved);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN_GENERAL','ADMIN_COMERCIO')")
    @Transactional
    public CategoryResponse update(@PathVariable Long id, @Valid @RequestBody CategoryRequest request) {
        Category category = repository.findById(id).orElseThrow(() -> ApiException.notFound("Categoría", id));
        guard.check(category.getMerchantId());
        category.setName(request.name().trim());
        if (request.active() != null) category.setActive(request.active());
        audit.log(category.getMerchantId(), "UPDATE", "category", id, category.getName());
        return CategoryResponse.from(category);
    }
}
