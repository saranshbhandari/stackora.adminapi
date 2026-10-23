package com.stackora.admin.app;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("apps")
public class AppDocument {

    @Id
    private String appId;
    private String name;
    private String description;
    private String url;
    private IntegrationType integrationType;
    private FederationConfig federation;
    private boolean active;
    private List<AccessFlag> accessFlags = new ArrayList<>();
    private AppIcon icon;
    private Instant createdAt;
    private Instant updatedAt;

    public String getAppId() { return appId; }
    public void setAppId(String appId) { this.appId = appId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getUrl() { return url; }
    public void setUrl(String url) { this.url = url; }
    public IntegrationType getIntegrationType() { return integrationType; }
    public void setIntegrationType(IntegrationType integrationType) { this.integrationType = integrationType; }
    public FederationConfig getFederation() { return federation; }
    public void setFederation(FederationConfig federation) { this.federation = federation; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public List<AccessFlag> getAccessFlags() { return accessFlags; }
    public void setAccessFlags(List<AccessFlag> accessFlags) { this.accessFlags = accessFlags; }
    public AppIcon getIcon() { return icon; }
    public void setIcon(AppIcon icon) { this.icon = icon; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
