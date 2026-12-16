-- TASK-069 (US-44, FR-54, BR-36): allow EVENT_REMINDER in ntf_notification.kind.
alter table ntf_notification
    drop constraint if exists ntf_notification_kind_check;

alter table ntf_notification
    add constraint ntf_notification_kind_check check (kind in (
        'REQUEST_ASSIGNED',
        'REQUEST_REMINDER',
        'REQUEST_APPROVED',
        'REQUEST_REJECTED',
        'ANNOUNCEMENT',
        'EVENT_REMINDER'));
