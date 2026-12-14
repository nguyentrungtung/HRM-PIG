import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import '../../i18n';
import { RichTextEditor } from '../richText/RichTextEditor';
import { RichTextView } from '../richText/RichTextView';
import { toEditorHtml } from '../richText/toEditorHtml';

// jsdom has no layout: ProseMirror asks for rectangles when it scrolls the caret into view.
const emptyRects = (): DOMRectList => Object.assign([], { item: () => null });
Range.prototype.getClientRects = emptyRects;
Range.prototype.getBoundingClientRect = () => new DOMRect();
Element.prototype.getClientRects = emptyRects;
document.elementFromPoint = () => null;

describe('RichTextEditor (TASK-062 AC5)', () => {
  it('shows the stored formatting and a labelled toolbar', async () => {
    render(<RichTextEditor id="note" value="<p><strong>Xin</strong> chào</p>" max={100} />);
    const textbox = await screen.findByRole('textbox');
    expect(textbox).toHaveAttribute('id', 'note');
    expect(textbox.querySelector('strong')).toHaveTextContent('Xin');
    expect(screen.getByRole('toolbar', { name: 'Định dạng văn bản' })).toBeInTheDocument();
    for (const name of ['In đậm', 'In nghiêng', 'Gạch chân', 'Danh sách dấu chấm']) {
      expect(screen.getByRole('button', { name })).toBeInTheDocument();
    }
    expect(screen.getByText('8/100 ký tự')).toBeInTheDocument();
  });

  it('sends HTML when the user types and nothing when it is emptied', async () => {
    const user = userEvent.setup();
    const onChange = vi.fn();
    render(<RichTextEditor value="" onChange={onChange} max={100} />);
    const textbox = await screen.findByRole('textbox');
    await user.click(textbox);
    await user.keyboard('Hi');
    await waitFor(() => {
      expect(onChange).toHaveBeenLastCalledWith('<p>Hi</p>');
    });
    await user.keyboard('{Backspace}{Backspace}');
    await waitFor(() => {
      expect(onChange).toHaveBeenLastCalledWith(undefined);
    });
  });

  it('makes the selected text bold from the toolbar', async () => {
    const user = userEvent.setup();
    const onChange = vi.fn();
    render(<RichTextEditor value="" onChange={onChange} max={100} />);
    const textbox = await screen.findByRole('textbox');
    await user.click(textbox);
    await user.keyboard('Hi{Control>}a{/Control}');
    const bold = screen.getByRole('button', { name: 'In đậm' });
    expect(bold).toHaveAttribute('aria-pressed', 'false');
    await user.click(bold);
    await waitFor(() => {
      expect(onChange).toHaveBeenLastCalledWith('<p><strong>Hi</strong></p>');
    });
    expect(screen.getByRole('button', { name: 'In đậm' })).toHaveAttribute('aria-pressed', 'true');
  });
});

describe('RichTextView (TASK-062 AC5, AC6)', () => {
  it('shows formatted text without running scripts or event handlers', async () => {
    const { container } = render(
      <RichTextView
        html={'<p><em>Ok</em><img src="x" onerror="alert(1)"></p><script>alert(2)</script>'}
      />,
    );
    await waitFor(() => {
      expect(container.querySelector('em')).toHaveTextContent('Ok');
    });
    expect(container.querySelector('script')).toBeNull();
    expect(container.querySelector('[onerror]')).toBeNull();
  });

  it('keeps links safe', async () => {
    const { container } = render(
      <RichTextView
        html={'<p><a href="javascript:alert(1)">bad</a> <a href="https://x.vn">ok</a></p>'}
      />,
    );
    await waitFor(() => {
      expect(screen.getByText('ok')).toBeInTheDocument();
    });
    const hrefs = [...container.querySelectorAll('a')].map((a) => a.getAttribute('href'));
    expect(hrefs).not.toContain('javascript:alert(1)');
    expect(hrefs).toContain('https://x.vn');
  });
});

describe('toEditorHtml', () => {
  it('keeps HTML and wraps old plain text, keeping its line breaks and escaping it', () => {
    expect(toEditorHtml('<p>a</p>')).toBe('<p>a</p>');
    expect(toEditorHtml('dòng 1\ndòng <2>')).toBe('<p>dòng 1</p><p>dòng &lt;2&gt;</p>');
    expect(toEditorHtml(undefined)).toBe('');
  });
});
