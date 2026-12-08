package kg.orbita.repo;

import kg.orbita.domain.AppUser;
import kg.orbita.domain.Role;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserRepository extends JpaRepository<AppUser, Long> {
    Optional<AppUser> findByPhone(String phone);
    boolean existsByPhone(String phone);
    boolean existsByRole(Role role);
}
