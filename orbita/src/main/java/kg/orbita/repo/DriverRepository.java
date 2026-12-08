package kg.orbita.repo;

import kg.orbita.domain.AppUser;
import kg.orbita.domain.Driver;
import kg.orbita.domain.DriverStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DriverRepository extends JpaRepository<Driver, Long> {
    Optional<Driver> findByUser(AppUser user);
    List<Driver> findByStatusAndApprovedTrue(DriverStatus status);
}
