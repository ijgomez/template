import {
  AfterViewInit,
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  OnDestroy,
  input,
  output,
  viewChild,
} from '@angular/core';
import { TranslatePipe } from '@ngx-translate/core';

let nextModalId = 0;

/**
 * Reusable modal dialog.
 *
 * Wraps a native `<dialog>` opened with `showModal()`, so the browser provides what
 * `<dialog open>` does not: focus trap, `inert` page background, `Escape` handling,
 * top-layer rendering (above any z-index) and focus restoration when it closes.
 *
 * The component is meant to be rendered conditionally (`@if (open) { <tp-modal> }`):
 * it opens on creation and closes on destruction. `Escape` and the close button emit
 * `closed`; the parent decides whether to remove the modal.
 *
 * Content projection:
 * - default slot: modal body.
 * - `[tpModalFooter]`: footer element, normally `<div class="modal-footer" tpModalFooter>`.
 */
@Component({
  selector: 'tp-modal',
  standalone: true,
  imports: [TranslatePipe],
  templateUrl: './modal.component.html',
  styleUrl: './modal.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class TpModalComponent implements AfterViewInit, OnDestroy {
  /** Already translated title shown in the header and used as the dialog accessible name. */
  readonly title = input.required<string>();
  /** Optional id for the title element. Generated when omitted. */
  readonly titleId = input<string>(`tp-modal-title-${nextModalId++}`);
  /** Dialog width: `md` (Bootstrap default) or `lg`. */
  readonly size = input<'md' | 'lg'>('md');
  /** Reduces header and title size for dense modals (selection lists). */
  readonly compact = input<boolean>(false);
  /** Shows the close (X) button in the header. */
  readonly showClose = input<boolean>(true);
  /** Optional Bootstrap icon class (e.g. `bi-exclamation-triangle-fill`) before the title. */
  readonly titleIcon = input<string | null>(null);
  /** Extra classes for the header (e.g. `bg-danger text-white`). */
  readonly headerClass = input<string>('');
  /** Extra classes for the body (e.g. `p-0`). */
  readonly bodyClass = input<string>('');
  /** `data-testid` of the dialog element. */
  readonly testId = input<string | null>(null);
  /** `data-testid` of the close button. */
  readonly closeTestId = input<string | null>(null);

  /** Emitted when the user presses `Escape` or clicks the close button. */
  readonly closed = output<void>();

  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');

  /** Element focused before opening (e.g. the Delete button), to restore on close. */
  private previouslyFocused: HTMLElement | null = null;

  ngAfterViewInit(): void {
    const element = this.dialog().nativeElement;
    if (element.isConnected && !element.open) {
      const active = document.activeElement;
      this.previouslyFocused = active instanceof HTMLElement && active !== document.body ? active : null;
      element.showModal();
    }
  }

  ngOnDestroy(): void {
    const element = this.dialog().nativeElement;
    if (element.open) {
      element.close();
    }
    // The browser only restores focus when an open dialog is closed in place; Angular
    // removes the <dialog> from the DOM, so the focus would be left on <body>.
    const target = this.previouslyFocused;
    this.previouslyFocused = null;
    if (target?.isConnected) {
      queueMicrotask(() => target.focus());
    }
  }

  /** Keeps the dialog open on `Escape`; the parent decides through `closed`. */
  protected onCancel(event: Event): void {
    event.preventDefault();
    this.closed.emit();
  }
}
