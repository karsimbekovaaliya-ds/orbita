package kg.orbita.repo;

import kg.orbita.domain.Driver;
import kg.orbita.domain.RideOrder;
import kg.orbita.domain.TripRating;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RatingRepository extends JpaRepository<TripRating, Long> {
    boolean existsByRide(RideOrder ride);

    @Query("select avg(r.stars) from TripRating r where r.ride.driver = :driver")
    Double averageFor(@Param("driver") Driver driver);
}
