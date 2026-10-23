package com.stackora.admin.access;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.stackora.admin.app.AccessFlag;
import com.stackora.admin.app.AppDocument;
import com.stackora.admin.app.AppRepository;
import com.stackora.admin.app.AppResponse;
import com.stackora.admin.role.AppAccessGrant;
import com.stackora.admin.role.RoleDocument;
import com.stackora.admin.role.RoleRepository;
import com.stackora.admin.user.UserDocument;

/**
 * Computes a user's effective access: the union over the user's active roles of every active app they grant.
 * A grant with {@code allFeatures} yields all flags the app defines; otherwise the selected flags are unioned.
 * Inactive users get no apps.
 */
@Component
public class AccessResolver {

    private final RoleRepository roles;
    private final AppRepository apps;

    public AccessResolver(RoleRepository roles, AppRepository apps) {
        this.roles = roles;
        this.apps = apps;
    }

    public UserAccessResponse resolve(UserDocument user) {
        Map<String, RoleDocument> userRoles = roles.findAllById(user.getRoleIds()).stream()
                .collect(Collectors.toMap(RoleDocument::getRoleId, Function.identity()));
        List<RoleSummary> roleSummaries = user.getRoleIds().stream()
                .map(userRoles::get)
                .filter(role -> role != null)
                .map(RoleSummary::from)
                .toList();
        RoleDocument primary = user.getPrimaryRoleId() == null ? null : userRoles.get(user.getPrimaryRoleId());

        List<AccessibleApp> accessibleApps = user.isActive() ? resolveApps(user, userRoles) : List.of();
        return new UserAccessResponse(user.getUserId(), user.getUserName(), user.getEmail(), user.isActive(),
                primary == null ? null : RoleSummary.from(primary), roleSummaries, accessibleApps);
    }

    private List<AccessibleApp> resolveApps(UserDocument user, Map<String, RoleDocument> userRoles) {
        // appId -> accumulated grant state, in first-seen order
        Map<String, Accumulator> byApp = new LinkedHashMap<>();
        for (String roleId : user.getRoleIds()) {
            RoleDocument role = userRoles.get(roleId);
            if (role == null || !role.isActive()) {
                continue;
            }
            for (AppAccessGrant grant : role.getAppAccess()) {
                Accumulator acc = byApp.computeIfAbsent(grant.appId(), id -> new Accumulator());
                acc.grantedVia.add(roleId);
                acc.allFeatures |= grant.allFeatures();
                acc.flags.addAll(grant.flags());
            }
        }

        Map<String, AppDocument> appDocs = apps.findAllById(byApp.keySet()).stream()
                .collect(Collectors.toMap(AppDocument::getAppId, Function.identity()));
        List<AccessibleApp> result = new ArrayList<>();
        byApp.forEach((appId, acc) -> {
            AppDocument app = appDocs.get(appId);
            if (app == null || !app.isActive()) {
                return;
            }
            List<AccessFlag> flags = app.getAccessFlags().stream()
                    .filter(flag -> acc.allFeatures || acc.flags.contains(flag.code()))
                    .toList();
            result.add(new AccessibleApp(app.getAppId(), app.getName(), app.getDescription(),
                    AppResponse.iconUrl(app), app.getUrl(), app.getIntegrationType(), app.getFederation(), flags,
                    List.copyOf(acc.grantedVia)));
        });
        result.sort((a, b) -> a.name().compareToIgnoreCase(b.name()));
        return result;
    }

    private static final class Accumulator {
        boolean allFeatures;
        final Set<String> flags = new LinkedHashSet<>();
        final Set<String> grantedVia = new LinkedHashSet<>();
    }
}
