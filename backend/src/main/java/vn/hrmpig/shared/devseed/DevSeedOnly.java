package vn.hrmpig.shared.devseed;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.context.annotation.Conditional;

/** A bean of the demo seeding: exists only where {@link DevSeedEnabled} allows it (TASK-050). */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Conditional(DevSeedEnabled.class)
public @interface DevSeedOnly {}
