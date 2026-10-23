package com.stackora.admin;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.stackora.admin.app.AppRepository;
import com.stackora.admin.role.RoleRepository;
import com.stackora.admin.user.UserRepository;

@SpringBootTest
@AutoConfigureMockMvc
class AdminApiIntegrationTest extends MongoTestSupport {

    private static final String CRM_APP = """
            {"appId":"crm","name":"CRM","description":"Customers","url":"https://crm.example.com/app",
             "integrationType":"IFRAME","active":true,
             "accessFlags":[{"code":"USERDETAILS_READ","description":"Read"},
                            {"code":"USERDETAILS_WRITE","description":"Write"},
                            {"code":"REPORTS_VIEW","description":"Reports"}]}
            """;

    @Autowired
    MockMvc mvc;

    @Autowired
    AppRepository apps;

    @Autowired
    RoleRepository roles;

    @Autowired
    UserRepository users;

    @BeforeEach
    void clean() {
        users.deleteAll();
        roles.deleteAll();
        apps.deleteAll();
    }

    @Test
    void createsAndListsApps() throws Exception {
        send(HttpMethod.POST, "/api/apps", CRM_APP).andExpect(status().isCreated())
                .andExpect(jsonPath("$.appId").value("crm"))
                .andExpect(jsonPath("$.accessFlags", hasSize(3)))
                .andExpect(jsonPath("$.iconUrl").doesNotExist());

        mvc.perform(get("/api/apps")).andExpect(status().isOk()).andExpect(jsonPath("$[0].name").value("CRM"));
        send(HttpMethod.POST, "/api/apps", CRM_APP).andExpect(status().isConflict());
    }

    @Test
    void validatesApps() throws Exception {
        send(HttpMethod.POST, "/api/apps", """
                {"appId":"Bad Id","name":"","url":"ftp://x","integrationType":"IFRAME",
                 "accessFlags":[{"code":"lower"}]}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.appId").exists())
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.url").exists());

        send(HttpMethod.POST, "/api/apps", """
                {"appId":"mfe","name":"MFE","url":"https://mfe.example.com/remoteEntry.json",
                 "integrationType":"NATIVE_FEDERATION"}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("federation")));
    }

    @Test
    void uploadsAndServesIcon() throws Exception {
        send(HttpMethod.POST, "/api/apps", CRM_APP).andExpect(status().isCreated());
        byte[] png = {(byte) 0x89, 'P', 'N', 'G'};

        mvc.perform(multipart(HttpMethod.PUT, "/api/apps/crm/icon")
                        .file(new MockMultipartFile("file", "icon.png", "image/png", png)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.iconUrl", startsWith("/api/apps/crm/icon?v=")));
        mvc.perform(get("/api/apps/crm/icon"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"))
                .andExpect(content().bytes(png));

        mvc.perform(multipart(HttpMethod.PUT, "/api/apps/crm/icon")
                        .file(new MockMultipartFile("file", "x.txt", "text/plain", new byte[] {1})))
                .andExpect(status().isBadRequest());

        mvc.perform(delete("/api/apps/crm/icon")).andExpect(jsonPath("$.iconUrl").doesNotExist());
        mvc.perform(get("/api/apps/crm/icon")).andExpect(status().isNotFound());
    }

    @Test
    void rolesValidateAppsAndFlags() throws Exception {
        send(HttpMethod.POST, "/api/apps", CRM_APP).andExpect(status().isCreated());

        send(HttpMethod.POST, "/api/roles", """
                {"roleId":"has space","roleName":"X","active":true}
                """).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.roleId").exists());
        send(HttpMethod.POST, "/api/roles", """
                {"roleId":"R1","roleName":"R1","active":true,"appAccess":[{"appId":"nope","allFeatures":true}]}
                """).andExpect(status().isBadRequest());
        send(HttpMethod.POST, "/api/roles", """
                {"roleId":"R1","roleName":"R1","active":true,
                 "appAccess":[{"appId":"crm","allFeatures":false,"flags":["NOT_A_FLAG"]}]}
                """).andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail", containsString("NOT_A_FLAG")));
    }

    @Test
    void usersRequirePrimaryRoleAmongTheirRoles() throws Exception {
        send(HttpMethod.POST, "/api/roles", """
                {"roleId":"R1","roleName":"R1","active":true}
                """).andExpect(status().isCreated());

        send(HttpMethod.POST, "/api/users", """
                {"userId":"u1","userName":"U1","active":true,"roleIds":["R1"],"primaryRoleId":"OTHER"}
                """).andExpect(status().isBadRequest());
        send(HttpMethod.POST, "/api/users", """
                {"userId":"u1","userName":"U1","active":true,"roleIds":["MISSING"],"primaryRoleId":"MISSING"}
                """).andExpect(status().isBadRequest());
        send(HttpMethod.POST, "/api/users", """
                {"userId":"u1","userName":"U1","active":true,"roleIds":["R1"],"primaryRoleId":"R1"}
                """).andExpect(status().isCreated()).andExpect(jsonPath("$.primaryRoleId").value("R1"));

        mvc.perform(delete("/api/roles/R1")).andExpect(status().isConflict());
    }

    @Test
    void resolvesEffectiveAccessAcrossRoles() throws Exception {
        send(HttpMethod.POST, "/api/apps", CRM_APP).andExpect(status().isCreated());
        send(HttpMethod.POST, "/api/apps", """
                {"appId":"hidden","name":"Hidden","url":"https://h.example.com","integrationType":"IFRAME",
                 "active":false}
                """).andExpect(status().isCreated());
        send(HttpMethod.POST, "/api/roles", """
                {"roleId":"READER","roleName":"Reader","active":true,
                 "appAccess":[{"appId":"crm","allFeatures":false,"flags":["USERDETAILS_READ"]},
                              {"appId":"hidden","allFeatures":true}]}
                """).andExpect(status().isCreated());
        send(HttpMethod.POST, "/api/roles", """
                {"roleId":"REPORTER","roleName":"Reporter","active":true,
                 "appAccess":[{"appId":"crm","allFeatures":false,"flags":["REPORTS_VIEW"]}]}
                """).andExpect(status().isCreated());
        send(HttpMethod.POST, "/api/users", """
                {"userId":"u1","userName":"User One","active":true,"roleIds":["READER","REPORTER"],
                 "primaryRoleId":"REPORTER"}
                """).andExpect(status().isCreated());

        mvc.perform(get("/api/user-access/u1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.primaryRole.roleId").value("REPORTER"))
                .andExpect(jsonPath("$.roles[*].roleId", contains("READER", "REPORTER")))
                .andExpect(jsonPath("$.apps", hasSize(1)))
                .andExpect(jsonPath("$.apps[0].appId").value("crm"))
                .andExpect(jsonPath("$.apps[0].accessFlags[*].code", contains("USERDETAILS_READ", "REPORTS_VIEW")))
                .andExpect(jsonPath("$.apps[0].grantedVia", contains("READER", "REPORTER")));

        // Removing a flag from the app removes it from roles' grants too
        send(HttpMethod.PUT, "/api/apps/crm", CRM_APP.replaceAll(",\\s*\\{\"code\":\"REPORTS_VIEW\"[^}]*}", ""))
                .andExpect(status().isOk());
        mvc.perform(get("/api/roles/REPORTER")).andExpect(jsonPath("$.appAccess[0].flags", empty()));
        mvc.perform(get("/api/user-access/u1"))
                .andExpect(jsonPath("$.apps[0].accessFlags[*].code", contains("USERDETAILS_READ")));

        // Deactivating the app hides it; the app cannot be deleted while roles grant it
        send(HttpMethod.PATCH, "/api/apps/crm/status", "{\"active\":false}").andExpect(status().isOk());
        mvc.perform(get("/api/user-access/u1")).andExpect(jsonPath("$.apps", empty()));
        mvc.perform(delete("/api/apps/crm")).andExpect(status().isConflict());

        mvc.perform(get("/api/user-access/nobody")).andExpect(status().isNotFound());
    }

    @Test
    void allFeaturesGrantsEveryFlagAndSessionIssuesToken() throws Exception {
        send(HttpMethod.POST, "/api/apps", CRM_APP).andExpect(status().isCreated());
        send(HttpMethod.POST, "/api/roles", """
                {"roleId":"ADMIN","roleName":"Admin","active":true,"appAccess":[{"appId":"crm","allFeatures":true}]}
                """).andExpect(status().isCreated());
        send(HttpMethod.POST, "/api/users", """
                {"userId":"boss","userName":"Boss","active":true,"roleIds":["ADMIN"],"primaryRoleId":"ADMIN"}
                """).andExpect(status().isCreated());
        send(HttpMethod.POST, "/api/users", """
                {"userId":"gone","userName":"Gone","active":false,"roleIds":["ADMIN"],"primaryRoleId":"ADMIN"}
                """).andExpect(status().isCreated());

        send(HttpMethod.POST, "/api/session", "{\"userId\":\"boss\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userToken", startsWith("eyJ")))
                .andExpect(jsonPath("$.access.apps[0].accessFlags", hasSize(3)));
        send(HttpMethod.POST, "/api/session", "{\"userId\":\"gone\"}").andExpect(status().isForbidden());
        mvc.perform(get("/api/user-access/gone"))
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.apps", empty()));
    }

    private ResultActions send(HttpMethod method, String url, String json) throws Exception {
        var builder = switch (method.name()) {
            case "POST" -> post(url);
            case "PUT" -> put(url);
            case "PATCH" -> patch(url);
            default -> throw new IllegalArgumentException(method.name());
        };
        return mvc.perform(builder.contentType(MediaType.APPLICATION_JSON).content(json));
    }
}
