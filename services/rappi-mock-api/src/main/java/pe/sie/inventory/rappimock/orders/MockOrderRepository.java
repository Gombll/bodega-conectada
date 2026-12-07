package pe.sie.inventory.rappimock.orders;

import org.springframework.data.jpa.repository.JpaRepository;

public interface MockOrderRepository extends JpaRepository<MockOrder, String> {}
