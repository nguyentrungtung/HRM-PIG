package vn.hrmpig.advance.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import vn.hrmpig.advance.internal.entity.Advance;
import vn.hrmpig.advance.internal.entity.AdvanceReceipt;
import vn.hrmpig.advance.internal.entity.AdvanceStatus;
import vn.hrmpig.advance.internal.repository.AdvanceReceiptRepository;
import vn.hrmpig.advance.internal.repository.AdvanceRepository;
import vn.hrmpig.advance.internal.repository.AdvanceSettlementLineRepository;
import vn.hrmpig.asset.AssetFacade;
import vn.hrmpig.correspondence.internal.dto.AttachmentKind;
import vn.hrmpig.correspondence.internal.service.CorrespondenceAttachmentService;
import vn.hrmpig.document.AttachmentFacade;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.notification.internal.service.AnnouncementQueryService;
import vn.hrmpig.notification.internal.service.AnnouncementService;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.support.RecordingTransactionManager;

class AdvanceSettlementServiceTest {

  private AdvanceRepository advances;
  private AdvanceSettlementLineRepository lines;
  private AdvanceReceiptRepository receipts;
  private AdvanceService advanceService;
  private AdvanceGuard guard;
  private OrganizationFacade orgs;
  private AttachmentFacade attachments;
  private AssetFacade assets;
  private ApplicationEventPublisher events;
  private RecordingTransactionManager txManager;
  private AdvanceSettlementService service;

  @BeforeEach
  void setUp() {
    advances = mock(AdvanceRepository.class);
    lines = mock(AdvanceSettlementLineRepository.class);
    receipts = mock(AdvanceReceiptRepository.class);
    advanceService = mock(AdvanceService.class);
    guard = mock(AdvanceGuard.class);
    orgs = mock(OrganizationFacade.class);
    attachments = mock(AttachmentFacade.class);
    assets = mock(AssetFacade.class);
    events = mock(ApplicationEventPublisher.class);
    txManager = new RecordingTransactionManager();
    CallerAccess caller = mock(CallerAccess.class);
    when(caller.accountId()).thenReturn(UUID.randomUUID());
    when(guard.caller()).thenReturn(caller);

    service =
        new AdvanceSettlementService(
            advances,
            lines,
            receipts,
            advanceService,
            guard,
            orgs,
            attachments,
            assets,
            events,
            txManager,
            Clock.fixed(Instant.parse("2026-12-18T00:00:00Z"), ZoneOffset.UTC));
  }

  @Test
  void rejectsOversizedReceiptBeforeReadingBytes() throws Exception {
    MultipartFile oversized = mock(MultipartFile.class);
    when(oversized.isEmpty()).thenReturn(false);
    when(oversized.getSize()).thenReturn(10L * 1024 * 1024 + 1);

    assertThatThrownBy(() -> service.uploadReceipt(UUID.randomUUID(), oversized))
        .isInstanceOf(BusinessException.class)
        .extracting(ex -> ((BusinessException) ex).getErrorCode())
        .isEqualTo(AdvanceErrorCode.ADVANCE_RECEIPT_TOO_LARGE);

    verify(oversized, never()).getBytes();
    verifyNoInteractions(advances, advanceService, attachments, receipts);
    assertThat(txManager.events()).isEmpty();

    MultipartFile empty = mock(MultipartFile.class);
    when(empty.isEmpty()).thenReturn(true);
    assertThatThrownBy(() -> service.uploadReceipt(UUID.randomUUID(), empty))
        .isInstanceOf(BusinessException.class)
        .extracting(ex -> ((BusinessException) ex).getErrorCode())
        .isEqualTo(AdvanceErrorCode.ADVANCE_INVALID_RECEIPT);
    verify(empty, never()).getBytes();
  }

  @Test
  void readReceiptFetchesAttachmentContentOutsideDbTransaction() {
    UUID advanceId = UUID.randomUUID();
    UUID attachmentId = UUID.randomUUID();
    Advance advance = mock(Advance.class);
    when(advances.findById(advanceId)).thenReturn(Optional.of(advance));
    when(receipts.findByAdvanceIdAndAttachmentId(advanceId, attachmentId))
        .thenReturn(Optional.of(mock(AdvanceReceipt.class)));
    when(attachments.read(attachmentId))
        .thenAnswer(inv -> {
          assertThat(txManager.isActive()).isFalse();
          return Optional.of(
              new AttachmentFacade.AttachmentContent(
                  "bill.pdf", "application/pdf", "%PDF-1.4".getBytes()));
        });

    AttachmentFacade.AttachmentContent content = service.readReceipt(advanceId, attachmentId);
    assertThat(content.filename()).isEqualTo("bill.pdf");
    assertThat(txManager.events()).containsExactly("begin-ro", "commit");
  }

  @Test
  void cleansUpAttachmentWhenStateChangesConcurrently() throws Exception {
    UUID advanceId = UUID.randomUUID();
    UUID companyId = UUID.randomUUID();
    UUID attachmentId = UUID.randomUUID();

    Advance precheck = mock(Advance.class);
    when(precheck.getCompanyId()).thenReturn(companyId);
    when(precheck.getStatus()).thenReturn(AdvanceStatus.DISBURSED);
    when(advances.findById(advanceId)).thenReturn(Optional.of(precheck));

    MultipartFile file = mock(MultipartFile.class);
    when(file.isEmpty()).thenReturn(false);
    when(file.getSize()).thenReturn(128L);
    when(file.getOriginalFilename()).thenReturn("bill.pdf");
    when(file.getBytes()).thenReturn("%PDF-1.4\nok".getBytes());

    when(attachments.store(any(), anyString(), anyString(), any(), any(), anyInt()))
        .thenAnswer(inv -> {
          assertThat(txManager.isActive()).isFalse();
          return new AttachmentFacade.StoredAttachment(
              attachmentId, "bill.pdf", "application/pdf", 11L);
        });

    Advance locked = mock(Advance.class);
    when(locked.getStatus()).thenReturn(AdvanceStatus.PENDING_CONFIRMATION);
    when(advanceService.lockById(advanceId)).thenReturn(locked);

    assertThatThrownBy(() -> service.uploadReceipt(advanceId, file))
        .isInstanceOf(BusinessException.class)
        .extracting(ex -> ((BusinessException) ex).getErrorCode())
        .isEqualTo(AdvanceErrorCode.ADVANCE_INVALID_STATE);

    verify(attachments).delete(attachmentId);
    assertThat(txManager.events()).containsExactly("begin-ro", "commit", "begin-rw", "rollback");
  }

  @Test
  void attachmentCallersDoNotWrapExternalIoInTransactional() throws Exception {
    assertThat(
            AnnouncementService.class
                .getDeclaredMethod("uploadAttachment", UUID.class, MultipartFile.class)
                .isAnnotationPresent(Transactional.class))
        .isFalse();
    assertThat(
            AnnouncementQueryService.class
                .getDeclaredMethod("downloadAttachment", UUID.class, UUID.class)
                .isAnnotationPresent(Transactional.class))
        .isFalse();
    assertThat(
            CorrespondenceAttachmentService.class
                .getDeclaredMethod("upload", UUID.class, MultipartFile.class, AttachmentKind.class)
                .isAnnotationPresent(Transactional.class))
        .isFalse();
    assertThat(
            CorrespondenceAttachmentService.class
                .getDeclaredMethod("read", UUID.class, UUID.class)
                .isAnnotationPresent(Transactional.class))
        .isFalse();
    assertThat(
            AdvanceSettlementService.class
                .getDeclaredMethod("uploadReceipt", UUID.class, MultipartFile.class)
                .isAnnotationPresent(Transactional.class))
        .isFalse();
    assertThat(
            AdvanceSettlementService.class
                .getDeclaredMethod("readReceipt", UUID.class, UUID.class)
                .isAnnotationPresent(Transactional.class))
        .isFalse();
  }
}
