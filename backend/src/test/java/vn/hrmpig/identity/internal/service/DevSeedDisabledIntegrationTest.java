package vn.hrmpig.identity.internal.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import vn.hrmpig.shared.devseed.DevSeedStep;
import vn.hrmpig.support.IntegrationTestSupport;

/** Without {@code APP_SEED_DEMO=true} nothing of the demo seeding exists (TASK-050 AC4). */
@SpringBootTest
class DevSeedDisabledIntegrationTest extends IntegrationTestSupport {

  @Autowired private ApplicationContext context;

  @Test
  void noSeedWithoutFlag() {
    assertThat(context.getBeanNamesForType(DevSeedRunner.class)).isEmpty();
    assertThat(context.getBeansOfType(DevSeedStep.class)).isEmpty();
  }
}
