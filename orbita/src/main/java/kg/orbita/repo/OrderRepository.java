package kg.orbita.repo;

import kg.orbita.domain.AppUser;
import kg.orbita.domain.Driver;
import kg.orbita.domain.OrderStatus;
import kg.orbita.domain.RideOrder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<RideOrder, Long> {
    List<RideOrder> findByPassengerOrderByCreatedAtDesc(AppUser passenger);
    List<RideOrder> findByDriverOrderByCreatedAtDesc(Driver driver);
    List<RideOrder> findByStatus(OrderStatus status);
    List<RideOrder> findByStatusIn(Collection<OrderStatus> statuses);
    Optional<RideOrder> findFirstByPassengerAndStatusIn(AppUser passenger, Collection<OrderStatus> statuses);
    Optional<RideOrder> findFirstByDriverAndStatus(Driver driver, OrderStatus status);
    Optional<RideOrder> findFirstByDriverAndStatusIn(Driver driver, Collection<OrderStatus> statuses);

    @Query("select coalesce(sum(o.price), 0) from RideOrder o where o.driver = :driver and o.status = :status")
    long sumPrice(@Param("driver") Driver driver, @Param("status") OrderStatus status);
}
