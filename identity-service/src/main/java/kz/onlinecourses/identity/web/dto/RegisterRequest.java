package kz.onlinecourses.identity.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank @Email @Size(max = 255) @Schema(example = "new.student@onlinecourses.kz") String email,
        @NotBlank @Size(min = 8, max = 72) @Schema(example = "Student123!") String password,
        @NotBlank @Size(max = 100) @Schema(example = "New Student") String fullName
) {

    @Override
    public String toString() {
        return "RegisterRequest[email=" + email + ", password=***, fullName=" + fullName + "]";
    }
}
