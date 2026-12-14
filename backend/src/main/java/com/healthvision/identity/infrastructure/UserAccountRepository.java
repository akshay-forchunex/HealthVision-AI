package com.healthvision.identity.infrastructure;

import com.healthvision.identity.Role;
import com.healthvision.identity.domain.UserAccount;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface UserAccountRepository extends JpaRepository<UserAccount, UUID> {

	Optional<UserAccount> findByEmailIgnoreCase(String email);

	@Query("select u from UserAccount u where u.enabled = true and :role member of u.roles order by u.fullName")
	List<UserAccount> findEnabledByRole(Role role);
}
