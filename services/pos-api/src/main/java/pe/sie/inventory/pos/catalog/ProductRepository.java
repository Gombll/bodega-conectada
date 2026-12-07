package pe.sie.inventory.pos.catalog;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductRepository extends JpaRepository<Product, Long> {
    boolean existsByMerchantIdAndSku(Long merchantId, String sku);
    Optional<Product> findByMerchantIdAndSku(Long merchantId, String sku);
    List<Product> findByMerchantIdAndSkuIn(Long merchantId, Collection<String> skus);
    long countByMerchantIdAndActiveTrue(Long merchantId);
    long countByActiveTrue();

    @Query("""
           select p from Product p
           where (:merchantId is null or p.merchantId = :merchantId)
             and (:includeInactive = true or p.active = true)
             and (:q is null or lower(p.name) like lower(concat('%', cast(:q as string), '%'))
                  or lower(p.sku) like lower(concat('%', cast(:q as string), '%')))
           """)
    Page<Product> search(@Param("merchantId") Long merchantId, @Param("q") String q,
                         @Param("includeInactive") boolean includeInactive, Pageable pageable);
}
