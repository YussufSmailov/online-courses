package kz.onlinecourses.identity.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import kz.onlinecourses.identity.application.UserSearchCriteria;
import kz.onlinecourses.identity.application.UserService;
import kz.onlinecourses.identity.domain.Role;
import kz.onlinecourses.identity.mapper.UserMapper;
import kz.onlinecourses.identity.web.dto.ChangeRolesRequest;
import kz.onlinecourses.identity.web.dto.PageResponse;
import kz.onlinecourses.identity.web.dto.UserResponse;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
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

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public PageResponse<UserResponse> search(@RequestParam(required = false) @Size(max = 255) String email,
                                             @RequestParam(required = false) Role role,
                                             @PageableDefault(size = 20, sort = "id") Pageable pageable) {
        return userMapper.toPageResponse(userService.search(new UserSearchCriteria(email, role), pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or @currentUser.isOwner(#id)")
    public UserResponse get(@PathVariable @Positive Long id) {
        return userMapper.toResponse(userService.getById(id));
    }

    @PutMapping("/{id}/roles")
    @PreAuthorize("hasRole('ADMIN')")
    public UserResponse changeRoles(@PathVariable @Positive Long id,
                                    @Valid @RequestBody ChangeRolesRequest request) {
        return userMapper.toResponse(userService.changeRoles(id, request.roles()));
    }

    @PatchMapping("/{id}/block")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> block(@PathVariable @Positive Long id) {
        userService.block(id);
        return ResponseEntity.noContent().build();
    }
}
