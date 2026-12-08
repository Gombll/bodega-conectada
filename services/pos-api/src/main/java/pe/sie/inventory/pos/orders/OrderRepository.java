package pe.sie.inventory.pos.orders;

import java.time.Instant;
import java.util.Optional;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderRepository extends JpaRepository<CustomerOrder, Long> {
    Optional<CustomerOrder> findByExternalOrderId(String externalOrderId);

    @Query("select o from CustomerOrder o where (:merchantId is null or o.merchantId = :merchantId)")
    Page<CustomerOrder> search(@Param("merchantId") Long merchantId, Pageable pageable);

    @Query("""
           select o from CustomerOrder o
           where (:merchantId is null or o.merchantId = :merchantId) and o.createdAt >= :from and o.createdAt < :to
           order by o.createdAt desc
           """)
    List<CustomerOrder> findBetween(@Param("merchantId") Long merchantId, @Param("from") Instant from,
                                    @Param("to") Instant to, Pageable pageable);

    @Query("""
           select count(o) from CustomerOrder o
           where (:merchantId is null or o.merchantId = :merchantId) and o.status = :status and o.createdAt >= :from
           """)
    long countSince(@Param("merchantId") Long merchantId, @Param("status") OrderStatus status,
                    @Param("from") Instant from);
}
