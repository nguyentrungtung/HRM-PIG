package vn.hrmpig.document.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.support.RecordingTransactionManager;

class FileUploadPipelineTest {

  private static final byte[] PDF = "%PDF-1.4\nhello".getBytes();

  private FileValidator validator;
  private VirusScannerPort scanner;
  private FileStoragePort storage;
  private RecordingTransactionManager txManager;
  private FileUploadPipeline pipeline;

  @BeforeEach
  void setUp() {
    validator = FileValidator.ofLimit(1024 * 1024);
    scanner = mock(VirusScannerPort.class);
    storage = mock(FileStoragePort.class);
    when(storage.defaultBucket()).thenReturn("employee-docs");
    txManager = new RecordingTransactionManager();
    pipeline =
        new FileUploadPipeline(validator, scanner, storage, new TransactionTemplate(txManager));
  }

  @Test
  void scansAndStoresBeforeOpeningTransaction() {
    List<String> order = new ArrayList<>();
    doAnswer(
            inv -> {
              assertThat(txManager.isActive()).isFalse();
              order.add("scan");
              return null;
            })
        .when(scanner)
        .scan(eq("contract.pdf"), any());
    doAnswer(
            inv -> {
              assertThat(txManager.isActive()).isFalse();
              order.add("put");
              return null;
            })
        .when(storage)
        .put(
            eq("employee-docs"),
            eq("company/key-1"),
            eq("application/pdf"),
            any(),
            eq((long) PDF.length));

    String result =
        pipeline.execute(
            "contract.pdf",
            UploadSource.of(PDF),
            "company/key-1",
            uploaded -> {
              assertThat(txManager.isActive()).isTrue();
              assertThat(uploaded.bucket()).isEqualTo("employee-docs");
              assertThat(uploaded.key()).isEqualTo("company/key-1");
              assertThat(uploaded.safeFilename()).isEqualTo("contract.pdf");
              assertThat(uploaded.contentType()).isEqualTo("application/pdf");
              assertThat(uploaded.sizeBytes()).isEqualTo(PDF.length);
              order.add("persist");
              return "saved-id";
            });

    assertThat(result).isEqualTo("saved-id");
    assertThat(order).containsExactly("scan", "put", "persist");
    assertThat(txManager.events()).containsExactly("begin-rw", "commit");
    verify(storage, never()).delete(any(), any());
  }

  @Test
  void deletesStoredObjectWhenPersistFails() {
    DataIntegrityViolationException dbFailure = new DataIntegrityViolationException("constraint");
    doThrow(new RuntimeException("s3 cleanup failed"))
        .when(storage)
        .delete("employee-docs", "company/key-2");

    assertThatThrownBy(() ->
            pipeline.execute(
                "contract.pdf",
                UploadSource.of(PDF),
                "company/key-2",
                uploaded -> {
                  throw dbFailure;
                }))
        .isSameAs(dbFailure)
        .satisfies(ex -> assertThat(ex.getSuppressed()).hasSize(1));

    verify(storage).delete("employee-docs", "company/key-2");
    assertThat(txManager.events()).containsExactly("begin-rw", "rollback");
  }

  @Test
  void stopsBeforeScanWhenExtraValidationRejects() {
    assertThatThrownBy(() ->
            pipeline.execute(
                "contract.pdf",
                UploadSource.of(PDF),
                validated -> {
                  throw new BusinessException(
                      DocumentErrorCode.DOC_UNSUPPORTED_TYPE, "Not allowed");
                },
                "company/key-3",
                uploaded -> "never"))
        .isInstanceOf(BusinessException.class);

    verify(scanner, never()).scan(any(), any());
    verify(storage, never()).put(any(), any(), any(), any(), anyLong());
    assertThat(txManager.events()).isEmpty();
  }
}
