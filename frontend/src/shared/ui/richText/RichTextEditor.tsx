import { EditorContent, useEditor, useEditorState, type Editor } from '@tiptap/react';
import { useEffect, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { richTextExtensions } from './extensions';
import { Toolbar } from './Toolbar';
import { toEditorHtml } from './toEditorHtml';

export interface RichTextEditorProps {
  /** Set by antd `Form.Item`: the label's `for` and error links point at the editable area. */
  id?: string;
  value?: string;
  onChange?: (html: string | undefined) => void;
  /** Most visible characters; shown as a counter (the form's `richTextMax` rule enforces it). */
  max: number;
  placeholder?: string;
  disabled?: boolean;
  /** Accessible name when the editor has no visible label. */
  ariaLabel?: string;
  'aria-describedby'?: string;
  'aria-invalid'?: boolean;
}

/** What the form receives: the HTML, or nothing when the editor is empty. */
function htmlOf(editor: Editor): string | undefined {
  return editor.isEmpty ? undefined : editor.getHTML();
}

/** Loads a value set from outside (form reset, record loaded) without echoing it back. */
function useExternalValue(editor: Editor, value: string | undefined): void {
  useEffect(() => {
    if (editor.isDestroyed) {
      return;
    }
    if ((value === '' ? undefined : value) !== htmlOf(editor)) {
      editor.commands.setContent(toEditorHtml(value), { emitUpdate: false });
    }
  }, [editor, value]);
}

/**
 * Formatted text input for long descriptions and notes (TASK-062, TipTap): bold, italic,
 * underline, lists and links. Works as an antd form control (`value` / `onChange` with HTML).
 */
export function RichTextEditor({
  id,
  value,
  onChange,
  max,
  placeholder,
  disabled = false,
  ariaLabel,
  ...aria
}: RichTextEditorProps): ReactElement {
  const { t } = useTranslation();
  const editor = useEditor({
    extensions: richTextExtensions(placeholder),
    content: toEditorHtml(value),
    editable: !disabled,
    editorProps: {
      attributes: {
        ...(id ? { id } : {}),
        role: 'textbox',
        'aria-multiline': 'true',
        ...(ariaLabel ? { 'aria-label': ariaLabel } : {}),
        ...(aria['aria-describedby'] ? { 'aria-describedby': aria['aria-describedby'] } : {}),
        ...(aria['aria-invalid'] ? { 'aria-invalid': 'true' } : {}),
        class: 'px-3 py-2',
      },
    },
    onUpdate: ({ editor: e }) => onChange?.(htmlOf(e)),
  });
  useExternalValue(editor, value);
  useEffect(() => {
    if (!editor.isDestroyed) {
      editor.setEditable(!disabled, false);
    }
  }, [editor, disabled]);
  const count = useEditorState({
    editor,
    selector: ({ editor: e }) => (e.isDestroyed ? 0 : e.getText().length),
  });
  return (
    <div className="rich-text rounded-md border border-border bg-surface">
      <Toolbar editor={editor} disabled={disabled} />
      <EditorContent editor={editor} />
      <div
        className={`px-3 pb-1 text-right text-xs ${count > max ? 'text-danger' : 'text-text-muted'}`}
      >
        {t('common.richText.count', { count, max })}
      </div>
    </div>
  );
}
