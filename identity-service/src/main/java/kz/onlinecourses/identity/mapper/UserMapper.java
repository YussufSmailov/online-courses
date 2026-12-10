package kz.onlinecourses.identity.mapper;

import kz.onlinecourses.identity.domain.User;
import kz.onlinecourses.identity.web.dto.UserResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface UserMapper {

    @Mapping(target = "roles", source = "roleNames")
    UserResponse toResponse(User user);
}
