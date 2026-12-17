import { useQueryClient, type QueryClient } from '@tanstack/react-query';
import { useEffect, useState } from 'react';
import { api } from '../../../shared/api/client';
import type { components } from '../../../shared/api/schema';

export type NotificationStreamEvent = components['schemas']['NotificationStreamEvent'];

const BASE_RECONNECT_MS = 2_000;
const MAX_RECONNECT_MS = 30_000;
const ANNOUNCEMENT_JITTER_MS = 500;

function streamUrl(companyId: string): string {
  return `${window.location.origin}/api/v1/companies/${encodeURIComponent(companyId)}/notifications/stream`;
}

function parseStreamEvent(raw: string): NotificationStreamEvent | null {
  try {
    const parsed: unknown = JSON.parse(raw);
    if (typeof parsed !== 'object' || parsed === null) return null;
    const candidate = parsed as Partial<NotificationStreamEvent>;
    if (candidate.reason !== 'CREATED' && candidate.reason !== 'READ') return null;
    return candidate as NotificationStreamEvent;
  } catch {
    return null;
  }
}

function invalidateCompanyNotifications(qc: QueryClient, companyId: string): void {
  void qc.invalidateQueries({ queryKey: ['notifications', 'unread-count', companyId] });
  void qc.invalidateQueries({ queryKey: ['notifications', 'list', companyId] });
}

function reconnectDelay(attempt: number): number {
  return Math.min(MAX_RECONNECT_MS, BASE_RECONNECT_MS * 2 ** Math.min(attempt, 4));
}

async function probeAuth(companyId: string): Promise<boolean> {
  try {
    const { response } = await api.GET('/companies/{companyId}/notifications/unread-count', {
      params: { path: { companyId } },
    });
    return response.status !== 401 && response.status !== 403 && response.status !== 404;
  } catch {
    return true;
  }
}

class NotificationStreamSession {
  private disposed = false;
  private source: EventSource | null = null;
  private reconnectTimer: number | null = null;
  private jitterTimer: number | null = null;
  private attempt = 0;

  constructor(
    private readonly companyId: string,
    private readonly qc: QueryClient,
    private readonly onStatusChange: (connected: boolean) => void,
  ) {}

  start(): void {
    window.addEventListener('online', this.handleOnline);
    this.connect();
  }

  stop(): void {
    this.disposed = true;
    window.removeEventListener('online', this.handleOnline);
    this.clearTimers();
    this.closeSource();
  }

  private readonly handleOnline = (): void => {
    if (this.disposed || this.source !== null) return;
    if (this.reconnectTimer !== null) {
      window.clearTimeout(this.reconnectTimer);
      this.reconnectTimer = null;
    }
    this.attempt = 0;
    this.connect();
  };

  private connect(): void {
    if (this.disposed || this.source !== null) return;
    const next = new EventSource(streamUrl(this.companyId), { withCredentials: true });
    this.source = next;
    next.addEventListener('connected', () => {
      if (this.disposed || this.source !== next) return;
      this.attempt = 0;
      this.onStatusChange(true);
      invalidateCompanyNotifications(this.qc, this.companyId);
    });
    next.addEventListener('notification', (event) => {
      if (this.disposed || this.source !== next) return;
      const data =
        event instanceof MessageEvent && typeof event.data === 'string' ? event.data : '';
      this.handleNotification(data);
    });
    next.onerror = () => {
      if (this.disposed || this.source !== next) return;
      this.handleError();
    };
  }

  private handleNotification(raw: string): void {
    const parsed = parseStreamEvent(raw);
    if (parsed?.kind === 'ANNOUNCEMENT') {
      if (this.jitterTimer !== null) window.clearTimeout(this.jitterTimer);
      const delay = Math.floor(Math.random() * ANNOUNCEMENT_JITTER_MS);
      this.jitterTimer = window.setTimeout(() => {
        this.jitterTimer = null;
        invalidateCompanyNotifications(this.qc, this.companyId);
      }, delay);
      return;
    }
    invalidateCompanyNotifications(this.qc, this.companyId);
  }

  private handleError(): void {
    this.closeSource();
    this.onStatusChange(false);
    void probeAuth(this.companyId).then((shouldRetry) => {
      if (!this.disposed && shouldRetry) this.scheduleReconnect();
    });
  }

  private scheduleReconnect(): void {
    if (this.disposed || this.reconnectTimer !== null) return;
    const delay = reconnectDelay(this.attempt);
    this.attempt += 1;
    this.reconnectTimer = window.setTimeout(() => {
      this.reconnectTimer = null;
      this.connect();
    }, delay);
  }

  private clearTimers(): void {
    if (this.reconnectTimer !== null) {
      window.clearTimeout(this.reconnectTimer);
      this.reconnectTimer = null;
    }
    if (this.jitterTimer !== null) {
      window.clearTimeout(this.jitterTimer);
      this.jitterTimer = null;
    }
  }

  private closeSource(): void {
    if (this.source !== null) {
      this.source.close();
      this.source = null;
    }
  }
}

/**
 * Keeps a live Server-Sent Events stream open for `companyId` (ADR-0024).
 * Returns `true` while connected (allowing callers to pause 60s HTTP polling) and `false` when
 * disconnected (enabling automatic fallback polling). Resyncs immediately upon reconnect and stops
 * retrying when an auth probe receives 401.
 */
export function useNotificationStream(companyId: string | undefined): boolean {
  const qc = useQueryClient();
  const [connectedCompanyId, setConnectedCompanyId] = useState<string | null>(null);

  useEffect(() => {
    if (!companyId || typeof EventSource === 'undefined') return undefined;
    const session = new NotificationStreamSession(companyId, qc, (isConnected) => {
      setConnectedCompanyId(isConnected ? companyId : null);
    });
    session.start();
    return () => {
      session.stop();
    };
  }, [companyId, qc]);

  return companyId !== undefined && connectedCompanyId === companyId;
}
