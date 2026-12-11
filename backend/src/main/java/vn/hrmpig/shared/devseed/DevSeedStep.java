package vn.hrmpig.shared.devseed;

/**
 * One module's part of the demo data of the dev environment (TASK-050). A module seeds only its own
 * data, through its own services, so permission checks, encryption, codes and the audit log apply
 * as for real input; services skip the controllers' {@code @Valid}, so a step checks its requests
 * with {@link DevSeedValidation}. The runner (identity module) calls every step by {@link #order()}
 * in one transaction, as the system administrator, with a group-wide tenant context. Annotate steps
 * with {@link DevSeedOnly}: they exist only in dev with {@code app.seed.demo=true}.
 */
public interface DevSeedStep {

  /**
   * Position of the step: lower runs first (organization 10, identity 20, employee 30).
   *
   * @return the order
   */
  int order();

  /**
   * Seeds this module's demo data.
   *
   * @param context ids that earlier steps created, and where this step adds its own
   */
  void seed(DevSeedContext context);
}
