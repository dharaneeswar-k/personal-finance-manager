package app.money.account;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface Accounts extends JpaRepository<Account, Long> {
    List<Account> findAllByOrderBySortAscIdAsc();
}
