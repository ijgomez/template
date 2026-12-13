import { Component, signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideTranslateService } from '@ngx-translate/core';
import { TpModalComponent } from './modal.component';

@Component({
  standalone: true,
  imports: [TpModalComponent],
  template: `
    @if (open()) {
      <button type="button" data-testid="opener">Open</button>
      <tp-modal title="Confirm" testId="host-modal" closeTestId="host-close" size="lg"
                [showClose]="showClose()" (closed)="closedCount.set(closedCount() + 1)">
        <p data-testid="body-content">Body</p>
        <div class="modal-footer" tpModalFooter>
          <button type="button" data-testid="footer-btn">Ok</button>
        </div>
      </tp-modal>
    }
  `,
})
class HostComponent {
  readonly open = signal(true);
  readonly showClose = signal(true);
  readonly closedCount = signal(0);
}

describe('TpModalComponent', () => {
  let fixture: ComponentFixture<HostComponent>;
  let host: HostComponent;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [HostComponent],
      providers: [provideTranslateService({ lang: 'en', fallbackLang: 'en' })],
    }).compileComponents();
    fixture = TestBed.createComponent(HostComponent);
    host = fixture.componentInstance;
    fixture.detectChanges();
  });

  function dialog(): HTMLDialogElement {
    return fixture.nativeElement.querySelector('[data-testid="host-modal"]');
  }

  it('should open as a native modal dialog', () => {
    expect(dialog().tagName).toBe('DIALOG');
    expect(dialog().open).toBe(true);
    expect(dialog().matches(':modal')).toBe(true);
  });

  it('should label the dialog with its title', () => {
    const labelledBy = dialog().getAttribute('aria-labelledby');
    expect(labelledBy).toBeTruthy();
    expect(dialog().querySelector(`#${labelledBy}`)?.textContent).toContain('Confirm');
  });

  it('should project body and footer content and apply the size class', () => {
    expect(dialog().querySelector('.modal-body [data-testid="body-content"]')).not.toBeNull();
    expect(dialog().querySelector('.modal-content > .modal-footer [data-testid="footer-btn"]')).not.toBeNull();
    expect(dialog().querySelector('.modal-dialog')?.classList.contains('modal-lg')).toBe(true);
  });

  it('should emit closed when the close button is clicked', () => {
    (fixture.nativeElement.querySelector('[data-testid="host-close"]') as HTMLButtonElement).click();
    expect(host.closedCount()).toBe(1);
  });

  it('should emit closed on Escape and stay open until the parent removes it', () => {
    const event = new Event('cancel', { cancelable: true });
    dialog().dispatchEvent(event);
    expect(event.defaultPrevented).toBe(true);
    expect(host.closedCount()).toBe(1);
    expect(dialog().open).toBe(true);
  });

  it('should hide the close button when showClose is false', () => {
    host.showClose.set(false);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[data-testid="host-close"]')).toBeNull();
  });

  it('should be removed when the parent closes it', () => {
    host.open.set(false);
    fixture.detectChanges();
    expect(dialog()).toBeNull();
  });

  it('should return the focus to the element that opened it', async () => {
    // given: an opener outside the modal has the focus when the modal opens
    const opener = document.createElement('button');
    document.body.appendChild(opener);
    host.open.set(false);
    fixture.detectChanges();
    opener.focus();
    host.open.set(true);
    fixture.detectChanges();
    expect(document.activeElement).not.toBe(opener);

    // when
    host.open.set(false);
    fixture.detectChanges();
    await Promise.resolve();

    // then
    expect(document.activeElement).toBe(opener);
    opener.remove();
  });
});
