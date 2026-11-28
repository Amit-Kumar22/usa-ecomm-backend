package com.biharibazaar.api.admin.mapper;

import com.biharibazaar.api.admin.dto.AdminUserResponse;
import com.biharibazaar.api.user.domain.User;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface AdminUserMapper {

    @Mapping(target = "hasPassword", expression = "java(user.hasPassword())")
    @Mapping(target = "googleLinked", expression = "java(user.getGoogleSubject() != null)")
    AdminUserResponse toResponse(User user);
}
