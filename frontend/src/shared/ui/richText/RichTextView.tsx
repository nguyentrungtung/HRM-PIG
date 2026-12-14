import { EditorContent, useEditor } from '@tiptap/react';
import { useEffect, type ReactElement } from 'react';
import { richTextExtensions } from './extensions';
import { toEditorHtml } from './toEditorHtml';

interface RichTextViewProps {
  html: string | null | undefined;
}

/**
 * Shows stored formatted text (TASK-062 AC5, AC6). The HTML goes through the editor's schema in
 * read-only mode, so only the allowed formatting is rendered — scripts, event handlers and unsafe
 * links never reach the page, and no `dangerouslySetInnerHTML` is used.
 */
export function RichTextView({ html }: RichTextViewProps): ReactElement {
  const editor = useEditor({
    extensions: richTextExtensions(),
    content: toEditorHtml(html),
    editable: false,
  });
  useEffect(() => {
    editor.commands.setContent(toEditorHtml(html), { emitUpdate: false });
  }, [editor, html]);
  return (
    <div className="rich-text">
      <EditorContent editor={editor} />
    </div>
  );
}
