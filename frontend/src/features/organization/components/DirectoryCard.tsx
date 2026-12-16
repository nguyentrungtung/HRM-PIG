import { CheckOutlined, CopyOutlined, MailOutlined, PhoneOutlined } from '@ant-design/icons';
import { Avatar, Tag } from 'antd';
import { useEffect, useState, type ReactElement, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { IconButton } from '../../../shared/ui/IconButton';
import { useNotify } from '../../../shared/ui/useNotify';
import type { DirectoryEntry } from '../api/useDirectory';

function nameInitials(fullName: string): string {
  const parts = fullName.trim().split(/\s+/).filter(Boolean);
  if (parts.length === 0) return '?';
  const first = parts[0]?.charAt(0) ?? '';
  const last = parts.length > 1 ? (parts.at(-1)?.charAt(0) ?? '') : '';
  return `${first}${last}`.toUpperCase();
}

interface DirectoryCardProps {
  entry: DirectoryEntry;
  highlightedUnitIds?: ReadonlySet<string>;
}

function useCopyContact(): {
  copiedField: 'email' | 'phone' | null;
  copy: (field: 'email' | 'phone', value: string) => Promise<void>;
} {
  const notify = useNotify();
  const [copiedField, setCopiedField] = useState<'email' | 'phone' | null>(null);

  useEffect(() => {
    if (!copiedField) return undefined;
    const timer = window.setTimeout(() => {
      setCopiedField(null);
    }, 1500);
    return () => {
      window.clearTimeout(timer);
    };
  }, [copiedField]);

  const copy = async (field: 'email' | 'phone', value: string): Promise<void> => {
    await navigator.clipboard.writeText(value);
    setCopiedField(field);
    notify.success(
      field === 'email'
        ? 'organization.directory.copiedEmail'
        : 'organization.directory.copiedPhone',
    );
  };

  return { copiedField, copy };
}

/** Public colleague card showing non-sensitive contact details and concurrent posts (US-28). */
export function DirectoryCard({ entry, highlightedUnitIds }: DirectoryCardProps): ReactElement {
  const { t } = useTranslation();
  const { copiedField, copy } = useCopyContact();

  return (
    <article
      aria-label={entry.fullName}
      className="flex flex-col gap-3 rounded-md border border-border bg-surface p-4"
    >
      <div className="flex items-start gap-3">
        <Avatar size={44} className="shrink-0 bg-primary font-semibold text-white">
          {nameInitials(entry.fullName)}
        </Avatar>
        <div className="min-w-0 flex-1">
          <h2 className="truncate text-base font-semibold text-text">{entry.fullName}</h2>
          <p className="truncate text-sm text-text-muted">{entry.jobTitle}</p>
          <div className="mt-1 flex flex-wrap items-center gap-x-2 gap-y-1 text-xs text-text-muted">
            <span className="font-medium text-text">{entry.unitName}</span>
            <span aria-hidden="true">·</span>
            <span>{entry.companyName}</span>
          </div>
        </div>
      </div>

      <ConcurrentTags posts={entry.concurrentPosts} highlightedUnitIds={highlightedUnitIds} />

      <div className="mt-auto flex flex-col gap-1.5 border-t border-border pt-2.5 text-sm">
        <ContactRow
          href={`mailto:${entry.email}`}
          value={entry.email}
          icon={<MailOutlined aria-hidden="true" className="shrink-0" />}
          copied={copiedField === 'email'}
          copyLabel={t('organization.directory.copyEmail', { name: entry.fullName })}
          onCopy={() => {
            void copy('email', entry.email);
          }}
        />
        <ContactRow
          href={`tel:${entry.phone}`}
          value={entry.phone}
          icon={<PhoneOutlined aria-hidden="true" className="shrink-0" />}
          copied={copiedField === 'phone'}
          copyLabel={t('organization.directory.copyPhone', { name: entry.fullName })}
          onCopy={() => {
            void copy('phone', entry.phone);
          }}
        />
      </div>
    </article>
  );
}

function ConcurrentTags({
  posts,
  highlightedUnitIds,
}: {
  posts: DirectoryEntry['concurrentPosts'];
  highlightedUnitIds?: ReadonlySet<string>;
}): ReactElement | null {
  const { t } = useTranslation();
  if (posts.length === 0) return null;
  return (
    <div className="flex flex-wrap gap-1.5">
      {posts.map((post) => (
        <Tag
          key={`${post.unitId}-${post.jobTitle}`}
          color={highlightedUnitIds?.has(post.unitId) ? 'blue' : undefined}
          className="m-0 whitespace-normal"
        >
          {t('organization.directory.concurrentLabel', {
            title: post.jobTitle,
            unit: post.unitName,
          })}
        </Tag>
      ))}
    </div>
  );
}

function ContactRow({
  href,
  value,
  icon,
  copied,
  copyLabel,
  onCopy,
}: {
  href: string;
  value: string;
  icon: ReactNode;
  copied: boolean;
  copyLabel: string;
  onCopy: () => void;
}): ReactElement {
  return (
    <div className="flex items-center justify-between gap-2">
      <a href={href} className="flex min-w-0 items-center gap-2 truncate text-link hover:underline">
        {icon}
        <span className="truncate">{value}</span>
      </a>
      <IconButton
        label={copyLabel}
        icon={copied ? <CheckOutlined /> : <CopyOutlined />}
        onClick={onCopy}
      />
    </div>
  );
}
