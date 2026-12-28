import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideTranslateService } from '@ngx-translate/core';
import { of } from 'rxjs';
import { SqlHistoryPanelComponent } from './sql-history-panel.component';
import { SqlEditorService } from '../../../../../../core/services/sql-editor.service';
import { SqlHistory } from '../../../../../../core/models/sql-editor.model';
import { Page } from '../../../../../../core/models/page.model';

describe('SqlHistoryPanelComponent', () => {
  let fixture: ComponentFixture<SqlHistoryPanelComponent>;
  let component: SqlHistoryPanelComponent;
  let service: { findHistory: ReturnType<typeof vi.fn>; deleteHistory: ReturnType<typeof vi.fn> };

  const entry: SqlHistory = { id: 7, sqlText: 'select 1', status: 'SUCCESS', durationMs: 4, createdAt: '2026-01-01T10:00:00Z' };

  function pageOf(content: SqlHistory[], number = 0, totalPages = 1): Page<SqlHistory> {
    return { content, page: { size: 10, number, totalElements: content.length, totalPages } };
  }

  function byTestId(id: string): HTMLElement | null {
    return fixture.nativeElement.querySelector(`[data-testid="${id}"]`);
  }

  async function setup(page: Page<SqlHistory> = pageOf([entry])): Promise<void> {
    service = { findHistory: vi.fn().mockReturnValue(of(page)), deleteHistory: vi.fn().mockReturnValue(of(undefined)) };
    await TestBed.configureTestingModule({
      imports: [SqlHistoryPanelComponent],
      providers: [provideTranslateService({ lang: 'en', fallbackLang: 'en' }), { provide: SqlEditorService, useValue: service }],
    }).compileComponents();
    fixture = TestBed.createComponent(SqlHistoryPanelComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  }

  it('should request the first page most recent first and render the entries', async () => {
    await setup();

    expect(service.findHistory).toHaveBeenCalledWith(0, 10, 'createdAt,desc');
    expect(byTestId('sql-history-item-7')).not.toBeNull();
  });

  it('should show the empty state when there are no entries', async () => {
    await setup(pageOf([]));

    expect(byTestId('sql-history-empty')).not.toBeNull();
  });

  it('should emit the SQL text on load and run', async () => {
    await setup();
    const loaded: string[] = [];
    const ran: string[] = [];
    component.load.subscribe(v => loaded.push(v));
    component.run.subscribe(v => ran.push(v));

    byTestId('sql-history-load-7')!.click();
    byTestId('sql-history-run-7')!.click();

    expect(loaded).toEqual(['select 1']);
    expect(ran).toEqual(['select 1']);
  });

  it('should delete the entry and reload the history', async () => {
    await setup();

    byTestId('sql-history-delete-7')!.click();

    expect(service.deleteHistory).toHaveBeenCalledWith(7);
    expect(service.findHistory).toHaveBeenCalledTimes(2);
  });

  it('should navigate to the next page', async () => {
    await setup(pageOf([entry], 0, 2));

    byTestId('sql-history-next')!.click();

    expect(service.findHistory).toHaveBeenLastCalledWith(1, 10, 'createdAt,desc');
  });
});
