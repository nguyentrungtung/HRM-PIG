package vn.hrmpig.asset.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.web.multipart.MultipartFile;
import vn.hrmpig.asset.internal.dto.AssetResponse;
import vn.hrmpig.asset.internal.entity.Asset;
import vn.hrmpig.asset.internal.entity.AssetStatus;
import vn.hrmpig.asset.internal.repository.AssetRepository;
import vn.hrmpig.document.AttachmentFacade;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.shared.BusinessException;

/** Unit tests for {@link AssetPhotoService} TX safety and size guard (TASK-094 TC-06, TC-07). */
class AssetPhotoServiceTest {

  private static final UUID GROUP = UUID.randomUUID();
  private static final UUID COMPANY = UUID.randomUUID();
  private static final UUID TYPE = UUID.randomUUID();
  private static final UUID ASSET_ID = UUID.randomUUID();
  private static final UUID ACCOUNT = UUID.randomUUID();
  private static final UUID HOLDER_EMP = UUID.randomUUID();

  private final AssetRepository assets = mock(AssetRepository.class);
  private final AssetGuard guard = mock(AssetGuard.class);
  private final AssetQueryService queries = mock(AssetQueryService.class);
  private final EmployeeFacade employees = mock(EmployeeFacade.class);
  private final AttachmentFacade attachments = mock(AttachmentFacade.class);
  private final AtomicInteger activeTx = new AtomicInteger();
  private final List<Boolean> txReadOnlyFlags = new ArrayList<>();
  private final PlatformTransactionManager txManager = trackingTxManager(activeTx, txReadOnlyFlags);
  private final AssetPhotoService service =
      new AssetPhotoService(assets, guard, queries, employees, attachments, txManager);

  @Test
  void rejectsOversizedOrEmptyPhotoBeforeReadingBytes() throws IOException {
    Asset asset = new Asset(GROUP, COMPANY, TYPE, "LT-0001", null);
    when(queries.find(ASSET_ID)).thenReturn(asset);

    MultipartFile huge = mock(MultipartFile.class);
    when(huge.isEmpty()).thenReturn(false);
    when(huge.getSize()).thenReturn(AssetPhotoService.PHOTO_MAX_BYTES + 1L);
    when(huge.getBytes()).thenThrow(new AssertionError("getBytes must not run for > 5 MB file"));

    assertThatThrownBy(() -> service.uploadPhoto(ASSET_ID, huge))
        .isInstanceOf(BusinessException.class)
        .satisfies(e -> {
          BusinessException be = (BusinessException) e;
          assertThat(be.getErrorCode().status()).isEqualTo(HttpStatus.BAD_REQUEST);
          assertThat(be.getErrorCode().code()).isEqualTo("DOC_FILE_TOO_LARGE");
        });

    MultipartFile empty = mock(MultipartFile.class);
    when(empty.isEmpty()).thenReturn(true);
    when(empty.getBytes()).thenThrow(new AssertionError("getBytes must not run for empty file"));

    assertThatThrownBy(() -> service.uploadPhoto(ASSET_ID, empty))
        .isInstanceOf(BusinessException.class)
        .satisfies(e -> {
          BusinessException be = (BusinessException) e;
          assertThat(be.getErrorCode().status()).isEqualTo(HttpStatus.BAD_REQUEST);
          assertThat(be.getErrorCode().code()).isEqualTo("DOC_EMPTY_FILE");
        });

    assertThatThrownBy(() -> service.uploadPhoto(ASSET_ID, null))
        .isInstanceOf(BusinessException.class)
        .satisfies(e -> {
          BusinessException be = (BusinessException) e;
          assertThat(be.getErrorCode().status()).isEqualTo(HttpStatus.BAD_REQUEST);
          assertThat(be.getErrorCode().code()).isEqualTo("DOC_EMPTY_FILE");
        });

    verify(attachments, never()).store(any(), any(), any(), any(), anySet(), anyInt());
    assertThat(activeTx.get()).isZero();
    assertThat(txReadOnlyFlags).containsOnly(true);
  }

  @Test
  void acceptsExactFiveMegabyteBoundaryPhoto() throws IOException {
    Asset asset = new Asset(GROUP, COMPANY, TYPE, "LT-0001", null);
    when(queries.find(ASSET_ID)).thenReturn(asset);
    when(assets.saveAndFlush(asset)).thenReturn(asset);
    AssetResponse mapped = mock(AssetResponse.class);
    when(queries.toResponse(asset)).thenReturn(mapped);

    byte[] exactLimit = new byte[AssetPhotoService.PHOTO_MAX_BYTES];
    MultipartFile file = mock(MultipartFile.class);
    when(file.isEmpty()).thenReturn(false);
    when(file.getSize()).thenReturn((long) exactLimit.length);
    when(file.getOriginalFilename()).thenReturn("exact-5mb.png");
    when(file.getBytes()).thenReturn(exactLimit);
    UUID storedId = UUID.randomUUID();
    when(attachments.store(
            eq(COMPANY), eq("asset"), eq("exact-5mb.png"), eq(exactLimit), anySet(), anyInt()))
        .thenReturn(
            new AttachmentFacade.StoredAttachment(
                storedId, "exact-5mb.png", "image/png", exactLimit.length));

    assertThat(service.uploadPhoto(ASSET_ID, file)).isSameAs(mapped);
    assertThat(txReadOnlyFlags).containsExactly(true, false);
  }

  @Test
  void runsAttachmentStoreAndOldPhotoDeleteOutsideDbTransaction() throws IOException {
    UUID oldPhoto = UUID.randomUUID();
    Asset asset = new Asset(GROUP, COMPANY, TYPE, "LT-0001", null);
    asset.setPhotoAttachmentId(oldPhoto);
    when(queries.find(ASSET_ID)).thenReturn(asset);
    when(assets.saveAndFlush(asset))
        .thenAnswer(inv -> {
          assertThat(activeTx.get()).as("DB write must run inside writeTx").isEqualTo(1);
          return asset;
        });
    AssetResponse mapped = mock(AssetResponse.class);
    when(queries.toResponse(asset)).thenReturn(mapped);

    byte[] png = new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47};
    MultipartFile file = mock(MultipartFile.class);
    when(file.isEmpty()).thenReturn(false);
    when(file.getSize()).thenReturn((long) png.length);
    when(file.getOriginalFilename()).thenReturn("laptop.png");
    when(file.getBytes()).thenReturn(png);

    UUID newPhoto = UUID.randomUUID();
    when(attachments.store(eq(COMPANY), eq("asset"), eq("laptop.png"), eq(png), anySet(), anyInt()))
        .thenAnswer(inv -> {
          assertThat(activeTx.get()).as("store must run outside DB TX").isZero();
          return new AttachmentFacade.StoredAttachment(newPhoto, "laptop.png", "image/png", 4);
        });
    doAnswer(
            inv -> {
              assertThat(activeTx.get()).as("delete(previous) must run outside DB TX").isZero();
              return null;
            })
        .when(attachments)
        .delete(oldPhoto);

    AssetResponse result = service.uploadPhoto(ASSET_ID, file);

    assertThat(result).isSameAs(mapped);
    assertThat(asset.getPhotoAttachmentId()).isEqualTo(newPhoto);
    verify(attachments).delete(oldPhoto);
    assertThat(activeTx.get()).isZero();
  }

  @Test
  void deletesUploadedOrphanAttachmentWhenWriteTransactionFails() throws IOException {
    UUID newPhoto = UUID.randomUUID();
    Asset asset = new Asset(GROUP, COMPANY, TYPE, "LT-0001", null);
    when(queries.find(ASSET_ID)).thenReturn(asset);
    when(assets.saveAndFlush(asset)).thenThrow(new IllegalStateException("DB failure"));

    MultipartFile file = validFile();
    when(attachments.store(eq(COMPANY), eq("asset"), anyString(), any(), anySet(), anyInt()))
        .thenReturn(new AttachmentFacade.StoredAttachment(newPhoto, "laptop.png", "image/png", 4));
    doAnswer(
            inv -> {
              assertThat(activeTx.get()).as("orphan cleanup must run outside DB TX").isZero();
              return null;
            })
        .when(attachments)
        .delete(newPhoto);

    assertThatThrownBy(() -> service.uploadPhoto(ASSET_ID, file))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("DB failure");

    verify(attachments).delete(newPhoto);
    assertThat(activeTx.get()).isZero();
  }

  @Test
  void succeedsWhenBestEffortDeleteOfPreviousPhotoFailsAfterCommit() throws IOException {
    UUID oldPhoto = UUID.randomUUID();
    Asset asset = new Asset(GROUP, COMPANY, TYPE, "LT-0001", null);
    asset.setPhotoAttachmentId(oldPhoto);
    when(queries.find(ASSET_ID)).thenReturn(asset);
    when(assets.saveAndFlush(asset)).thenReturn(asset);
    AssetResponse mapped = mock(AssetResponse.class);
    when(queries.toResponse(asset)).thenReturn(mapped);

    MultipartFile file = validFile();
    UUID newPhoto = UUID.randomUUID();
    when(attachments.store(eq(COMPANY), eq("asset"), anyString(), any(), anySet(), anyInt()))
        .thenReturn(new AttachmentFacade.StoredAttachment(newPhoto, "laptop.png", "image/png", 4));
    doThrow(new RuntimeException("S3 timeout")).when(attachments).delete(oldPhoto);

    assertThat(service.uploadPhoto(ASSET_ID, file)).isSameAs(mapped);
    verify(attachments).delete(oldPhoto);
  }

  @Test
  void readsPhotoOutsideDbTransactionAndRejectsUnauthorizedBeforeReadingStorage() {
    UUID photoId = UUID.randomUUID();
    Asset asset = new Asset(GROUP, COMPANY, TYPE, "LT-0001", null);
    asset.setPhotoAttachmentId(photoId);
    asset.place(AssetStatus.IN_USE, HOLDER_EMP, null, null, null);
    when(queries.find(ASSET_ID)).thenReturn(asset);

    CallerAccess holderCaller = mock(CallerAccess.class);
    when(holderCaller.accountId()).thenReturn(ACCOUNT);
    when(guard.caller()).thenReturn(holderCaller);
    when(guard.can(COMPANY, Action.VIEW)).thenReturn(false);
    when(employees.profileByAccount(ACCOUNT))
        .thenReturn(
            Optional.of(new EmployeeProfile(HOLDER_EMP, COMPANY, null, "An", ACCOUNT, null, true)));

    AttachmentFacade.AttachmentContent expected =
        new AttachmentFacade.AttachmentContent("laptop.png", "image/png", new byte[] {1, 2});
    when(attachments.read(photoId))
        .thenAnswer(inv -> {
          assertThat(activeTx.get()).as("attachments.read must run outside DB TX").isZero();
          return Optional.of(expected);
        });

    assertThat(service.photo(ASSET_ID)).isEqualTo(expected);

    // Unauthorized caller (not viewer, not holder) rejected before calling AttachmentFacade
    when(employees.profileByAccount(ACCOUNT)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.photo(ASSET_ID)).isInstanceOf(AccessDeniedException.class);
    verify(attachments).read(photoId); // still only called once from authorized call above
    assertThat(activeTx.get()).isZero();
  }

  private static MultipartFile validFile() throws IOException {
    byte[] bytes = new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47};
    MultipartFile file = mock(MultipartFile.class);
    when(file.isEmpty()).thenReturn(false);
    when(file.getSize()).thenReturn((long) bytes.length);
    when(file.getOriginalFilename()).thenReturn("laptop.png");
    when(file.getBytes()).thenReturn(bytes);
    return file;
  }

  private static PlatformTransactionManager trackingTxManager(
      AtomicInteger activeTx, List<Boolean> readOnlyFlags) {
    return new PlatformTransactionManager() {
      @Override
      public TransactionStatus getTransaction(TransactionDefinition definition) {
        activeTx.incrementAndGet();
        readOnlyFlags.add(definition.isReadOnly());
        return new SimpleTransactionStatus();
      }

      @Override
      public void commit(TransactionStatus status) {
        activeTx.decrementAndGet();
      }

      @Override
      public void rollback(TransactionStatus status) {
        activeTx.decrementAndGet();
      }
    };
  }
}
