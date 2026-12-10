package vn.hrmpig.organization.internal.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import vn.hrmpig.organization.internal.repository.GroupRepository;

class GroupServiceTest {

  private final GroupRepository repository = mock(GroupRepository.class);
  private final GroupService service =
      new GroupService(repository, new GroupService.GroupProperties("Tập đoàn"));

  @Test
  void firstStartCreatesTheGroupWithAnAtomicInsert() {
    when(repository.findFirstByOrderByCreatedAtAsc()).thenReturn(Optional.empty());

    service.run(null);

    // insert … on conflict do nothing: instances starting together never fail (TASK-049 AC8)
    verify(repository).insertIfAbsent("GROUP", "Tập đoàn");
    verify(repository, never()).save(any());
  }
}
