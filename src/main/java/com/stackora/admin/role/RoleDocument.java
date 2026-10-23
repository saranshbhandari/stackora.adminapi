package com.stackora.admin.role;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("roles")
public class RoleDocument {

    @Id
    private String roleId;
    private String roleName;
    private String description;
    private boolean active;
    private List<AppAccessGrant> appAccess = new ArrayList<>();
    private Instant createdAt;
    private Instant updatedAt;

    public String getRoleId() { return roleId; }
    public void setRoleId(String roleId) { this.roleId = roleId; }
    public String getRoleName() { return roleName; }
    public void setRoleName(String roleName) { this.roleName = roleName; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public List<AppAccessGrant> getAppAccess() { return appAccess; }
    public void setAppAccess(List<AppAccessGrant> appAccess) { this.appAccess = appAccess; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
