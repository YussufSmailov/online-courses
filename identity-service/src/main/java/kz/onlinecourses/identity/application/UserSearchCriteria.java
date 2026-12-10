package kz.onlinecourses.identity.application;

import kz.onlinecourses.identity.domain.Role;

public record UserSearchCriteria(String email, Role role) {
}
