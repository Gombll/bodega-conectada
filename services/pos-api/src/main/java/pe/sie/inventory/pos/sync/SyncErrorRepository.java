package pe.sie.inventory.pos.sync;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SyncErrorRepository extends JpaRepository<SyncError, Long> {
    List<SyncError> findBySyncEventIdOrderByCreatedAtAsc(UUID syncEventId);
}
