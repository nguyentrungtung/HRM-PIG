package vn.hrmpig;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.fields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Executable rules of ADR-0010 (layers + Facade), ADR-0011 (Redis only in shared), ADR-0013 (crypto
 * only in shared/identity).
 */
@AnalyzeClasses(packages = "vn.hrmpig", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

  @ArchTest
  static final ArchRule controllersAreNotUsedByOtherCode =
      noClasses()
          .that()
          .resideOutsideOfPackage("..internal.controller..")
          .should()
          .dependOnClassesThat()
          .resideInAPackage("..internal.controller..")
          .because("ADR-0010: controller is the top layer")
          .allowEmptyShould(true);

  @ArchTest
  static final ArchRule servicesAreUsedOnlyByControllersAndServices =
      classes()
          .that()
          .resideInAPackage("..internal.service..")
          .should()
          .onlyHaveDependentClassesThat()
          .resideInAnyPackage("..internal.controller..", "..internal.service..")
          .because("ADR-0010: controller -> service -> repository")
          .allowEmptyShould(true);

  @ArchTest
  static final ArchRule repositoriesAreUsedOnlyByServices =
      classes()
          .that()
          .resideInAPackage("..internal.repository..")
          .should()
          .onlyHaveDependentClassesThat()
          .resideInAnyPackage("..internal.service..", "..internal.repository..")
          .because("ADR-0010: only services use repositories")
          .allowEmptyShould(true);

  @ArchTest
  static final ArchRule controllersDoNotTouchEntitiesOrRepositories =
      noClasses()
          .that()
          .resideInAPackage("..internal.controller..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage("..internal.entity..", "..internal.repository..")
          .because("ADR-0010: controllers speak DTOs only")
          .allowEmptyShould(true);

  @ArchTest
  static final ArchRule facadesAreInterfacesAtModuleRoot =
      classes()
          .that()
          .haveSimpleNameEndingWith("Facade")
          .should()
          .beInterfaces()
          .andShould()
          .resideInAPackage("vn.hrmpig.*")
          .because("ADR-0010: XxxFacade is the public interface of a module")
          .allowEmptyShould(true);

  @ArchTest
  static final ArchRule redisOnlyInShared =
      noClasses()
          .that()
          .resideOutsideOfPackages(
              "vn.hrmpig.shared.cache..", "vn.hrmpig.shared.redis..", "vn.hrmpig.identity..")
          .should()
          .dependOnClassesThat()
          .resideInAPackage("org.springframework.data.redis..")
          .because("ADR-0011: Redis is used only through shared/cache and shared/redis");

  @ArchTest
  static final ArchRule cryptoOnlyInSharedCryptoOrIdentity =
      noClasses()
          .that()
          .resideOutsideOfPackages("vn.hrmpig.shared.crypto..", "vn.hrmpig.identity..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage("javax.crypto..", "com.nimbusds..")
          .orShould()
          .dependOnClassesThat()
          .haveFullyQualifiedName("java.security.MessageDigest")
          .because("ADR-0013: one place decides algorithms");

  @ArchTest
  static final ArchRule noFieldInjection =
      fields()
          .should()
          .notBeAnnotatedWith("org.springframework.beans.factory.annotation.Autowired")
          .because("constructor injection only")
          .allowEmptyShould(true);

  @ArchTest
  static final ArchRule noStdStreams =
      noClasses()
          .should()
          .accessField(System.class, "out")
          .orShould()
          .accessField(System.class, "err")
          .because("use SLF4J");
}
