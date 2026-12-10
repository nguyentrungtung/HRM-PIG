package vn.hrmpig.identity.internal.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** A role of one company (VAI_TRO, BR-02): permissions + one data scope + the sensitive flag. */
@Entity
@Table(name = "iam_role")
public class Role extends CompanyScopedEntity {

  @Column(name = "name", nullable = false, length = 100)
  private String name;

  @Enumerated(EnumType.STRING)
  @Column(name = "scope", nullable = false, length = 10)
  private RoleScope scope;

  @Column(name = "view_sensitive", nullable = false)
  private boolean viewSensitive;

  @Enumerated(EnumType.STRING)
  @Column(name = "template_code", length = 20, updatable = false)
  private RoleTemplate templateCode;

  @ElementCollection(fetch = FetchType.EAGER)
  @CollectionTable(name = "iam_role_permission", joinColumns = @JoinColumn(name = "role_id"))
  private Set<RolePermission> permissions = new HashSet<>();

  /** For JPA only. */
  protected Role() {}

  /** Creates a role of a company. */
  public Role(UUID groupId, UUID companyId, RoleDefinition definition) {
    super(groupId, companyId);
    apply(definition);
  }

  /** The template role {@code template} of a company. */
  public static Role fromTemplate(UUID groupId, UUID companyId, RoleTemplate template) {
    Role role =
        new Role(
            groupId,
            companyId,
            new RoleDefinition(
                template.displayName(),
                template.scope(),
                template.viewSensitive(),
                template.permissions()));
    role.templateCode = template;
    return role;
  }

  /** Replaces name, scope, sensitive flag and permissions. */
  public final void apply(RoleDefinition definition) {
    this.name = definition.name();
    this.scope = definition.scope();
    this.viewSensitive = definition.viewSensitive();
    this.permissions.clear();
    this.permissions.addAll(definition.permissions());
  }

  /** What this role grants, as a definition. */
  public RoleDefinition definition() {
    return new RoleDefinition(name, scope, viewSensitive, Set.copyOf(permissions));
  }

  public String getName() {
    return name;
  }

  public RoleScope getScope() {
    return scope;
  }

  public boolean isViewSensitive() {
    return viewSensitive;
  }

  public RoleTemplate getTemplateCode() {
    return templateCode;
  }

  public Set<RolePermission> getPermissions() {
    return Set.copyOf(permissions);
  }
}
