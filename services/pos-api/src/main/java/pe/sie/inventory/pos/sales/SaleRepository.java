package pe.sie.inventory.pos.sales;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SaleRepository extends JpaRepository<Sale, Long> {
    Optional<Sale> findByClientRequestId(String clientRequestId);

    @Query("select s from Sale s where (:merchantId is null or s.merchantId = :merchantId)")
    Page<Sale> search(@Param("merchantId") Long merchantId, Pageable pageable);

    @Query("""
           select s from Sale s
           where (:merchantId is null or s.merchantId = :merchantId) and s.createdAt >= :from and s.createdAt < :to
           order by s.createdAt desc
           """)
    List<Sale> findBetween(@Param("merchantId") Long merchantId, @Param("from") Instant from, @Param("to") Instant to,
                           Pageable pageable);

    @Query("select count(s) from Sale s where (:merchantId is null or s.merchantId = :merchantId) and s.createdAt >= :from")
    long countSince(@Param("merchantId") Long merchantId, @Param("from") Instant from);

    @Query("select coalesce(sum(s.total), 0) from Sale s where (:merchantId is null or s.merchantId = :merchantId) and s.createdAt >= :from")
    BigDecimal amountSince(@Param("merchantId") Long merchantId, @Param("from") Instant from);
}
