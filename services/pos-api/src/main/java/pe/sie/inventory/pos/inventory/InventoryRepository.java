package pe.sie.inventory.pos.inventory;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InventoryRepository extends JpaRepository<Inventory, Long> {

    Optional<Inventory> findByProductId(Long productId);

    /** SELECT ... FOR UPDATE: serializa las escrituras concurrentes sobre el mismo producto (RNF04). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Inventory i join fetch i.product where i.product.id = :productId")
    Optional<Inventory> lockByProductId(@Param("productId") Long productId);

    @Query(value = """
           select i from Inventory i join fetch i.product p
           where (:merchantId is null or i.merchantId = :merchantId)
             and p.active = true
             and (:q is null or lower(p.name) like lower(concat('%', cast(:q as string), '%'))
                  or lower(p.sku) like lower(concat('%', cast(:q as string), '%')))
           """,
           countQuery = """
           select count(i) from Inventory i join i.product p
           where (:merchantId is null or i.merchantId = :merchantId)
             and p.active = true
             and (:q is null or lower(p.name) like lower(concat('%', cast(:q as string), '%'))
                  or lower(p.sku) like lower(concat('%', cast(:q as string), '%')))
           """)
    Page<Inventory> search(@Param("merchantId") Long merchantId, @Param("q") String q, Pageable pageable);

    @Query("""
           select i from Inventory i join fetch i.product p
           where (:merchantId is null or i.merchantId = :merchantId)
             and p.active = true and i.quantity <= p.lowStockThreshold
           order by i.quantity asc
           """)
    List<Inventory> findLowStock(@Param("merchantId") Long merchantId);

    @Query("""
           select coalesce(sum(i.quantity), 0) from Inventory i join i.product p
           where (:merchantId is null or i.merchantId = :merchantId) and p.active = true
           """)
    long totalUnits(@Param("merchantId") Long merchantId);
}
