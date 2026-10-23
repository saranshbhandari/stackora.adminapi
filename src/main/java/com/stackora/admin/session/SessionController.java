package com.stackora.admin.session;

import java.time.Instant;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.stackora.admin.access.AccessResolver;
import com.stackora.admin.access.UserAccessResponse;
import com.stackora.admin.common.ForbiddenException;
import com.stackora.admin.user.UserDocument;
import com.stackora.admin.user.UserService;

/**
 * Dev-only "sign in as user": no credentials are checked. Returns the token handed to sub-apps plus the user's
 * resolved access.
 */
@RestController
@RequestMapping("/api/session")
public class SessionController {

    private final UserService userService;
    private final AccessResolver accessResolver;
    private final DevTokenService tokenService;

    public SessionController(UserService userService, AccessResolver accessResolver, DevTokenService tokenService) {
        this.userService = userService;
        this.accessResolver = accessResolver;
        this.tokenService = tokenService;
    }

    @PostMapping
    public SessionResponse start(@Valid @RequestBody SessionRequest request) {
        UserDocument user = userService.get(request.userId());
        if (!user.isActive()) {
            throw new ForbiddenException("User '" + user.getUserId() + "' is inactive");
        }
        UserAccessResponse access = accessResolver.resolve(user);
        DevTokenService.IssuedToken token = tokenService.issue(access);
        return new SessionResponse(token.token(), token.expiresAt(), access);
    }

    public record SessionRequest(@NotBlank String userId) {
    }

    public record SessionResponse(String userToken, Instant expiresAt, UserAccessResponse access) {
    }
}
