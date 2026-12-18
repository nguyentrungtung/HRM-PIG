package vn.hrmpig.asset.internal.service;

import java.io.IOException;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import vn.hrmpig.asset.internal.dto.AssetResponse;
import vn.hrmpig.asset.internal.entity.Asset;
import vn.hrmpig.asset.internal.repository.AssetRepository;
import vn.hrmpig.document.AttachmentFacade;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.identity.Action;
import vn.hrmpig.shared.BusinessException;

/**
 * Uploads and serves asset photos (JPEG/PNG, at most 5 MB, virus-scanned). External I/O (ClamAV
 * scan, Garage S3 put/get/delete) runs outside database transactions via {@link
 * TransactionTemplate}.
 */
@Service
public class AssetPhotoService {

  static final Set<String> PHOTO_TYPES = Set.of("image/jpeg", "image/png");
  static final int PHOTO_MAX_BYTES = 5 * 1024 * 1024;

  private static final Logger LOG = LoggerFactory.getLogger(AssetPhotoService.class);

  private final AssetRepository assets;
  private final AssetGuard guard;
  private final AssetQueryService queries;
  private final EmployeeFacade employees;
  private final AttachmentFacade attachments;
  private final TransactionTemplate readTx;
  private final TransactionTemplate writeTx;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  AssetPhotoService(
      AssetRepository assets,
      AssetGuard guard,
      AssetQueryService queries,
      EmployeeFacade employees,
      AttachmentFacade attachments,
      PlatformTransactionManager transactionManager) {
    this.assets = assets;
    this.guard = guard;
    this.queries = queries;
    this.employees = employees;
    this.attachments = attachments;
    this.readTx = new TransactionTemplate(transactionManager);
    this.readTx.setReadOnly(true);
    this.writeTx = new TransactionTemplate(transactionManager);
  }

  /** Stores or replaces the photo (JPEG/PNG, at most 5 MB, virus-scanned) outside DB TX. */
  public AssetResponse uploadPhoto(UUID id, MultipartFile file) {
    UUID companyId =
        readTx.execute(status -> {
          Asset asset = queries.find(id);
          guard.require(asset.getCompanyId(), Action.UPDATE);
          return asset.getCompanyId();
        });
    byte[] bytes = readValidatedBytes(file);
    AttachmentFacade.StoredAttachment stored =
        attachments.store(
            companyId, "asset", file.getOriginalFilename(), bytes, PHOTO_TYPES, PHOTO_MAX_BYTES);
    Replacement replacement;
    try {
      replacement =
          Objects.requireNonNull(
              writeTx.execute(status -> {
                Asset asset = queries.find(id);
                guard.require(asset.getCompanyId(), Action.UPDATE);
                UUID previous = asset.getPhotoAttachmentId();
                asset.setPhotoAttachmentId(stored.id());
                Asset saved = assets.saveAndFlush(asset);
                return new Replacement(previous, queries.toResponse(saved));
              }),
              "Asset photo transaction returned null");
    } catch (RuntimeException ex) {
      deleteQuietly(stored.id(), "orphan uploaded asset photo");
      throw ex;
    }
    if (replacement.previousAttachmentId() != null) {
      deleteQuietly(replacement.previousAttachmentId(), "previous asset photo");
    }
    return replacement.response();
  }

  /** The photo, for HR with ASSETS:VIEW or the employee who holds the asset. */
  public AttachmentFacade.AttachmentContent photo(UUID id) {
    UUID photoId =
        readTx.execute(status -> {
          Asset asset = queries.find(id);
          if (!guard.can(asset.getCompanyId(), Action.VIEW) && !heldByCaller(asset)) {
            throw new AccessDeniedException("Missing ASSETS:VIEW");
          }
          if (asset.getPhotoAttachmentId() == null) {
            throw new BusinessException(AssetErrorCode.ASSET_NO_PHOTO, "Asset has no photo");
          }
          return asset.getPhotoAttachmentId();
        });
    return attachments
        .read(photoId)
        .orElseThrow(
            () -> new BusinessException(AssetErrorCode.ASSET_NO_PHOTO, "Asset has no photo"));
  }

  /** Returns whether the asset is currently held by the employee linked to the caller's account. */
  private boolean heldByCaller(Asset asset) {
    if (asset.getHolderEmployeeId() == null) {
      return false;
    }
    return employees
        .profileByAccount(guard.caller().accountId())
        .map(p -> p.id().equals(asset.getHolderEmployeeId()))
        .orElse(false);
  }

  private static byte[] readValidatedBytes(MultipartFile file) {
    if (file == null || file.isEmpty()) {
      throw new BusinessException(
          AssetErrorCode.ASSET_PHOTO_EMPTY, "Uploaded photo must not be empty");
    }
    requireWithinLimit(file.getSize());
    byte[] bytes = readRawBytes(file);
    if (bytes.length == 0) {
      throw new BusinessException(
          AssetErrorCode.ASSET_PHOTO_EMPTY, "Uploaded photo must not be empty");
    }
    requireWithinLimit(bytes.length);
    return bytes;
  }

  private static void requireWithinLimit(long sizeBytes) {
    if (sizeBytes > PHOTO_MAX_BYTES) {
      throw new BusinessException(
          AssetErrorCode.ASSET_PHOTO_TOO_LARGE, "Photo exceeds " + PHOTO_MAX_BYTES + " bytes");
    }
  }

  private static byte[] readRawBytes(MultipartFile file) {
    try {
      return file.getBytes();
    } catch (IOException e) {
      throw new BusinessException(AssetErrorCode.ASSET_NO_PHOTO, "Cannot read the upload");
    }
  }

  private void deleteQuietly(UUID attachmentId, String label) {
    try {
      attachments.delete(attachmentId);
    } catch (RuntimeException ex) {
      LOG.warn("Failed to delete {} {}", label, attachmentId, ex);
    }
  }

  private record Replacement(UUID previousAttachmentId, AssetResponse response) {}
}
