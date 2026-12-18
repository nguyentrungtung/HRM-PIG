package vn.hrmpig.shared.internal.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Valid;
import jakarta.validation.Validation;
import jakarta.validation.constraints.NotBlank;
import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.context.request.async.AsyncRequestTimeoutException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;

@WebMvcTest(GlobalExceptionHandlerTest.ProbeController.class)
@Import(GlobalExceptionHandlerTest.ProbeController.class)
@WithMockUser
class GlobalExceptionHandlerTest {

  private static final String UUID_REGEX =
      "^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$";

  @Autowired private MockMvc mvc;

  @Test
  void businessExceptionBecomesProblem() throws Exception {
    mvc.perform(get("/probe/business").header(CorrelationIdFilter.HEADER, "abc"))
        .andExpect(status().isNotFound())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.code").value("COMMON_NOT_FOUND"))
        .andExpect(jsonPath("$.correlationId").value("abc"))
        .andExpect(jsonPath("$.trace").doesNotExist())
        .andExpect(jsonPath("$.exception").doesNotExist())
        .andExpect(header().string(CorrelationIdFilter.HEADER, "abc"));
  }

  @Test
  void validationErrorListsFields() throws Exception {
    mvc.perform(
            post("/probe/validate")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.code").value("COMMON_VALIDATION_FAILED"))
        .andExpect(jsonPath("$.errors[0].field").value("name"))
        .andExpect(jsonPath("$.errors[0].message").isNotEmpty());
  }

  @Test
  void unexpectedErrorHidesDetails() throws Exception {
    mvc.perform(get("/probe/boom"))
        .andExpect(status().isInternalServerError())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.code").value("COMMON_INTERNAL_ERROR"))
        .andExpect(jsonPath("$.detail", not(containsString("secret"))))
        .andExpect(jsonPath("$.correlationId").isNotEmpty());
  }

  @Test
  void generatesCorrelationIdWhenMissing() throws Exception {
    MvcResult result =
        mvc.perform(get("/probe/business")).andExpect(status().isNotFound()).andReturn();
    String bodyId =
        JsonPath.read(result.getResponse().getContentAsString(), "$.correlationId").toString();
    assertThat(bodyId).matches(UUID_REGEX);
    assertThat(result.getResponse().getHeader(CorrelationIdFilter.HEADER)).isEqualTo(bodyId);
  }

  @Test
  void mapsSecurityAndPersistenceExceptions() throws Exception {
    mvc.perform(get("/probe/denied"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("COMMON_FORBIDDEN"))
        .andExpect(jsonPath("$.correlationId").isNotEmpty());
    mvc.perform(get("/probe/stale"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("COMMON_CONFLICT"));
    mvc.perform(get("/probe/duplicate"))
        .andExpect(status().isConflict())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.code").value("COMMON_CONFLICT"))
        .andExpect(content().string(not(containsString("uq_secret"))));
    mvc.perform(get("/probe/constraint"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_VALIDATION_FAILED"))
        .andExpect(jsonPath("$.errors[0].field").value("name"));
  }

  @Test
  void ignoresCommittedSseAsyncExceptionsCleanly() {
    GlobalExceptionHandler handler = new GlobalExceptionHandler();

    MockHttpServletRequest sseRequest = new MockHttpServletRequest("GET", "/stream");
    sseRequest.addHeader(HttpHeaders.ACCEPT, MediaType.TEXT_EVENT_STREAM_VALUE);
    MockHttpServletResponse sseResponse = new MockHttpServletResponse();
    sseResponse.setContentType(MediaType.TEXT_EVENT_STREAM_VALUE);
    ServletWebRequest sseWebRequest = new ServletWebRequest(sseRequest, sseResponse);

    assertThat(
            handler.handleAsyncRequestTimeoutException(
                new AsyncRequestTimeoutException(),
                new HttpHeaders(),
                HttpStatus.SERVICE_UNAVAILABLE,
                sseWebRequest))
        .isNull();
    assertThat(
            handler.handleAsyncRequestNotUsableException(
                new AsyncRequestNotUsableException("broken pipe", new IOException("Broken pipe")),
                sseWebRequest))
        .isNull();

    MockHttpServletRequest committedRequest = new MockHttpServletRequest("GET", "/stream");
    MockHttpServletResponse committedResponse = new MockHttpServletResponse();
    committedResponse.setCommitted(true);
    ServletWebRequest committedWebRequest =
        new ServletWebRequest(committedRequest, committedResponse);

    assertThat(handler.handleUnexpected(new IOException("ClientAbort"), committedWebRequest))
        .isNull();

    // Uncommitted response with Accept: text/event-stream must still return 500 problem+json
    MockHttpServletRequest preStreamRequest = new MockHttpServletRequest("GET", "/stream");
    preStreamRequest.addHeader(HttpHeaders.ACCEPT, MediaType.TEXT_EVENT_STREAM_VALUE);
    MockHttpServletResponse preStreamResponse = new MockHttpServletResponse();
    ServletWebRequest preStreamWebRequest =
        new ServletWebRequest(preStreamRequest, preStreamResponse);
    var problemResponse =
        handler.handleUnexpected(new IllegalStateException("db down"), preStreamWebRequest);
    assertThat(problemResponse).isNotNull();
    assertThat(problemResponse.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
    assertThat(problemResponse.getHeaders().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
    assertThat(problemResponse.getBody()).isNotNull();
    assertThat(problemResponse.getBody().getProperties())
        .containsEntry("code", "COMMON_INTERNAL_ERROR");
  }

  @Test
  void maxUploadSizeUses200MbLimit() throws Exception {
    mvc.perform(get("/probe/too-large"))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.code").value("DOC_FILE_TOO_LARGE"))
        .andExpect(jsonPath("$.detail", containsString("200 MB")))
        .andExpect(jsonPath("$.detail", not(containsString("20 MB"))))
        .andExpect(jsonPath("$.correlationId").isNotEmpty());
  }

  @RestController
  static class ProbeController {

    @GetMapping("/probe/denied")
    void denied() {
      throw new AccessDeniedException("no");
    }

    @GetMapping("/probe/stale")
    void stale() {
      throw new ObjectOptimisticLockingFailureException(Object.class, "id");
    }

    @GetMapping("/probe/duplicate")
    void duplicate() {
      throw new DataIntegrityViolationException("violates unique constraint \"uq_secret\"");
    }

    @GetMapping("/probe/constraint")
    void constraint() {
      try (var factory = Validation.buildDefaultValidatorFactory()) {
        throw new ConstraintViolationException(factory.getValidator().validate(new NameBody("")));
      }
    }

    @GetMapping("/probe/business")
    void business() {
      throw new BusinessException(CommonErrorCode.NOT_FOUND);
    }

    @PostMapping("/probe/validate")
    void validate(@Valid @RequestBody NameBody body) {
      // validation happens before the body runs
    }

    @GetMapping("/probe/boom")
    void boom() {
      throw new IllegalStateException("secret");
    }

    @GetMapping("/probe/too-large")
    void tooLarge() {
      throw new MaxUploadSizeExceededException(200L * 1024 * 1024);
    }

    record NameBody(@NotBlank String name) {}
  }
}
