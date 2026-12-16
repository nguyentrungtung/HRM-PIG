import {
  useMutation,
  useQuery,
  useQueryClient,
  type UseMutationResult,
  type UseQueryResult,
} from '@tanstack/react-query';
import { api, ApiError, ensureCsrf, withCsrf } from '../../../shared/api/client';
import type { components } from '../../../shared/api/schema';

export type NotificationItem = components['schemas']['NotificationResponse'];
export type NotificationPage = components['schemas']['NotificationPageResponse'];
export type UnreadCount = components['schemas']['UnreadCountResponse'];
export type ReadAllResult = components['schemas']['ReadAllResponse'];
export type AnnouncementItem = components['schemas']['AnnouncementResponse'];
export type AnnouncementPage = components['schemas']['AnnouncementPageResponse'];
export type AnnouncementDetail = components['schemas']['AnnouncementDetailResponse'];
export type AnnouncementAttachment = components['schemas']['AnnouncementAttachmentResponse'];
export type CreateAnnouncementBody = components['schemas']['CreateAnnouncementRequest'];
export type CompanyUnit = components['schemas']['Unit'];
type Problem = components['schemas']['Problem'];

export const MAX_ANNOUNCEMENT_FILES = 5;
export const MAX_ANNOUNCEMENT_BYTES = 20 * 1024 * 1024;

function fail(res: Response, err: Problem | undefined): never {
  const { code, ...props } = err ?? {};
  throw new ApiError(res.status, code, props);
}

const ERR_KEYS: Partial<Record<string, string>> = {
  NTF_INVALID_TARGET_UNIT: 'notification.errors.invalidTargetUnit',
  NTF_TOO_MANY_ATTACHMENTS: 'notification.errors.tooManyAttachments',
  NTF_EMPTY_CONTENT: 'notification.errors.emptyContent',
  NTF_ATTACHMENT_NOT_FOUND: 'notification.errors.attachmentNotFound',
  NTF_FILE_TOO_LARGE: 'notification.errors.fileTooLarge',
  NTF_INVALID_ATTACHMENT: 'notification.errors.invalidAttachment',
  DOC_EMPTY_FILE: 'notification.errors.emptyFile',
  DOC_FILE_TOO_LARGE: 'notification.errors.fileTooLarge',
  DOC_UNSUPPORTED_TYPE: 'notification.errors.unsupportedFile',
  DOC_VIRUS_DETECTED: 'notification.errors.virusDetected',
  DOC_VIRUS_SCAN_UNAVAILABLE: 'notification.errors.virusScanUnavailable',
  COMMON_FORBIDDEN: 'notification.errors.forbidden',
};

export function notificationErrorKey(err: Error): string {
  const mapped = err instanceof ApiError && err.code ? ERR_KEYS[err.code] : undefined;
  return mapped ?? 'notification.errors.failed';
}

export function useUnreadCount(companyId: string | undefined): UseQueryResult<UnreadCount> {
  return useQuery({
    queryKey: ['notifications', 'unread-count', companyId],
    enabled: companyId !== undefined,
    refetchInterval: 60_000,
    retry: false,
    queryFn: async () => {
      const { data, error, response } = await api.GET(
        '/companies/{companyId}/notifications/unread-count',
        {
          params: { path: { companyId: companyId ?? '' } },
        },
      );
      return data ?? fail(response, error);
    },
  });
}

export function useNotifications(
  companyId: string | undefined,
  unreadOnly = false,
  page = 0,
  size = 20,
): UseQueryResult<NotificationPage> {
  return useQuery({
    queryKey: ['notifications', 'list', companyId, unreadOnly, page, size],
    enabled: companyId !== undefined,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/companies/{companyId}/notifications', {
        params: { path: { companyId: companyId ?? '' }, query: { unreadOnly, page, size } },
      });
      return data ?? fail(response, error);
    },
  });
}

export function useMarkNotificationRead(
  companyId: string | undefined,
): UseMutationResult<NotificationItem, Error, string> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (id) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST('/notifications/{id}/read', {
        params: { path: { id } },
      });
      return data ?? fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: ['notifications'] }),
    onSettled: () =>
      qc.invalidateQueries({ queryKey: ['notifications', 'unread-count', companyId] }),
  });
}

export function useMarkAllNotificationsRead(
  companyId: string | undefined,
): UseMutationResult<ReadAllResult, Error, void> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async () => {
      await ensureCsrf();
      const { data, error, response } = await api.POST(
        '/companies/{companyId}/notifications/read-all',
        {
          params: { path: { companyId: companyId ?? '' } },
        },
      );
      return data ?? fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: ['notifications'] }),
  });
}

export function useAnnouncements(
  companyId: string | undefined,
  page = 0,
  size = 20,
): UseQueryResult<AnnouncementPage> {
  return useQuery({
    queryKey: ['announcements', 'list', companyId, page, size],
    enabled: companyId !== undefined,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/companies/{companyId}/announcements', {
        params: { path: { companyId: companyId ?? '' }, query: { page, size } },
      });
      return data ?? fail(response, error);
    },
  });
}

export function useAnnouncement(id: string | undefined): UseQueryResult<AnnouncementDetail> {
  const qc = useQueryClient();
  return useQuery({
    queryKey: ['announcements', 'one', id],
    enabled: id !== undefined,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/announcements/{id}', {
        params: { path: { id: id ?? '' } },
      });
      if (data) {
        void qc.invalidateQueries({ queryKey: ['notifications'] });
        void qc.invalidateQueries({ queryKey: ['announcements', 'list'] });
        return data;
      }
      fail(response, error);
    },
  });
}

export function usePublishAnnouncement(
  companyId: string | undefined,
): UseMutationResult<AnnouncementDetail, Error, CreateAnnouncementBody> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (body) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST('/companies/{companyId}/announcements', {
        params: { path: { companyId: companyId ?? '' } },
        body,
      });
      return data ?? fail(response, error);
    },
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['announcements'] });
      return qc.invalidateQueries({ queryKey: ['notifications'] });
    },
  });
}

export function useUploadAnnouncementAttachment(
  companyId: string | undefined,
): UseMutationResult<AnnouncementAttachment, Error, File> {
  return useMutation({
    mutationFn: async (file) => {
      await ensureCsrf();
      const form = new FormData();
      form.append('file', file);
      const url = `${window.location.origin}/api/v1/companies/${encodeURIComponent(companyId ?? '')}/announcements/attachments`;
      const req = withCsrf(
        new Request(url, { method: 'POST', credentials: 'include', body: form }),
        document.cookie,
      );
      const res = await globalThis.fetch(req);
      if (!res.ok) fail(res, (await res.json().catch(() => undefined)) as Problem | undefined);
      return (await res.json()) as AnnouncementAttachment;
    },
  });
}

export function useCompanyUnits(
  companyId: string | undefined,
  enabled = true,
): UseQueryResult<CompanyUnit[]> {
  return useQuery({
    queryKey: ['notification', 'units', companyId],
    enabled: companyId !== undefined && enabled,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/companies/{companyId}/units', {
        params: { path: { companyId: companyId ?? '' } },
      });
      return data ?? fail(response, error);
    },
  });
}
