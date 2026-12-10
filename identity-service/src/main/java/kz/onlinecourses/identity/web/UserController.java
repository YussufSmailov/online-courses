package kz.onlinecourses.identity.web;

import jakarta.validation.constraints.Positive;
import kz.onlinecourses.identity.application.UserService;
import kz.onlinecourses.identity.mapper.UserMapper;
import kz.onlinecourses.identity.web.dto.UserResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final UserService userService;
    private final UserMapper userMapper;

    public UserController(UserService userService, UserMapper userMapper) {
        this.userService = userService;
        this.userMapper = userMapper;
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or @currentUser.isOwner(#id)")
    public UserResponse get(@PathVariable @Positive Long id) {
        return userMapper.toResponse(userService.getById(id));
    }
}
