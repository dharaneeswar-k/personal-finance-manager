package app.money.auth;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppUsers extends JpaRepository<AppUser, Long> {
    Optional<AppUser> findByUsername(String username);

    /** There is only ever one user. */
    default AppUser theUser() {
        return findAll().getFirst();
    }
}
