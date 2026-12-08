package pe.sie.inventory.pos.inventory;

import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InventoryMovementRepository extends JpaRepository<InventoryMovement, Long> {
    @Query("""
           select m from InventoryMovement m
           where (:merchantId is null or m.merchantId = :merchantId)
             and (:productId is null or m.productId = :productId)
           """)
    Page<InventoryMovement> search(@Param("merchantId") Long merchantId, @Param("productId") Long productId,
                                   Pageable pageable);

    long countByProductId(Long productId);

    List<InventoryMovement> findByReferenceTypeAndReferenceIdIn(String referenceType, java.util.Collection<Long> referenceIds);
}
