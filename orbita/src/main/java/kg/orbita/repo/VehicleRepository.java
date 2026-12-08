package kg.orbita.repo;

import kg.orbita.domain.Driver;
import kg.orbita.domain.Vehicle;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface VehicleRepository extends JpaRepository<Vehicle, Long> {
    List<Vehicle> findByDriver(Driver driver);
}
