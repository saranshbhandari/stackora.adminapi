package com.stackora.admin.user;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;

import com.stackora.admin.common.ConflictException;
import com.stackora.admin.common.NotFoundException;
import com.stackora.admin.common.ValidationException;
import com.stackora.admin.role.RoleRepository;

@Service
public class UserService {

    private final UserRepository users;
    private final RoleRepository roles;
    private final Clock clock;

    public UserService(UserRepository users, RoleRepository roles, Clock clock) {
        this.users = users;
        this.roles = roles;
        this.clock = clock;
    }

    public List<UserDocument> findAll() {
        return users.findAll().stream()
                .sorted((a, b) -> a.getUserName().compareToIgnoreCase(b.getUserName()))
                .toList();
    }

    public UserDocument get(String userId) {
        return users.findById(userId).orElseThrow(() -> new NotFoundException("User", userId));
    }

    public UserDocument create(UserRequest request) {
        if (users.existsById(request.userId())) {
            throw new ConflictException("User '" + request.userId() + "' already exists");
        }
        validate(request);
        UserDocument user = new UserDocument();
        user.setUserId(request.userId());
        user.setCreatedAt(Instant.now(clock));
        apply(user, request);
        return users.save(user);
    }

    public UserDocument update(String userId, UserRequest request) {
        UserDocument user = get(userId);
        validate(request);
        apply(user, request);
        return users.save(user);
    }

    public void delete(String userId) {
        users.delete(get(userId));
    }

    private void validate(UserRequest request) {
        List<String> roleIds = request.roleIdsOrEmpty();
        List<String> unknown = roleIds.stream().filter(id -> !roles.existsById(id)).toList();
        if (!unknown.isEmpty()) {
            throw new ValidationException("Unknown roles " + unknown);
        }
        if (roleIds.isEmpty()) {
            if (request.primaryRoleId() != null && !request.primaryRoleId().isBlank()) {
                throw new ValidationException("primaryRoleId must be one of the user's roles");
            }
        }
        else if (request.primaryRoleId() == null || !roleIds.contains(request.primaryRoleId())) {
            throw new ValidationException("primaryRoleId is required and must be one of the user's roles");
        }
    }

    private void apply(UserDocument user, UserRequest request) {
        List<String> roleIds = request.roleIdsOrEmpty();
        user.setUserName(request.userName().trim());
        user.setEmail(request.email() == null || request.email().isBlank() ? null : request.email().trim());
        user.setActive(request.active());
        user.setRoleIds(roleIds);
        user.setPrimaryRoleId(roleIds.isEmpty() ? null : request.primaryRoleId());
        user.setUpdatedAt(Instant.now(clock));
    }
}
