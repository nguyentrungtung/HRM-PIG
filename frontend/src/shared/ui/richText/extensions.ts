import type { Extensions } from '@tiptap/react';
import { Placeholder } from '@tiptap/extensions';
import StarterKit from '@tiptap/starter-kit';

/**
 * The formatting the editor allows (TASK-062): paragraphs, bold, italic, underline, strike, lists
 * and http(s)/mailto links. The same set is what the backend keeps when it cleans the HTML, and
 * what the read-only view renders — anything else is dropped by the schema.
 */
export function richTextExtensions(placeholder?: string): Extensions {
  return [
    StarterKit.configure({
      heading: false,
      code: false,
      codeBlock: false,
      blockquote: false,
      horizontalRule: false,
      link: {
        openOnClick: false,
        autolink: true,
        protocols: ['http', 'https', 'mailto'],
        HTMLAttributes: { rel: 'noopener noreferrer nofollow', target: '_blank' },
      },
    }),
    Placeholder.configure({ placeholder: placeholder ?? '' }),
  ];
}
