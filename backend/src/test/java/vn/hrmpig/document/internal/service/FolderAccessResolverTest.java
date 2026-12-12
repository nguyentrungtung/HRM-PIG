package vn.hrmpig.document.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import vn.hrmpig.document.EmployeeScopeLookup;
import vn.hrmpig.document.internal.entity.DocumentFolder;
import vn.hrmpig.document.internal.entity.DocumentFolderAcl;
import vn.hrmpig.document.internal.entity.FolderAclTargetType;
import vn.hrmpig.document.internal.entity.FolderPermission;
import vn.hrmpig.document.internal.service.FolderAccessResolver.CallerPrincipals;
import vn.hrmpig.identity.IdentityFacade;
import vn.hrmpig.organization.OrganizationFacade;

class FolderAccessResolverTest {

  private final FolderAccessResolver resolver =
      new FolderAccessResolver(
          mock(IdentityFacade.class),
          mock(EmployeeScopeLookup.class),
          mock(OrganizationFacade.class));

  private static final UUID GROUP_ID = UUID.randomUUID();
  private static final UUID COMPANY_ID = UUID.randomUUID();

  @Test
  void picksHighestMatchingPermissionAcrossRoleUnitAndAllCompany() {
    DocumentFolder folder = folder(null, "Quy chế", false);
    UUID roleA = UUID.randomUUID();
    UUID unitParent = UUID.randomUUID();
    UUID unitChild = UUID.randomUUID();
    List<DocumentFolderAcl> acls =
        List.of(
            new DocumentFolderAcl(
                GROUP_ID,
                COMPANY_ID,
                folder.getId(),
                FolderAclTargetType.ALL_COMPANY,
                null,
                FolderPermission.VIEW),
            new DocumentFolderAcl(
                GROUP_ID,
                COMPANY_ID,
                folder.getId(),
                FolderAclTargetType.UNIT,
                unitParent,
                FolderPermission.UPLOAD),
            new DocumentFolderAcl(
                GROUP_ID,
                COMPANY_ID,
                folder.getId(),
                FolderAclTargetType.ROLE,
                roleA,
                FolderPermission.MANAGE));

    CallerPrincipals principals =
        new CallerPrincipals(false, Set.of(roleA), Set.of(unitChild, unitParent));
    Optional<FolderPermission> perm =
        resolver.resolve(
            folder.getId(),
            principals,
            Map.of(folder.getId(), folder),
            Map.of(folder.getId(), acls));

    assertThat(perm).contains(FolderPermission.MANAGE);
  }

  @Test
  void inheritsParentAclsWhenInheritParentIsTrueAndStopsWhenFalse() {
    DocumentFolder root = folder(null, "Root", true);
    DocumentFolder child = folder(root.getId(), "Child", true);
    DocumentFolder restricted = folder(root.getId(), "Restricted", false);

    UUID roleLeader = UUID.randomUUID();
    List<DocumentFolderAcl> rootAcls =
        List.of(
            new DocumentFolderAcl(
                GROUP_ID,
                COMPANY_ID,
                root.getId(),
                FolderAclTargetType.ALL_COMPANY,
                null,
                FolderPermission.VIEW));
    List<DocumentFolderAcl> restrictedAcls =
        List.of(
            new DocumentFolderAcl(
                GROUP_ID,
                COMPANY_ID,
                restricted.getId(),
                FolderAclTargetType.ROLE,
                roleLeader,
                FolderPermission.MANAGE));

    Map<UUID, DocumentFolder> byId =
        Map.of(root.getId(), root, child.getId(), child, restricted.getId(), restricted);
    Map<UUID, List<DocumentFolderAcl>> aclMap =
        Map.of(root.getId(), rootAcls, restricted.getId(), restrictedAcls);
    CallerPrincipals employee = new CallerPrincipals(false, Set.of(UUID.randomUUID()), Set.of());

    assertThat(resolver.resolve(child.getId(), employee, byId, aclMap))
        .contains(FolderPermission.VIEW);
    assertThat(resolver.resolve(restricted.getId(), employee, byId, aclMap)).isEmpty();
  }

  @Test
  void companyManagerAlwaysGetsManage() {
    DocumentFolder folder = folder(null, "Secret", false);
    CallerPrincipals manager = new CallerPrincipals(true, Set.of(), Set.of());

    assertThat(resolver.resolve(folder.getId(), manager, Map.of(folder.getId(), folder), Map.of()))
        .contains(FolderPermission.MANAGE);
  }

  private static DocumentFolder folder(UUID parentId, String name, boolean inheritParent) {
    DocumentFolder f = new DocumentFolder(GROUP_ID, COMPANY_ID, parentId, name, inheritParent);
    ReflectionTestUtils.setField(f, "id", UUID.randomUUID());
    return f;
  }
}
