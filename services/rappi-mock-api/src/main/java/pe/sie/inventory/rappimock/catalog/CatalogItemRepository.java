package pe.sie.inventory.rappimock.catalog;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CatalogItemRepository extends JpaRepository<CatalogItem, Long> {
    Optional<CatalogItem> findByMerchantIdAndSku(Long merchantId, String sku);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CatalogItem c where c.merchantId = :merchantId and c.sku = :sku")
    Optional<CatalogItem> lock(@Param("merchantId") Long merchantId, @Param("sku") String sku);

    List<CatalogItem> findByMerchantIdOrderByName(Long merchantId);
    List<CatalogItem> findAllByOrderByMerchantIdAscNameAsc();
}
