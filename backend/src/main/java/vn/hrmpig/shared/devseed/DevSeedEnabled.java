package vn.hrmpig.shared.devseed;

import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.env.Environment;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * When the demo seeding exists at all (TASK-050): {@code app.seed.demo=true} <b>and</b> a dev
 * runtime, recognised by the session cookie without the Secure flag ({@code
 * APP_COOKIE_SECURE=false}, plain http on localhost). Staging and production serve HTTPS with
 * Secure cookies, so a stray {@code APP_SEED_DEMO=true} there (e.g. the dev overlay merged by
 * mistake) is refused, with one error in the log.
 */
public class DevSeedEnabled implements Condition {

  private static final Logger LOG = LoggerFactory.getLogger(DevSeedEnabled.class);
  private static final AtomicBoolean REFUSAL_LOGGED = new AtomicBoolean();

  @Override
  public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
    return enabled(context.getEnvironment());
  }

  /**
   * Whether the demo seeding may run in this environment.
   *
   * @param environment the Spring environment
   * @return true only with the flag on and an insecure (dev) session cookie
   */
  public static boolean enabled(Environment environment) {
    if (!environment.getProperty("app.seed.demo", Boolean.class, false)) {
      return false;
    }
    boolean secureCookie =
        environment.getProperty("server.servlet.session.cookie.secure", Boolean.class, true);
    if (secureCookie && REFUSAL_LOGGED.compareAndSet(false, true)) {
      LOG.error(
          "APP_SEED_DEMO=true ignored: demo data is for dev only and this runtime uses secure"
              + " cookies (APP_COOKIE_SECURE is not false)");
    }
    return !secureCookie;
  }
}
