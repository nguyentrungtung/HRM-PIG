package vn.hrmpig.notification.internal.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import vn.hrmpig.notification.internal.dto.NotificationResponse;
import vn.hrmpig.notification.internal.dto.ReadAllResponse;
import vn.hrmpig.notification.internal.dto.UnreadCountResponse;
import vn.hrmpig.notification.internal.service.NotificationService;
import vn.hrmpig.notification.internal.service.NotificationSseService;
import vn.hrmpig.shared.PageResponse;

/** In-app notifications for signed-in users (US-16, US-17); contract in docs/api/openapi.yaml. */
@RestController
@RequestMapping("/api/v1")
class NotificationController {

  private final NotificationService service;
  private final NotificationSseService sseService;

  NotificationController(NotificationService service, NotificationSseService sseService) {
    this.service = service;
    this.sseService = sseService;
  }

  @GetMapping("/companies/{companyId}/notifications")
  PageResponse<NotificationResponse> list(
      @PathVariable UUID companyId,
      @RequestParam(defaultValue = "false") boolean unreadOnly,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return service.list(companyId, unreadOnly, page, size);
  }

  @GetMapping("/companies/{companyId}/notifications/unread-count")
  UnreadCountResponse unreadCount(@PathVariable UUID companyId) {
    return service.unreadCount(companyId);
  }

  @GetMapping(
      value = "/companies/{companyId}/notifications/stream",
      produces = MediaType.TEXT_EVENT_STREAM_VALUE)
  SseEmitter stream(
      @PathVariable UUID companyId, HttpServletRequest request, HttpServletResponse response) {
    HttpSession session = request.getSession(false);
    String sessionId = session == null ? null : session.getId();
    SseEmitter emitter = sseService.subscribe(companyId, sessionId);
    response.setHeader("X-Accel-Buffering", "no");
    response.setHeader(HttpHeaders.CACHE_CONTROL, "no-cache, no-transform");
    return emitter;
  }

  @PostMapping("/notifications/{id}/read")
  NotificationResponse markRead(@PathVariable UUID id) {
    return service.markRead(id);
  }

  @PostMapping("/companies/{companyId}/notifications/read-all")
  ReadAllResponse markAllRead(@PathVariable UUID companyId) {
    return service.markAllRead(companyId);
  }
}
