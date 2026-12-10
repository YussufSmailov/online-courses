package kz.onlinecourses.identity.application;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import kz.onlinecourses.common.error.NotFoundException;
import kz.onlinecourses.identity.domain.Role;
import kz.onlinecourses.identity.domain.User;
import kz.onlinecourses.identity.persistence.UserRepository;
import kz.onlinecourses.identity.persistence.UserSpecifications;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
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

    @Transactional(readOnly = true)
    public Page<User> search(UserSearchCriteria criteria, Pageable pageable) {
        Page<User> page = users.findAll(UserSpecifications.matching(criteria.email(), criteria.role()), pageable);
        if (page.isEmpty()) {
            return page;
        }
        List<Long> ids = page.getContent().stream().map(User::getId).toList();
        Map<Long, User> withRoles = users.findAllWithRolesByIdIn(ids).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        return page.map(user -> withRoles.get(user.getId()));
    }

    @Transactional
    public User changeRoles(Long id, Set<Role> roles) {
        long activeAdmins = users.lockActiveUsersWithRole(Role.ADMIN).size();
        User user = getById(id);
        user.changeRoles(roles, activeAdmins);
        return user;
    }

    @Transactional
    public void block(Long id) {
        long activeAdmins = users.lockActiveUsersWithRole(Role.ADMIN).size();
        User user = getById(id);
        user.block(activeAdmins);
    }
}
