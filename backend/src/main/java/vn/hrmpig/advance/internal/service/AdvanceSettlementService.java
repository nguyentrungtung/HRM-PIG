package vn.hrmpig.advance.internal.service;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import vn.hrmpig.advance.internal.dto.AdvanceDetailResponse;
import vn.hrmpig.advance.internal.dto.AdvanceReceiptResponse;
import vn.hrmpig.advance.internal.dto.ConfirmSettlementRequest;
import vn.hrmpig.advance.internal.dto.CreateSettlementAssetRequest;
import vn.hrmpig.advance.internal.dto.ReturnSettlementRequest;
import vn.hrmpig.advance.internal.dto.SettlementLineRequest;
import vn.hrmpig.advance.internal.dto.SubmitSettlementRequest;
import vn.hrmpig.advance.internal.entity.Advance;
import vn.hrmpig.advance.internal.entity.AdvanceReceipt;
import vn.hrmpig.advance.internal.entity.AdvanceSettlementLine;
import vn.hrmpig.advance.internal.repository.AdvanceReceiptRepository;
import vn.hrmpig.advance.internal.repository.AdvanceRepository;
import vn.hrmpig.advance.internal.repository.AdvanceSettlementLineRepository;
import vn.hrmpig.asset.AssetFacade;
import vn.hrmpig.document.AttachmentFacade;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.StaleEdits;

/**
 * Settlement lifecycle: receipt upload/preview, settlement submission, HR return/confirm, and
 * creating an asset from a settlement line (US-55, BR-45, ADR-0022).
 */
@Service
public class AdvanceSettlementService {

  private static final Set<String> RECEIPT_TYPES =
      Set.of("image/jpeg", "image/png", "application/pdf");
  private static final int RECEIPT_MAX_BYTES = 10 * 1024 * 1024;

  private final AdvanceRepository advances;
  private final AdvanceSettlementLineRepository lines;
  private final AdvanceReceiptRepository receipts;
  private final AdvanceService advanceService;
  private final AdvanceGuard guard;
  private final OrganizationFacade orgs;
  private final AttachmentFacade attachments;
  private final AssetFacade assets;
  private final ApplicationEventPublisher events;
  private final TransactionTemplate readOnlyTx;
  private final TransactionTemplate writeTx;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  AdvanceSettlementService(
      AdvanceRepository advances,
      AdvanceSettlementLineRepository lines,
      AdvanceReceiptRepository receipts,
      AdvanceService advanceService,
      AdvanceGuard guard,
      OrganizationFacade orgs,
      AttachmentFacade attachments,
      AssetFacade assets,
      ApplicationEventPublisher events,
      PlatformTransactionManager txManager,
      Clock clock) {
    this.advances = advances;
    this.lines = lines;
    this.receipts = receipts;
    this.advanceService = advanceService;
    this.guard = guard;
    this.orgs = orgs;
    this.attachments = attachments;
    this.assets = assets;
    this.events = events;
    this.readOnlyTx = new TransactionTemplate(txManager);
    this.readOnlyTx.setReadOnly(true);
    this.writeTx = new TransactionTemplate(txManager);
    this.clock = clock;
  }

  /**
   * Uploads and virus-scans a receipt file (JPG/PNG/PDF <= 10 MB) for an advance. Validates file
   * size before reading bytes and keeps ClamAV/S3 I/O completely outside DB transactions/row locks.
   */
  public AdvanceReceiptResponse uploadReceipt(UUID advanceId, MultipartFile file) {
    CallerAccess caller = guard.caller();
    validateReceiptSize(file);
    UUID companyId =
        readOnlyTx.execute(status -> {
          Advance advance =
              advances
                  .findById(advanceId)
                  .orElseThrow(() ->
                      new BusinessException(
                          AdvanceErrorCode.ADVANCE_NOT_FOUND, "Advance not found"));
          guard.checkSubmitter(caller, advance);
          if (!AdvanceRules.canSubmitSettlement(advance.getStatus())) {
            throw new BusinessException(
                AdvanceErrorCode.ADVANCE_INVALID_STATE,
                "Receipts can only be uploaded while DISBURSED");
          }
          return advance.getCompanyId();
        });
    byte[] bytes = readReceiptBytes(file);
    AttachmentFacade.StoredAttachment stored =
        attachments.store(
            companyId,
            "advance",
            file.getOriginalFilename(),
            bytes,
            RECEIPT_TYPES,
            RECEIPT_MAX_BYTES);
    return persistReceiptOrCleanup(advanceId, caller, stored);
  }

  /** Reads receipt bytes if caller is allowed to view the advance; S3 I/O runs outside DB TX. */
  public AttachmentFacade.AttachmentContent readReceipt(UUID advanceId, UUID attachmentId) {
    CallerAccess caller = guard.caller();
    readOnlyTx.executeWithoutResult(status -> {
      Advance advance =
          advances
              .findById(advanceId)
              .orElseThrow(() ->
                  new BusinessException(AdvanceErrorCode.ADVANCE_NOT_FOUND, "Advance not found"));
      guard.checkView(caller, advance, false);
      receipts
          .findByAdvanceIdAndAttachmentId(advanceId, attachmentId)
          .orElseThrow(() ->
              new BusinessException(
                  AdvanceErrorCode.ADVANCE_RECEIPT_NOT_FOUND, "Receipt not found"));
    });
    return attachments
        .read(attachmentId)
        .orElseThrow(() ->
            new BusinessException(AdvanceErrorCode.ADVANCE_RECEIPT_NOT_FOUND, "Receipt not found"));
  }

  private static void validateReceiptSize(MultipartFile file) {
    if (file == null || file.isEmpty()) {
      throw new BusinessException(
          AdvanceErrorCode.ADVANCE_INVALID_RECEIPT, "Receipt file is required");
    }
    if (file.getSize() > RECEIPT_MAX_BYTES) {
      throw new BusinessException(
          AdvanceErrorCode.ADVANCE_RECEIPT_TOO_LARGE, "Receipt exceeds maximum size of 10 MB");
    }
  }

  private static byte[] readReceiptBytes(MultipartFile file) {
    try {
      return file.getBytes();
    } catch (IOException e) {
      throw new BusinessException(
          AdvanceErrorCode.ADVANCE_INVALID_RECEIPT, "Cannot read the uploaded receipt");
    }
  }

  private AdvanceReceiptResponse persistReceiptOrCleanup(
      UUID advanceId, CallerAccess caller, AttachmentFacade.StoredAttachment stored) {
    try {
      return writeTx.execute(status -> {
        Advance locked = advanceService.lockById(advanceId);
        guard.checkSubmitter(caller, locked);
        if (!AdvanceRules.canSubmitSettlement(locked.getStatus())) {
          throw new BusinessException(
              AdvanceErrorCode.ADVANCE_INVALID_STATE,
              "Receipts can only be uploaded while DISBURSED");
        }
        AdvanceReceipt receipt =
            receipts.save(
                new AdvanceReceipt(
                    UUID.randomUUID(),
                    orgs.groupId(),
                    locked.getCompanyId(),
                    locked.getId(),
                    stored.id(),
                    stored.originalName(),
                    stored.contentType(),
                    stored.sizeBytes(),
                    caller.accountId(),
                    Instant.now(clock)));
        return new AdvanceReceiptResponse(
            receipt.getAttachmentId(),
            receipt.getOriginalName(),
            receipt.getContentType(),
            receipt.getSizeBytes());
      });
    } catch (RuntimeException ex) {
      deleteAttachmentQuietly(stored.id(), ex);
      throw ex;
    }
  }

  private void deleteAttachmentQuietly(UUID attachmentId, RuntimeException primary) {
    try {
      attachments.delete(attachmentId);
    } catch (RuntimeException cleanupEx) {
      primary.addSuppressed(cleanupEx);
    }
  }

  /** Submits or resubmits settlement lines (submitter only while DISBURSED, AC7, AC10, AC11). */
  @Transactional
  public AdvanceDetailResponse submitSettlement(UUID advanceId, SubmitSettlementRequest request) {
    CallerAccess caller = guard.caller();
    Advance advance = advanceService.lockById(advanceId);
    guard.checkSubmitter(caller, advance);
    if (request.version() != null) {
      StaleEdits.check(request.version(), advance.getVersion());
    }
    if (!AdvanceRules.canSubmitSettlement(advance.getStatus())) {
      throw new BusinessException(
          AdvanceErrorCode.ADVANCE_INVALID_STATE, "Settlement cannot be edited in current state");
    }
    AdvanceRules.validateLines(request.lines());

    Map<UUID, String> receiptNames = resolveReceipts(advanceId, request.lines());
    lines.deleteByAdvanceId(advanceId);
    lines.flush();

    List<AdvanceSettlementLine> savedLines = new ArrayList<>();
    for (int i = 0; i < request.lines().size(); i++) {
      SettlementLineRequest item = request.lines().get(i);
      String receiptName =
          item.receiptAttachmentId() == null ? null : receiptNames.get(item.receiptAttachmentId());
      savedLines.add(
          new AdvanceSettlementLine(
              UUID.randomUUID(),
              advanceId,
              i + 1,
              item.description().strip(),
              item.purchaseDate(),
              item.amount(),
              item.receiptAttachmentId(),
              receiptName,
              blankToNull(item.noReceiptReason())));
    }
    lines.saveAllAndFlush(savedLines);

    long totalSpent =
        AdvanceRules.totalSpent(
            request.lines().stream().map(SettlementLineRequest::amount).toList());
    long disbursed = advance.getDisbursedAmount() == null ? 0L : advance.getDisbursedAmount();
    advance.submitSettlement(
        totalSpent, AdvanceRules.difference(disbursed, totalSpent), Instant.now(clock));
    return advanceService.toDetail(advances.saveAndFlush(advance));
  }

  /** Returns a submitted settlement to the submitter with a reason (HR, AC11). */
  @Transactional
  public AdvanceDetailResponse returnSettlement(UUID advanceId, ReturnSettlementRequest request) {
    Advance advance = advanceService.lockById(advanceId);
    guard.require(advance.getCompanyId(), Action.UPDATE);
    if (request.version() != null) {
      StaleEdits.check(request.version(), advance.getVersion());
    }
    if (!AdvanceRules.canReturnOrConfirmSettlement(advance.getStatus())) {
      throw new BusinessException(
          AdvanceErrorCode.ADVANCE_INVALID_STATE, "Settlement is not awaiting confirmation");
    }
    advance.returnSettlement(request.reason().strip());
    Advance saved = advances.saveAndFlush(advance);
    events.publishEvent(
        new AdvanceNotificationEvent(
            saved.getId(), saved.getCompanyId(), AdvanceNotificationEvent.Kind.RETURNED));
    return advanceService.toDetail(saved);
  }

  /** Confirms a settlement (refund received / top-up paid) and locks editing (HR, AC8, AC9). */
  @Transactional
  public AdvanceDetailResponse confirmSettlement(UUID advanceId, ConfirmSettlementRequest request) {
    Advance advance = advanceService.lockById(advanceId);
    final CallerAccess caller = guard.require(advance.getCompanyId(), Action.UPDATE);
    ConfirmSettlementRequest body =
        request == null ? new ConfirmSettlementRequest(null, null, null) : request;
    if (body.version() != null) {
      StaleEdits.check(body.version(), advance.getVersion());
    }
    if (!AdvanceRules.canReturnOrConfirmSettlement(advance.getStatus())) {
      throw new BusinessException(
          AdvanceErrorCode.ADVANCE_INVALID_STATE, "Settlement is not awaiting confirmation");
    }
    long diff = advance.getDifferenceAmount() == null ? 0L : advance.getDifferenceAmount();
    if (diff != 0 && body.method() == null) {
      throw new BusinessException(
          AdvanceErrorCode.ADVANCE_SETTLEMENT_METHOD_REQUIRED,
          "Payment method is required when difference is non-zero");
    }
    advance.confirmSettlement(
        caller.accountId(),
        advanceService.actorName(caller),
        body.method(),
        blankToNull(body.note()),
        Instant.now(clock));
    Advance saved = advances.saveAndFlush(advance);
    events.publishEvent(
        new AdvanceNotificationEvent(
            saved.getId(), saved.getCompanyId(), AdvanceNotificationEvent.Kind.SETTLED));
    return advanceService.toDetail(saved);
  }

  /** Creates an asset from a settlement line and links them atomically (AC12, ADR-0022). */
  @Transactional
  public AdvanceDetailResponse createAssetFromLine(
      UUID advanceId, UUID lineId, CreateSettlementAssetRequest request) {
    Advance advance = advanceService.lockById(advanceId);
    guard.require(advance.getCompanyId(), Action.UPDATE);
    if (!AdvanceRules.canCreateAsset(advance.getStatus())) {
      throw new BusinessException(
          AdvanceErrorCode.ADVANCE_INVALID_STATE, "Cannot create asset in current advance state");
    }
    AdvanceSettlementLine line =
        lines
            .findByIdAndAdvanceId(lineId, advanceId)
            .orElseThrow(() ->
                new BusinessException(
                    AdvanceErrorCode.ADVANCE_LINE_NOT_FOUND, "Settlement line not found"));
    if (line.getAssetId() != null) {
      throw new BusinessException(
          AdvanceErrorCode.ADVANCE_LINE_ASSET_EXISTS,
          "An asset was already created from this line");
    }
    AssetFacade.CreatedAsset created =
        assets.createFromSource(
            advance.getCompanyId(),
            new AssetFacade.NewAsset(
                request.typeId(),
                request.code(),
                request.name().strip(),
                request.serial(),
                request.value(),
                request.purchaseDate(),
                request.supplier(),
                request.note(),
                "advance-line:" + lineId));
    line.linkAsset(created.id(), created.code());
    lines.saveAndFlush(line);
    return advanceService.toDetail(advance);
  }

  private Map<UUID, String> resolveReceipts(UUID advanceId, List<SettlementLineRequest> items) {
    Map<UUID, String> names = new HashMap<>();
    for (SettlementLineRequest item : items) {
      UUID attachmentId = item.receiptAttachmentId();
      if (attachmentId != null && !names.containsKey(attachmentId)) {
        AdvanceReceipt receipt =
            receipts
                .findByAdvanceIdAndAttachmentId(advanceId, attachmentId)
                .orElseThrow(() ->
                    new BusinessException(
                        AdvanceErrorCode.ADVANCE_INVALID_RECEIPT,
                        "Receipt does not belong to this advance"));
        names.put(attachmentId, receipt.getOriginalName());
      }
    }
    return names;
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }
}
