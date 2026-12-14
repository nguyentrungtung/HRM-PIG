import { lazy, Suspense, type ReactElement } from 'react';

const View = lazy(async () => {
  const mod = await import('./richText/RichTextView');
  return { default: mod.RichTextView };
});

interface RichTextDisplayProps {
  html: string | null | undefined;
}

/** Shows stored formatted text safely (TASK-062 AC5, AC6); empty shows nothing. */
export function RichTextDisplay({ html }: RichTextDisplayProps): ReactElement | null {
  if (!html) {
    return null;
  }
  return (
    <Suspense fallback={null}>
      <View html={html} />
    </Suspense>
  );
}
