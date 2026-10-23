package com.stackora.admin.role;

import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.stackora.admin.app.AccessFlag;
import com.stackora.admin.app.AppDocument;
import com.stackora.admin.app.AppRepository;
import com.stackora.admin.common.ConflictException;
import com.stackora.admin.common.NotFoundException;
import com.stackora.admin.common.ValidationException;
import com.stackora.admin.user.UserDocument;
import com.stackora.admin.user.UserRepository;

@Service
public class RoleService {

    private final RoleRepository roles;
    private final AppRepository apps;
    private final UserRepository users;
    private final Clock clock;

    public RoleService(RoleRepository roles, AppRepository apps, UserRepository users, Clock clock) {
        this.roles = roles;
        this.apps = apps;
        this.users = users;
        this.clock = clock;
    }

    public List<RoleDocument> findAll() {
        return roles.findAll().stream()
                .sorted((a, b) -> a.getRoleName().compareToIgnoreCase(b.getRoleName()))
                .toList();
    }

    public RoleDocument get(String roleId) {
        return roles.findById(roleId).orElseThrow(() -> new NotFoundException("Role", roleId));
    }

    public RoleDocument create(RoleRequest request) {
        if (roles.existsById(request.roleId())) {
            throw new ConflictException("Role '" + request.roleId() + "' already exists");
        }
        validateGrants(request.appAccessOrEmpty());
        RoleDocument role = new RoleDocument();
        role.setRoleId(request.roleId());
        role.setCreatedAt(Instant.now(clock));
        apply(role, request);
        return roles.save(role);
    }

    public RoleDocument update(String roleId, RoleRequest request) {
        RoleDocument role = get(roleId);
        validateGrants(request.appAccessOrEmpty());
        apply(role, request);
        return roles.save(role);
    }

    public void delete(String roleId) {
        RoleDocument role = get(roleId);
        List<String> referencing = users.findByRoleId(roleId).stream().map(UserDocument::getUserId).toList();
        if (!referencing.isEmpty()) {
            throw new ConflictException("Role '" + roleId + "' is assigned to users " + referencing
                    + "; unassign it first");
        }
        roles.delete(role);
    }

    private void validateGrants(List<AppAccessGrant> grants) {
        Set<String> seenApps = new HashSet<>();
        for (AppAccessGrant grant : grants) {
            if (!seenApps.add(grant.appId())) {
                throw new ValidationException("App '" + grant.appId() + "' is listed more than once");
            }
            AppDocument app = apps.findById(grant.appId())
                    .orElseThrow(() -> new ValidationException("Unknown app '" + grant.appId() + "'"));
            if (grant.allFeatures()) {
                continue;
            }
            Set<String> defined = app.getAccessFlags().stream().map(AccessFlag::code).collect(Collectors.toSet());
            List<String> unknown = grant.flags().stream().filter(f -> !defined.contains(f)).toList();
            if (!unknown.isEmpty()) {
                throw new ValidationException("App '" + grant.appId() + "' does not define flags " + unknown);
            }
        }
    }

    private void apply(RoleDocument role, RoleRequest request) {
        role.setRoleName(request.roleName().trim());
        role.setDescription(request.description());
        role.setActive(request.active());
        role.setAppAccess(request.appAccessOrEmpty().stream()
                .map(g -> new AppAccessGrant(g.appId(), g.allFeatures(), g.flags().stream().distinct().toList()))
                .toList());
        role.setUpdatedAt(Instant.now(clock));
    }
}
