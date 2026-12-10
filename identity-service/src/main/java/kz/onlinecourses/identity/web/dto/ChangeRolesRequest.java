package kz.onlinecourses.identity.web.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.Set;
import kz.onlinecourses.identity.domain.Role;

public record ChangeRolesRequest(@NotEmpty Set<@NotNull Role> roles) {
}
