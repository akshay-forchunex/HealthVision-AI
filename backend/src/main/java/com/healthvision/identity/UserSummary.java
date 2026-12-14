package com.healthvision.identity;

import java.util.Set;
import java.util.UUID;

public record UserSummary(UUID id, String email, String fullName, Set<Role> roles, boolean enabled) {
}
