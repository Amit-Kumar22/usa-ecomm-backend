package com.biharibazaar.api.user.mapper;

import com.biharibazaar.api.user.domain.User;
import com.biharibazaar.api.user.dto.UserProfileResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface UserMapper {

    @Mapping(target = "hasPassword", expression = "java(user.hasPassword())")
    @Mapping(target = "googleLinked", expression = "java(user.getGoogleSubject() != null)")
    UserProfileResponse toProfile(User user);
}
