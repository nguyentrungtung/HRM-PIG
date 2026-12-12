package vn.hrmpig.document.internal.service;

import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.document.DocumentFacade;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.devseed.DevSeedContext;
import vn.hrmpig.shared.devseed.DevSeedOnly;
import vn.hrmpig.shared.devseed.DevSeedStep;

/** Seeds default document types for each demo company (TASK-038). */
@Component
@DevSeedOnly
class DocumentDevSeed implements DevSeedStep {

  private final DocumentFacade documents;
  private final OrganizationFacade orgs;

  DocumentDevSeed(DocumentFacade documents, OrganizationFacade orgs) {
    this.documents = documents;
    this.orgs = orgs;
  }

  @Override
  public int order() {
    return 50;
  }

  @Override
  public void seed(DevSeedContext context) {
    UUID groupId = orgs.groupId();
    for (UUID companyId : orgs.companyIds()) {
      documents.ensureDefaultTypes(groupId, companyId);
    }
  }
}
