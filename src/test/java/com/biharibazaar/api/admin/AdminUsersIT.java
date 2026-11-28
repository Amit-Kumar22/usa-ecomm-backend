package com.biharibazaar.api.admin;

import com.biharibazaar.api.support.AbstractIntegrationTest;
import com.biharibazaar.api.support.ApiClient;
import com.biharibazaar.api.support.ApiClient.Response;
import com.biharibazaar.api.support.ApiClient.Tokens;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class AdminUsersIT extends AbstractIntegrationTest {

    private Tokens superAdmin;

    @BeforeEach
    void signInSuperAdmin() {
        superAdmin = api.login(BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_PASSWORD);
    }

    @Test
    void bootstrapSuperAdminExistsWithRole() {
        Response me = api.get("/api/v1/me", superAdmin.accessToken());
        assertThat(me.json().path("roles").toString()).contains("SUPER_ADMIN");
    }

    @Test
    void customerCannotReachAdminEndpoints() {
        Tokens customer = api.registerVerified(ApiClient.uniqueEmail("cust"));

        Response list = api.get("/api/v1/admin/users", customer.accessToken());
        assertThat(list.status()).isEqualTo(403);
        assertThat(list.errorCode()).isEqualTo("ACCESS_DENIED");
        assertThat(api.get("/api/v1/warehouse/anything", customer.accessToken()).status()).isEqualTo(403);
        assertThat(api.get("/api/v1/admin/users", null).status()).isEqualTo(401);
    }

    @Test
    void superAdminSearchesBlocksAndUnblocksCustomer() {
        String email = ApiClient.uniqueEmail("target");
        Tokens customer = api.registerVerified(email);

        Response search = api.get("/api/v1/admin/users?q=" + email + "&role=CUSTOMER&sort=email,asc", superAdmin.accessToken());
        assertThat(search.status()).as(search.raw()).isEqualTo(200);
        assertThat(search.json().path("totalElements").asLong()).isEqualTo(1);
        String userId = search.json().path("content").get(0).path("publicId").asText();

        Response blocked = api.post("/api/v1/admin/users/" + userId + "/block", Map.of("reason", "Fraud review"),
                superAdmin.accessToken());
        assertThat(blocked.status()).isEqualTo(200);
        assertThat(blocked.json().path("status").asText()).isEqualTo("BLOCKED");

        assertThat(api.post("/api/v1/auth/refresh", Map.of("refreshToken", customer.refreshToken())).status()).isEqualTo(401);
        Response blockedLogin = api.post("/api/v1/auth/login", Map.of("email", email, "password", ApiClient.PASSWORD));
        assertThat(blockedLogin.status()).isEqualTo(403);
        assertThat(blockedLogin.errorCode()).isEqualTo("ACCOUNT_BLOCKED");
        assertThat(api.get("/api/v1/me", customer.accessToken()).errorCode()).isEqualTo("ACCOUNT_BLOCKED");

        Response unblocked = api.post("/api/v1/admin/users/" + userId + "/unblock", null, superAdmin.accessToken());
        assertThat(unblocked.json().path("status").asText()).isEqualTo("ACTIVE");
        api.login(email, ApiClient.PASSWORD);
    }

    @Test
    void unsupportedSortIsRejected() {
        Response response = api.get("/api/v1/admin/users?sort=passwordHash,asc", superAdmin.accessToken());
        assertThat(response.status()).isEqualTo(400);
        assertThat(response.json().path("fieldErrors").get(0).path("field").asText()).isEqualTo("sort");
    }

    @Test
    void superAdminCreatesStaffWhoAcceptsInvitation() {
        String email = ApiClient.uniqueEmail("staff");
        Response created = api.post("/api/v1/admin/users",
                Map.of("email", email, "fullName", "Warehouse Person", "roles", List.of("WAREHOUSE_STAFF")),
                superAdmin.accessToken());
        assertThat(created.status()).as(created.raw()).isEqualTo(201);
        assertThat(created.header("Location")).endsWith(created.json().path("publicId").asText());
        assertThat(created.json().path("hasPassword").asBoolean()).isFalse();

        String invite = api.capturedStaffInviteToken(email);
        assertThat(api.post("/api/v1/auth/reset-password", Map.of("token", invite, "newPassword", "Staff!Passw0rd1")).status())
                .isEqualTo(204);
        Tokens staff = api.login(email, "Staff!Passw0rd1");

        assertThat(api.get("/api/v1/admin/users", staff.accessToken()).status()).isEqualTo(403);
    }

    @Test
    void superAdminCannotGrantSuperAdmin() {
        Response created = api.post("/api/v1/admin/users",
                Map.of("email", ApiClient.uniqueEmail("bad"), "fullName", "Nope", "roles", List.of("SUPER_ADMIN")),
                superAdmin.accessToken());
        assertThat(created.status()).isEqualTo(400);
        assertThat(created.json().path("fieldErrors").get(0).path("field").asText()).isEqualTo("roles");
    }

    @Test
    void adminCanManageCustomersButNotStaffOrRoles() {
        String adminEmail = ApiClient.uniqueEmail("admin");
        Response created = api.post("/api/v1/admin/users",
                Map.of("email", adminEmail, "fullName", "Ops Admin", "roles", List.of("ADMIN")), superAdmin.accessToken());
        assertThat(api.post("/api/v1/auth/reset-password",
                Map.of("token", api.capturedStaffInviteToken(adminEmail), "newPassword", "Admin!Passw0rd1")).status())
                .isEqualTo(204);
        Tokens admin = api.login(adminEmail, "Admin!Passw0rd1");

        String customerEmail = ApiClient.uniqueEmail("cust2");
        api.registerVerified(customerEmail);
        String customerId = api.get("/api/v1/admin/users?q=" + customerEmail, admin.accessToken())
                .json().path("content").get(0).path("publicId").asText();

        assertThat(api.post("/api/v1/admin/users/" + customerId + "/block", Map.of("reason", "Test"), admin.accessToken())
                .status()).isEqualTo(200);

        Response roles = api.put("/api/v1/admin/users/" + customerId + "/roles", Map.of("roles", List.of("SUPPORT")),
                admin.accessToken());
        assertThat(roles.status()).isEqualTo(403);

        Response createStaff = api.post("/api/v1/admin/users",
                Map.of("email", ApiClient.uniqueEmail("x"), "fullName", "X", "roles", List.of("SUPPORT")), admin.accessToken());
        assertThat(createStaff.status()).isEqualTo(403);

        String superAdminId = api.get("/api/v1/me", superAdmin.accessToken()).json().path("publicId").asText();
        Response blockSuperAdmin = api.post("/api/v1/admin/users/" + superAdminId + "/block", Map.of("reason", "x"),
                admin.accessToken());
        assertThat(blockSuperAdmin.status()).isEqualTo(403);

        String adminId = created.json().path("publicId").asText();
        assertThat(api.post("/api/v1/admin/users/" + adminId + "/block", Map.of("reason", "self"), admin.accessToken())
                .status()).isEqualTo(403);
    }

    @Test
    void superAdminChangesRolesAndSessionsEnd() {
        String email = ApiClient.uniqueEmail("promote");
        Tokens customer = api.registerVerified(email);
        String userId = api.get("/api/v1/me", customer.accessToken()).json().path("publicId").asText();

        Response updated = api.put("/api/v1/admin/users/" + userId + "/roles",
                Map.of("roles", List.of("CUSTOMER", "SUPPORT")), superAdmin.accessToken());
        assertThat(updated.status()).as(updated.raw()).isEqualTo(200);
        assertThat(updated.json().path("roles").toString()).contains("SUPPORT");

        assertThat(api.post("/api/v1/auth/refresh", Map.of("refreshToken", customer.refreshToken())).status()).isEqualTo(401);
        Tokens support = api.login(email, ApiClient.PASSWORD);
        assertThat(api.get("/api/v1/admin/users/" + userId, support.accessToken()).status()).isEqualTo(200);
        assertThat(api.post("/api/v1/admin/users/" + userId + "/block", Map.of("reason", "x"), support.accessToken())
                .status()).isEqualTo(403);
    }
}
