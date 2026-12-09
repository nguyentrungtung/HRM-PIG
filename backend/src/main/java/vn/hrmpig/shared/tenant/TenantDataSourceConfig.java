package vn.hrmpig.shared.tenant;

import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wraps the application data source in {@link TenantAwareDataSource} (ADR-0003). */
@Configuration(proxyBeanMethods = false)
class TenantDataSourceConfig {

  @Bean
  static BeanPostProcessor tenantAwareDataSourcePostProcessor(
      ObjectProvider<CurrentTenant> currentTenant) {
    return new BeanPostProcessor() {
      @Override
      public Object postProcessAfterInitialization(Object bean, String beanName) {
        if (bean instanceof DataSource dataSource && !(bean instanceof TenantAwareDataSource)) {
          return new TenantAwareDataSource(dataSource, currentTenant.getObject());
        }
        return bean;
      }
    };
  }
}
