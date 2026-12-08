package kg.orbita.security;

import kg.orbita.domain.AppUser;
import kg.orbita.repo.UserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/** Вход по номеру телефона. Заблокированные пользователи войти не могут. */
@Service
public class AppUserDetailsService implements UserDetailsService {
    private final UserRepository users;

    public AppUserDetailsService(UserRepository users) {
        this.users = users;
    }

    @Override
    public UserDetails loadUserByUsername(String phone) throws UsernameNotFoundException {
        AppUser u = users.findByPhone(phone)
                .orElseThrow(() -> new UsernameNotFoundException("Пользователь не найден"));
        return org.springframework.security.core.userdetails.User.withUsername(u.getPhone())
                .password(u.getPasswordHash())
                .roles(u.getRole().name())
                .accountLocked(u.isBlocked())
                .build();
    }
}
