package vn.hrmpig.shared;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

class PageResponseTest {

  @Test
  void mapsSpringPage() {
    var page = new PageImpl<>(List.of("a", "b"), PageRequest.of(1, 2), 5);

    PageResponse<String> response = PageResponse.from(page);

    assertThat(response.content()).containsExactly("a", "b");
    assertThat(response.page()).isEqualTo(1);
    assertThat(response.size()).isEqualTo(2);
    assertThat(response.totalElements()).isEqualTo(5);
    assertThat(response.totalPages()).isEqualTo(3);
  }

  @Test
  void maxPageSizeIsOneHundred() {
    assertThat(PageResponse.MAX_SIZE).isEqualTo(100);
  }
}
