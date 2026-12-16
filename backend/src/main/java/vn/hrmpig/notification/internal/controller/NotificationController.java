package vn.hrmpig.notification.internal.controller;

import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.notification.internal.dto.NotificationResponse;
import vn.hrmpig.notification.internal.dto.ReadAllResponse;
import vn.hrmpig.notification.internal.dto.UnreadCountResponse;
import vn.hrmpig.notification.internal.service.NotificationService;
import vn.hrmpig.shared.PageResponse;

/** In-app notifications for signed-in users (US-16, US-17); contract in docs/api/openapi.yaml. */
@RestController
@RequestMapping("/api/v1")
class NotificationController {

  private final NotificationService service;

  NotificationController(NotificationService service) {
    this.service = service;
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

  @PostMapping("/notifications/{id}/read")
  NotificationResponse markRead(@PathVariable UUID id) {
    return service.markRead(id);
  }

  @PostMapping("/companies/{companyId}/notifications/read-all")
  ReadAllResponse markAllRead(@PathVariable UUID companyId) {
    return service.markAllRead(companyId);
  }
}
