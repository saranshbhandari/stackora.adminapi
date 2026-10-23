package com.stackora.admin.seed;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.stereotype.Component;

import com.stackora.admin.app.AccessFlag;
import com.stackora.admin.app.AppDocument;
import com.stackora.admin.app.AppIcon;
import com.stackora.admin.app.AppRepository;
import com.stackora.admin.app.AppRequest;
import com.stackora.admin.app.AppService;
import com.stackora.admin.app.IntegrationType;
import com.stackora.admin.role.AppAccessGrant;
import com.stackora.admin.role.RoleRequest;
import com.stackora.admin.role.RoleService;
import com.stackora.admin.user.UserRequest;
import com.stackora.admin.user.UserService;

/** Seeds a demo iframe app, ADMIN/VIEWER roles and two users when the database is empty. */
@Component
@ConditionalOnBooleanProperty("stackora.seed.enabled")
public class DataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private static final String DEMO_ICON = """
            <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64">
              <rect width="64" height="64" rx="14" fill="#0d6efd"/>
              <path d="M18 22h28v4H18zm0 8h28v4H18zm0 8h18v4H18z" fill="#fff"/>
            </svg>
            """;

    private final SeedProperties properties;
    private final AppRepository appRepository;
    private final AppService appService;
    private final RoleService roleService;
    private final UserService userService;

    public DataSeeder(SeedProperties properties, AppRepository appRepository, AppService appService,
            RoleService roleService, UserService userService) {
        this.properties = properties;
        this.appRepository = appRepository;
        this.appService = appService;
        this.roleService = roleService;
        this.userService = userService;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (appRepository.count() > 0) {
            return;
        }
        log.info("Seeding demo data (app demo-iframe, roles ADMIN/VIEWER, users admin/jdoe)");
        AppDocument demo = appService.create(new AppRequest("demo-iframe", "Demo iFrame App",
                "Sample sub-app that displays the user context it receives from the host.",
                properties.demoAppUrl(), IntegrationType.IFRAME, null, true, List.of(
                        new AccessFlag("USERDETAILS_READ", "View user details"),
                        new AccessFlag("USERDETAILS_WRITE", "Edit user details"),
                        new AccessFlag("REPORTS_VIEW", "View reports"))));
        demo.setIcon(new AppIcon("image/svg+xml", DEMO_ICON.getBytes(StandardCharsets.UTF_8)));
        appRepository.save(demo);

        roleService.create(new RoleRequest("ADMIN", "Administrator", "Full access to every feature", true,
                List.of(AppAccessGrant.all("demo-iframe"))));
        roleService.create(new RoleRequest("VIEWER", "Viewer", "Read-only access", true,
                List.of(AppAccessGrant.selected("demo-iframe", List.of("USERDETAILS_READ")))));

        userService.create(new UserRequest("admin", "Admin User", "admin@stackora.local", true,
                List.of("ADMIN", "VIEWER"), "ADMIN"));
        userService.create(new UserRequest("jdoe", "John Doe", "jdoe@stackora.local", true,
                List.of("VIEWER"), "VIEWER"));
    }
}
