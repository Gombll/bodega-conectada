package pe.sie.inventory.pos.audit;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {
    @Query("""
           select a from AuditLog a
           where (:merchantId is null or a.merchantId = :merchantId)
             and (:entity is null or a.entity = :entity)
           """)
    Page<AuditLog> search(@Param("merchantId") Long merchantId, @Param("entity") String entity, Pageable pageable);

    long countByEntityAndEntityId(String entity, String entityId);
}
