package kz.onlinecourses.identity.application;

import kz.onlinecourses.common.error.NotFoundException;
import kz.onlinecourses.identity.domain.User;
import kz.onlinecourses.identity.persistence.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final UserRepository users;

    public UserService(UserRepository users) {
        this.users = users;
    }

    @Transactional(readOnly = true)
    public User getById(Long id) {
        return users.findWithRolesById(id).orElseThrow(() -> NotFoundException.of("User", id));
    }
}
