import {
  BoldOutlined,
  DisconnectOutlined,
  ItalicOutlined,
  LinkOutlined,
  OrderedListOutlined,
  RedoOutlined,
  UnderlineOutlined,
  UndoOutlined,
  UnorderedListOutlined,
} from '@ant-design/icons';
import { useEditorState, type Editor } from '@tiptap/react';
import { Button, Tooltip } from 'antd';
import type { ReactElement, ReactNode } from 'react';
import { useTranslation } from 'react-i18next';

interface ToolProps {
  label: string;
  icon: ReactNode;
  pressed?: boolean;
  disabled?: boolean;
  onRun: () => void;
}

/** One toolbar button; it keeps the caret in the text (mouse down does not take the focus). */
function Tool({ label, icon, pressed, disabled, onRun }: ToolProps): ReactElement {
  return (
    <Tooltip title={label}>
      <Button
        type={pressed ? 'primary' : 'text'}
        size="small"
        icon={icon}
        aria-label={label}
        aria-pressed={pressed}
        disabled={disabled}
        onMouseDown={(e) => {
          e.preventDefault();
        }}
        onClick={onRun}
      />
    </Tooltip>
  );
}

interface ToolbarProps {
  editor: Editor;
  disabled?: boolean;
}

function askLink(editor: Editor, prompt: string): void {
  const previous = editor.getAttributes('link').href as string | undefined;
  const href = window.prompt(prompt, previous ?? 'https://');
  if (href === null) {
    return;
  }
  const chain = editor.chain().focus().extendMarkRange('link');
  if (href.trim() === '') {
    chain.unsetLink().run();
  } else {
    chain.setLink({ href: href.trim() }).run();
  }
}

type Chain = ReturnType<Editor['chain']>;
type Format = 'bold' | 'italic' | 'underline' | 'bulletList' | 'orderedList';

interface FormatTool {
  format: Format;
  icon: ReactNode;
  apply: (chain: Chain) => Chain;
}

const FORMAT_TOOLS: FormatTool[] = [
  { format: 'bold', icon: <BoldOutlined />, apply: (c) => c.toggleBold() },
  { format: 'italic', icon: <ItalicOutlined />, apply: (c) => c.toggleItalic() },
  { format: 'underline', icon: <UnderlineOutlined />, apply: (c) => c.toggleUnderline() },
  { format: 'bulletList', icon: <UnorderedListOutlined />, apply: (c) => c.toggleBulletList() },
  { format: 'orderedList', icon: <OrderedListOutlined />, apply: (c) => c.toggleOrderedList() },
];

const NONE_ACTIVE = {
  bold: false,
  italic: false,
  underline: false,
  bulletList: false,
  orderedList: false,
  link: false,
};

function activeOf(e: Editor): Record<Format | 'link', boolean> {
  return {
    bold: e.isActive('bold'),
    italic: e.isActive('italic'),
    underline: e.isActive('underline'),
    bulletList: e.isActive('bulletList'),
    orderedList: e.isActive('orderedList'),
    link: e.isActive('link'),
  };
}

function useActive(editor: Editor): Record<Format | 'link', boolean> {
  return useEditorState({
    editor,
    selector: ({ editor: e }) => ({
      ...NONE_ACTIVE,
      ...(e.isDestroyed ? {} : activeOf(e)),
    }),
  });
}

/** Formatting buttons of {@link RichTextEditor} (TASK-062 AC5). */
export function Toolbar({ editor, disabled = false }: ToolbarProps): ReactElement {
  const { t } = useTranslation();
  const active = useActive(editor);
  const run = (apply: (chain: Chain) => Chain) => () => {
    apply(editor.chain().focus()).run();
  };
  return (
    <div
      role="toolbar"
      aria-label={t('common.richText.toolbar')}
      className="flex flex-wrap gap-1 border-b border-border px-1 py-1"
    >
      {FORMAT_TOOLS.map((tool) => (
        <Tool
          key={tool.format}
          label={t(`common.richText.${tool.format}`)}
          icon={tool.icon}
          pressed={active[tool.format]}
          disabled={disabled}
          onRun={run(tool.apply)}
        />
      ))}
      <Tool
        label={t('common.richText.link')}
        icon={<LinkOutlined />}
        pressed={active.link}
        disabled={disabled}
        onRun={() => {
          askLink(editor, t('common.richText.linkPrompt'));
        }}
      />
      <Tool
        label={t('common.richText.unlink')}
        icon={<DisconnectOutlined />}
        disabled={disabled || !active.link}
        onRun={run((c) => c.unsetLink())}
      />
      <Tool
        label={t('common.richText.undo')}
        icon={<UndoOutlined />}
        disabled={disabled}
        onRun={run((c) => c.undo())}
      />
      <Tool
        label={t('common.richText.redo')}
        icon={<RedoOutlined />}
        disabled={disabled}
        onRun={run((c) => c.redo())}
      />
    </div>
  );
}
