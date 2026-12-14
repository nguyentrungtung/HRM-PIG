import { Input } from 'antd';
import { lazy, Suspense, type ReactElement } from 'react';
import type { RichTextEditorProps } from './richText/RichTextEditor';

const Editor = lazy(async () => {
  const mod = await import('./richText/RichTextEditor');
  return { default: mod.RichTextEditor };
});

/**
 * Formatted text input for long descriptions and notes (TASK-062). The editor code is loaded only
 * on pages that use it; until then a disabled text area holds its place.
 */
export function RichTextInput(props: RichTextEditorProps): ReactElement {
  return (
    <Suspense fallback={<Input.TextArea rows={4} disabled value={props.value} />}>
      <Editor {...props} />
    </Suspense>
  );
}
