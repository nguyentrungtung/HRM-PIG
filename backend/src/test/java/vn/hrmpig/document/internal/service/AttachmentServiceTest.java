package vn.hrmpig.document.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.document.AttachmentFacade;
import vn.hrmpig.document.internal.entity.DocumentAttachment;
import vn.hrmpig.document.internal.repository.DocumentAttachmentRepository;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.CurrentAccess;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.support.RecordingTransactionManager;

class AttachmentServiceTest {

  private static final byte[] PDF = "%PDF-1.4\nbody".getBytes();

  private DocumentAttachmentRepository attachments;
  private VirusScannerPort scanner;
  private FileStoragePort storage;
  private OrganizationFacade orgs;
  private CurrentAccess access;
  private RecordingTransactionManager txManager;
  private AttachmentService service;

  @BeforeEach
  void setUp() {
    attachments = mock(DocumentAttachmentRepository.class);
    scanner = mock(VirusScannerPort.class);
    storage = mock(FileStoragePort.class);
    orgs = mock(OrganizationFacade.class);
    access = mock(CurrentAccess.class);
    txManager = new RecordingTransactionManager();
    when(storage.defaultBucket()).thenReturn("employee-docs");
    when(orgs.groupId()).thenReturn(UUID.randomUUID());
    CallerAccess caller = mock(CallerAccess.class);
    when(caller.accountId()).thenReturn(UUID.randomUUID());
    when(access.get()).thenReturn(Optional.of(caller));

    FileUploadPipeline pipeline =
        new FileUploadPipeline(
            FileValidator.ofLimit(20 * 1024 * 1024),
            scanner,
            storage,
            new TransactionTemplate(txManager));
    service =
        new AttachmentService(
            attachments,
            pipeline,
            storage,
            orgs,
            access,
            txManager,
            Clock.fixed(Instant.parse("2026-12-18T00:00:00Z"), ZoneOffset.UTC));
  }

  @Test
  void runsStorageIoOutsideDbTransactions() throws Exception {
    assertThat(
            AttachmentService.class
                .getDeclaredMethod(
                    "store",
                    UUID.class,
                    String.class,
                    String.class,
                    byte[].class,
                    Set.class,
                    int.class)
                .isAnnotationPresent(Transactional.class))
        .isFalse();
    assertThat(
            AttachmentService.class
                .getDeclaredMethod("read", UUID.class)
                .isAnnotationPresent(Transactional.class))
        .isFalse();
    assertThat(
            AttachmentService.class
                .getDeclaredMethod("delete", UUID.class)
                .isAnnotationPresent(Transactional.class))
        .isFalse();

    UUID companyId = UUID.randomUUID();
    doAnswer(
            inv -> {
              assertThat(txManager.isActive()).isFalse();
              return null;
            })
        .when(scanner)
        .scan(anyString(), any());
    doAnswer(
            inv -> {
              assertThat(txManager.isActive()).isFalse();
              return null;
            })
        .when(storage)
        .put(anyString(), anyString(), anyString(), any(), anyLong());
    when(attachments.save(any(DocumentAttachment.class)))
        .thenAnswer(inv -> {
          assertThat(txManager.isActive()).isTrue();
          return inv.getArgument(0);
        });

    AttachmentFacade.StoredAttachment stored =
        service.store(
            companyId, "advance", "receipt.pdf", PDF, Set.of("application/pdf"), 1024 * 1024);
    assertThat(stored.originalName()).isEqualTo("receipt.pdf");
    assertThat(txManager.events()).containsExactly("begin-rw", "commit");

    UUID id = UUID.randomUUID();
    DocumentAttachment row =
        new DocumentAttachment(
            UUID.randomUUID(),
            companyId,
            "advance",
            "employee-docs",
            "attachments/k",
            "receipt.pdf",
            "application/pdf",
            PDF.length,
            UUID.randomUUID(),
            Instant.now());
    when(attachments.findById(id)).thenReturn(Optional.of(row));
    when(storage.get("employee-docs", "attachments/k"))
        .thenAnswer(inv -> {
          assertThat(txManager.isActive()).isFalse();
          return PDF;
        });

    Optional<AttachmentFacade.AttachmentContent> read = service.read(id);
    assertThat(read).isPresent();
    assertThat(read.orElseThrow().bytes()).isEqualTo(PDF);

    doAnswer(
            inv -> {
              assertThat(txManager.isActive()).isFalse();
              return null;
            })
        .when(storage)
        .delete("employee-docs", "attachments/k");

    service.delete(id);
    verify(attachments).delete(row);
    verify(attachments).flush();
    verify(storage).delete("employee-docs", "attachments/k");
  }

  @Test
  void deletesOrphanS3ObjectWhenStoreSaveFails() {
    when(attachments.save(any())).thenThrow(new DataIntegrityViolationException("db error"));

    assertThatThrownBy(() ->
            service.store(
                UUID.randomUUID(),
                "advance",
                "receipt.pdf",
                PDF,
                Set.of("application/pdf"),
                1024 * 1024))
        .isInstanceOf(DataIntegrityViolationException.class);

    verify(storage).delete(anyString(), anyString());
  }

  @Test
  void deleteDefersStorageRemovalToAfterCommitWhenOuterTransactionIsActive() {
    UUID id = UUID.randomUUID();
    DocumentAttachment row =
        new DocumentAttachment(
            UUID.randomUUID(),
            UUID.randomUUID(),
            "asset",
            "employee-docs",
            "attachments/outer-tx",
            "photo.png",
            "image/png",
            10L,
            UUID.randomUUID(),
            Instant.now());
    when(attachments.findById(id)).thenReturn(Optional.of(row));

    TransactionSynchronizationManager.initSynchronization();
    try {
      service.delete(id);
      verify(attachments).delete(row);
      verify(storage, never()).delete(anyString(), anyString());
      for (TransactionSynchronization sync :
          TransactionSynchronizationManager.getSynchronizations()) {
        sync.afterCommit();
      }
      verify(storage).delete("employee-docs", "attachments/outer-tx");
    } finally {
      TransactionSynchronizationManager.clearSynchronization();
    }
  }
}
