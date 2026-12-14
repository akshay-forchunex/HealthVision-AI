package com.healthvision.identity;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** What other modules may ask about user accounts. */
public interface UserDirectory {

	Optional<UserSummary> find(UUID id);

	List<UserSummary> findEnabledByRole(Role role);
}
