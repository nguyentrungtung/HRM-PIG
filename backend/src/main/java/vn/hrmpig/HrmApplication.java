package vn.hrmpig;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** HRM-PIG backend entry point — a Spring Modulith modular monolith (ADR-0002). */
@SpringBootApplication
public class HrmApplication {

  /**
   * Starts the application.
   *
   * @param args command-line arguments
   */
  public static void main(String[] args) {
    SpringApplication.run(HrmApplication.class, args);
  }
}
