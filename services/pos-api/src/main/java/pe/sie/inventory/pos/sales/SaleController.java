package pe.sie.inventory.pos.sales;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import pe.sie.inventory.pos.common.ApiException;
import pe.sie.inventory.pos.common.PageResponse;
import pe.sie.inventory.pos.sales.SaleDtos.CreateSaleRequest;
import pe.sie.inventory.pos.sales.SaleDtos.SaleResponse;
import pe.sie.inventory.pos.security.MerchantAccessGuard;

@RestController
@RequestMapping("/api/sales")
@Tag(name = "Ventas", description = "RF07, RF09: venta presencial con descuento automático de stock")
public class SaleController {

    private final SaleService saleService;
    private final SaleRepository saleRepository;
    private final MerchantAccessGuard guard;

    public SaleController(SaleService saleService, SaleRepository saleRepository, MerchantAccessGuard guard) {
        this.saleService = saleService;
        this.saleRepository = saleRepository;
        this.guard = guard;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('VENDEDOR','ADMIN_COMERCIO','ADMIN_GENERAL')")
    @Operation(summary = "Registrar venta presencial",
            description = "Enviar Idempotency-Key (UUID generado por el POS) para que un reintento no duplique la venta. "
                    + "201 = venta nueva, 200 = venta ya registrada con esa clave.")
    public ResponseEntity<SaleResponse> create(
            @Parameter(description = "UUID único por venta") @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @Valid @RequestBody CreateSaleRequest request) {
        var result = saleService.register(request, key);
        return ResponseEntity.status(result.replayed() ? HttpStatus.OK : HttpStatus.CREATED)
                .body(result.sale());
    }

    @GetMapping
    @Transactional(readOnly = true)
    public PageResponse<SaleResponse> list(@RequestParam(required = false) Long merchantId,
                                           @RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "50") int size) {
        var result = saleRepository.search(guard.resolve(merchantId),
                PageRequest.of(page, Math.min(size, 200), Sort.by(Sort.Direction.DESC, "id")));
        return PageResponse.of(result, SaleResponse::from);
    }

    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    public SaleResponse get(@PathVariable Long id) {
        Sale sale = saleRepository.findById(id).orElseThrow(() -> ApiException.notFound("Venta", id));
        guard.check(sale.getMerchantId());
        return SaleResponse.from(sale);
    }
}
