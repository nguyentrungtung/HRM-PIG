package vn.hrmpig.document.internal.service;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import vn.hrmpig.document.DocumentFacade;
import vn.hrmpig.document.internal.dto.FolderRequest;
import vn.hrmpig.document.internal.dto.FolderTreeResponse;
import vn.hrmpig.document.internal.entity.DocumentType;
import vn.hrmpig.document.internal.repository.DocumentTypeRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.devseed.DevSeedContext;
import vn.hrmpig.shared.devseed.DevSeedOnly;
import vn.hrmpig.shared.devseed.DevSeedStep;

/**
 * Seeds default document types, sample library folders/files ("Quy chế", "Biểu mẫu") and one
 * employee document for the demo staff member (TASK-038, TASK-062).
 */
@Component
@DevSeedOnly
class DocumentDevSeed implements DevSeedStep {

  private static final Logger LOG = LoggerFactory.getLogger(DocumentDevSeed.class);

  private final DocumentFacade documents;
  private final OrganizationFacade orgs;
  private final DocumentFolderService folderService;
  private final LibraryDocumentService libraryService;
  private final EmployeeDocumentService employeeDocService;
  private final DocumentTypeRepository docTypes;

  DocumentDevSeed(
      DocumentFacade documents,
      OrganizationFacade orgs,
      DocumentFolderService folderService,
      LibraryDocumentService libraryService,
      EmployeeDocumentService employeeDocService,
      DocumentTypeRepository docTypes) {
    this.documents = documents;
    this.orgs = orgs;
    this.folderService = folderService;
    this.libraryService = libraryService;
    this.employeeDocService = employeeDocService;
    this.docTypes = docTypes;
  }

  @Override
  public int order() {
    return 55;
  }

  @Override
  public void seed(DevSeedContext context) {
    UUID groupId = orgs.groupId();
    for (String company : context.companyCodes()) {
      UUID companyId = context.company(company);
      documents.ensureDefaultTypes(groupId, companyId);
      FolderTreeResponse policyFolder =
          folderService.create(new FolderRequest(companyId, null, "Quy chế"));
      FolderTreeResponse formFolder =
          folderService.create(new FolderRequest(companyId, null, "Biểu mẫu"));
      UUID staffId = context.accountHolder(company, DevSeedContext.STAFF_PREFIX);
      uploadSampleFiles(company, companyId, policyFolder.id(), formFolder.id(), staffId);
    }
  }

  private void uploadSampleFiles(
      String company, UUID companyId, UUID policyFolderId, UUID formFolderId, UUID staffId) {
    try {
      libraryService.upload(
          policyFolderId,
          classpathFile("devseed/noi-quy-lao-dong.pdf", "noi-quy-lao-dong.pdf", "application/pdf"));
      libraryService.upload(
          formFolderId,
          classpathFile(
              "devseed/don-xin-nghi-phep.docx",
              "don-xin-nghi-phep.docx",
              "application/vnd.openxmlformats-officedocument.wordprocessingml.document"));
      List<DocumentType> types = docTypes.findByCompanyIdOrderByNameAsc(companyId);
      if (!types.isEmpty()) {
        DocumentType chosen = types.getFirst();
        LocalDate today = LocalDate.now();
        employeeDocService.upload(
            staffId,
            chosen.getId(),
            classpathFile(
                "devseed/giay-kham-suc-khoe.pdf", "giay-kham-suc-khoe.pdf", "application/pdf"),
            today.minusMonths(1),
            chosen.isRequiresExpiry() ? today.plusYears(1) : null,
            "Hồ sơ mẫu bổ sung khi khởi tạo dev");
      }
    } catch (RuntimeException ex) {
      // Garage S3 or ClamAV may be unavailable outside full compose; keep folders & other seeds.
      LOG.warn("Skipped demo document upload for {}: {}", company, ex.getMessage());
    }
  }

  private static MultipartFile classpathFile(String path, String filename, String contentType) {
    try {
      byte[] bytes = new ClassPathResource(path).getInputStream().readAllBytes();
      return new InMemoryMultipartFile(filename, contentType, bytes);
    } catch (IOException ex) {
      throw new IllegalStateException("Missing devseed resource " + path, ex);
    }
  }

  private static final class InMemoryMultipartFile implements MultipartFile {

    private final String filename;
    private final String contentType;
    private final byte[] bytes;

    private InMemoryMultipartFile(String filename, String contentType, byte[] bytes) {
      this.filename = filename;
      this.contentType = contentType;
      this.bytes = bytes;
    }

    @Override
    public String getName() {
      return "file";
    }

    @Override
    public String getOriginalFilename() {
      return filename;
    }

    @Override
    public String getContentType() {
      return contentType;
    }

    @Override
    public boolean isEmpty() {
      return bytes.length == 0;
    }

    @Override
    public long getSize() {
      return bytes.length;
    }

    @Override
    public byte[] getBytes() {
      return bytes.clone();
    }

    @Override
    public InputStream getInputStream() {
      return new ByteArrayInputStream(bytes);
    }

    @Override
    public void transferTo(File dest) throws IOException {
      Files.write(dest.toPath(), bytes);
    }
  }
}
