package kz.onlinecourses.identity.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.Set;
import kz.onlinecourses.identity.domain.Role;

public record ChangeRolesRequest(
        @NotEmpty @Schema(example = "[\"STUDENT\", \"TEACHER\"]") Set<@NotNull Role> roles) {
}
