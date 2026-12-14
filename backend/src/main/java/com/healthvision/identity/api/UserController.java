package com.healthvision.identity.api;

import com.healthvision.identity.Role;
import com.healthvision.identity.UserSummary;
import com.healthvision.identity.application.UserService;
import com.healthvision.shared.web.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users")
@PreAuthorize("hasRole('ADMIN')")
class UserController {

	private final UserService users;

	UserController(UserService users) {
		this.users = users;
	}

	record CreateUserRequest(@NotBlank @Email @Size(max = 254) String email, @NotBlank @Size(max = 150) String fullName,
			@NotBlank @Size(min = 12, max = 72) String password, @NotEmpty Set<Role> roles) {
	}

	record UpdateUserRequest(@NotBlank @Size(max = 150) String fullName, @NotEmpty Set<Role> roles,
			@NotNull Boolean enabled) {
	}

	record ResetPasswordRequest(@NotBlank @Size(min = 12, max = 72) String newPassword) {
	}

	@GetMapping
	PageResponse<UserSummary> list(@PageableDefault(size = 20, sort = "fullName") Pageable pageable) {
		return PageResponse.of(users.list(pageable), user -> user);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	UserSummary create(@Valid @RequestBody CreateUserRequest request) {
		return users.create(request.email(), request.fullName(), request.password(), request.roles());
	}

	@PatchMapping("/{id}")
	UserSummary update(@PathVariable UUID id, @Valid @RequestBody UpdateUserRequest request) {
		return users.update(id, request.fullName(), request.roles(), request.enabled());
	}

	@PostMapping("/{id}/password")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void resetPassword(@PathVariable UUID id, @Valid @RequestBody ResetPasswordRequest request) {
		users.resetPassword(id, request.newPassword());
	}
}
