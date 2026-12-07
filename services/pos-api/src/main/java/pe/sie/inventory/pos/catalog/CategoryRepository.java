package pe.sie.inventory.pos.catalog;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CategoryRepository extends JpaRepository<Category, Long> {
    List<Category> findByMerchantIdOrderByName(Long merchantId);
    boolean existsByMerchantIdAndNameIgnoreCase(Long merchantId, String name);
}
