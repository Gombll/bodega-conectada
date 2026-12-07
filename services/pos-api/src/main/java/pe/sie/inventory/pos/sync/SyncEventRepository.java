package pe.sie.inventory.pos.sync;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SyncEventRepository extends JpaRepository<SyncEvent, UUID> {

    /** Pendientes vencidos + enviados sin respuesta (timeout), en orden de creación. */
    @Query("""
           select e from SyncEvent e
           where (e.status = pe.sie.inventory.pos.sync.SyncStatus.PENDING and e.nextAttemptAt <= :now)
              or (e.status = pe.sie.inventory.pos.sync.SyncStatus.SENT and e.updatedAt <= :sentBefore)
           order by e.createdAt asc
           """)
    List<SyncEvent> findDue(@Param("now") Instant now, @Param("sentBefore") Instant sentBefore, Pageable pageable);

    @Query("""
           select e from SyncEvent e
           where (:merchantId is null or e.merchantId = :merchantId)
             and (:status is null or e.status = :status)
           """)
    Page<SyncEvent> search(@Param("merchantId") Long merchantId, @Param("status") SyncStatus status, Pageable pageable);

    @Query("select count(e) from SyncEvent e where (:merchantId is null or e.merchantId = :merchantId) and e.status = :status")
    long countByStatus(@Param("merchantId") Long merchantId, @Param("status") SyncStatus status);
}
