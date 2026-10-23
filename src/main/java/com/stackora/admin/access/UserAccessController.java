package com.stackora.admin.access;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.stackora.admin.user.UserService;

/** Returns the apps (with details) and access flags a user effectively has. */
@RestController
@RequestMapping("/api/user-access")
public class UserAccessController {

    private final UserService userService;
    private final AccessResolver accessResolver;

    public UserAccessController(UserService userService, AccessResolver accessResolver) {
        this.userService = userService;
        this.accessResolver = accessResolver;
    }

    @GetMapping("/{userId}")
    public UserAccessResponse get(@PathVariable String userId) {
        return accessResolver.resolve(userService.get(userId));
    }
}
