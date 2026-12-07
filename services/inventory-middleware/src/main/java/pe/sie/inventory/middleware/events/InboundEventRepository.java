package pe.sie.inventory.middleware.events;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InboundEventRepository extends JpaRepository<InboundEvent, UUID> {

    @Query("""
           select e from InboundEvent e
           where e.status in (pe.sie.inventory.middleware.events.InboundStatus.PENDING,
                              pe.sie.inventory.middleware.events.InboundStatus.FAILED)
             and e.nextAttemptAt <= :now
           order by e.createdAt asc
           """)
    List<InboundEvent> findDue(@Param("now") Instant now, Pageable pageable);

    List<InboundEvent> findByAckPendingTrueOrderByUpdatedAtAsc(Pageable pageable);

    @Query("select e from InboundEvent e where (:status is null or e.status = :status)")
    Page<InboundEvent> search(@Param("status") InboundStatus status, Pageable pageable);
}
