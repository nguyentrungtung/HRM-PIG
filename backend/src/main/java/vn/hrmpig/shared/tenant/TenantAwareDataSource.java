package vn.hrmpig.shared.tenant;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.springframework.jdbc.datasource.DelegatingDataSource;

/**
 * Second layer of ADR-0003: every connection handed out carries the caller's context in {@code
 * app.group_id}, {@code app.company_ids} and {@code app.all_companies}, which the row-level
 * security policies read. Values are always overwritten, so a pooled connection never keeps an old
 * context.
 */
public class TenantAwareDataSource extends DelegatingDataSource {

  private static final String SET_CONTEXT =
      "select set_config('app.group_id', ?, false), set_config('app.company_ids', ?, false),"
          + " set_config('app.all_companies', ?, false)";

  private final CurrentTenant currentTenant;

  /** Wraps {@code target}; {@code currentTenant} is read on every checkout. */
  public TenantAwareDataSource(DataSource target, CurrentTenant currentTenant) {
    super(target);
    this.currentTenant = currentTenant;
  }

  @Override
  public Connection getConnection() throws SQLException {
    return withContext(obtainTargetDataSource().getConnection());
  }

  @Override
  public Connection getConnection(String username, String password) throws SQLException {
    return withContext(obtainTargetDataSource().getConnection(username, password));
  }

  private Connection withContext(Connection connection) throws SQLException {
    TenantContext context = currentTenant.get();
    try (PreparedStatement statement = connection.prepareStatement(SET_CONTEXT)) {
      statement.setString(1, context.groupId() == null ? "" : context.groupId().toString());
      statement.setString(2, context.companyIdsCsv());
      statement.setString(3, Boolean.toString(context.allCompanies()));
      statement.execute();
    } catch (SQLException | RuntimeException ex) {
      connection.close();
      throw ex;
    }
    return connection;
  }
}
