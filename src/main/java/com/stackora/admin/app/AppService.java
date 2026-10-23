package com.stackora.admin.app;

import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.stackora.admin.common.ConflictException;
import com.stackora.admin.common.NotFoundException;
import com.stackora.admin.common.ValidationException;
import com.stackora.admin.role.RoleDocument;
import com.stackora.admin.role.RoleRepository;

@Service
public class AppService {

    static final long MAX_ICON_BYTES = 256 * 1024;
    static final Set<String> ICON_CONTENT_TYPES = Set.of("image/png", "image/jpeg", "image/svg+xml", "image/webp",
            "image/gif");

    private final AppRepository apps;
    private final RoleRepository roles;
    private final Clock clock;

    public AppService(AppRepository apps, RoleRepository roles, Clock clock) {
        this.apps = apps;
        this.roles = roles;
        this.clock = clock;
    }

    public List<AppDocument> findAll() {
        return apps.findAll().stream()
                .sorted((a, b) -> a.getName().compareToIgnoreCase(b.getName()))
                .toList();
    }

    public AppDocument get(String appId) {
        return apps.findById(appId).orElseThrow(() -> new NotFoundException("App", appId));
    }

    public AppDocument create(AppRequest request) {
        if (apps.existsById(request.appId())) {
            throw new ConflictException("App '" + request.appId() + "' already exists");
        }
        validate(request);
        AppDocument app = new AppDocument();
        app.setAppId(request.appId());
        app.setCreatedAt(Instant.now(clock));
        apply(app, request);
        return apps.save(app);
    }

    public AppDocument update(String appId, AppRequest request) {
        AppDocument app = get(appId);
        validate(request);
        Set<String> removedFlags = codes(app.getAccessFlags());
        removedFlags.removeAll(codes(request.accessFlagsOrEmpty()));
        apply(app, request);
        AppDocument saved = apps.save(app);
        if (!removedFlags.isEmpty()) {
            removeFlagsFromRoles(appId, removedFlags);
        }
        return saved;
    }

    public AppDocument setActive(String appId, boolean active) {
        AppDocument app = get(appId);
        app.setActive(active);
        app.setUpdatedAt(Instant.now(clock));
        return apps.save(app);
    }

    public void delete(String appId) {
        AppDocument app = get(appId);
        List<String> referencing = roles.findByAppAccessAppId(appId).stream().map(RoleDocument::getRoleId).toList();
        if (!referencing.isEmpty()) {
            throw new ConflictException("App '" + appId + "' is granted by roles " + referencing
                    + "; remove it from those roles first");
        }
        apps.delete(app);
    }

    public AppDocument setIcon(String appId, MultipartFile file) {
        AppDocument app = get(appId);
        if (file == null || file.isEmpty()) {
            throw new ValidationException("Icon file is required");
        }
        String contentType = file.getContentType();
        if (contentType == null || !ICON_CONTENT_TYPES.contains(contentType)) {
            throw new ValidationException("Icon must be one of " + ICON_CONTENT_TYPES);
        }
        if (file.getSize() > MAX_ICON_BYTES) {
            throw new ValidationException("Icon must be at most " + (MAX_ICON_BYTES / 1024) + " KB");
        }
        try {
            app.setIcon(new AppIcon(contentType, file.getBytes()));
        }
        catch (java.io.IOException ex) {
            throw new ValidationException("Icon could not be read: " + ex.getMessage());
        }
        app.setUpdatedAt(Instant.now(clock));
        return apps.save(app);
    }

    public AppDocument removeIcon(String appId) {
        AppDocument app = get(appId);
        app.setIcon(null);
        app.setUpdatedAt(Instant.now(clock));
        return apps.save(app);
    }

    private void validate(AppRequest request) {
        if (request.integrationType() == IntegrationType.NATIVE_FEDERATION && request.federation() == null) {
            throw new ValidationException("federation (exposedModule, componentName) is required for NATIVE_FEDERATION apps");
        }
        Set<String> seen = new HashSet<>();
        for (AccessFlag flag : request.accessFlagsOrEmpty()) {
            if (!seen.add(flag.code())) {
                throw new ValidationException("Duplicate access flag '" + flag.code() + "'");
            }
        }
    }

    private void apply(AppDocument app, AppRequest request) {
        app.setName(request.name().trim());
        app.setDescription(request.description());
        app.setUrl(request.url().trim());
        app.setIntegrationType(request.integrationType());
        app.setFederation(request.integrationType() == IntegrationType.NATIVE_FEDERATION ? request.federation() : null);
        app.setActive(request.active());
        app.setAccessFlags(List.copyOf(request.accessFlagsOrEmpty()));
        app.setUpdatedAt(Instant.now(clock));
    }

    private void removeFlagsFromRoles(String appId, Set<String> removedFlags) {
        for (RoleDocument role : roles.findByAppAccessAppId(appId)) {
            role.setAppAccess(role.getAppAccess().stream()
                    .map(grant -> grant.appId().equals(appId) ? grant.withoutFlags(removedFlags) : grant)
                    .toList());
            roles.save(role);
        }
    }

    private static Set<String> codes(List<AccessFlag> flags) {
        return flags.stream().map(AccessFlag::code).collect(Collectors.toCollection(HashSet::new));
    }
}
