package kz.onlinecourses.identity.mapper;

import kz.onlinecourses.identity.domain.User;
import kz.onlinecourses.identity.web.dto.PageResponse;
import kz.onlinecourses.identity.web.dto.UserResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.springframework.data.domain.Page;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface UserMapper {

    @Mapping(target = "roles", source = "roleNames")
    UserResponse toResponse(User user);

    default PageResponse<UserResponse> toPageResponse(Page<User> page) {
        return PageResponse.from(page.map(this::toResponse));
    }
}
