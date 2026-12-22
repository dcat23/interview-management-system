package xyz.catuns.imp.api.user.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;
import xyz.catuns.imp.api.user.dto.CreateUserRequest;
import xyz.catuns.imp.api.user.dto.UpdateUserRequest;
import xyz.catuns.imp.api.user.dto.UserLookupResponse;
import xyz.catuns.imp.api.user.dto.UserResponse;
import xyz.catuns.imp.api.user.entity.User;
import xyz.catuns.imp.api.user.entity.UserRoles;

@Mapper(
        componentModel = "spring",
        imports = UserRoles.class,
        nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE
)
public interface UserMapper {

    @Mapping(target = "active", source = "active")
    @Mapping(target = "roles", expression = "java(UserRoles.sorted(user.getRoles()))")
    UserResponse toResponse(User user);

    @Mapping(target = "roles", expression = "java(UserRoles.sorted(user.getRoles()))")
    UserLookupResponse toLookupResponse(User user);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "password", ignore = true)
    @Mapping(target = "active", constant = "true")
    @Mapping(target = "roles", ignore = true) // set by the service, after UserRoles.validate
    User toEntity(CreateUserRequest request);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "password", ignore = true)
    @Mapping(target = "roles", ignore = true) // set by the service, after UserRoles.validate
    void update(UpdateUserRequest request, @MappingTarget User user);
}
