function escapeHtml(text: string): string {
  return text.replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;');
}

/**
 * What the editor or view should load. Formatted text is stored as HTML (TASK-062); text saved
 * before that is plain, so each of its lines becomes an escaped paragraph.
 */
export function toEditorHtml(stored: string | null | undefined): string {
  if (!stored) {
    return '';
  }
  if (stored.trimStart().startsWith('<')) {
    return stored;
  }
  return stored
    .split('\n')
    .map((line) => `<p>${escapeHtml(line)}</p>`)
    .join('');
}
