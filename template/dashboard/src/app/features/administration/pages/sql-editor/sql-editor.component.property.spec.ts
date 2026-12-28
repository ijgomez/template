import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideTranslateService } from '@ngx-translate/core';
import { of } from 'rxjs';
import * as fc from 'fast-check';
import { SqlEditorComponent } from './sql-editor.component';
import { SqlEditorService } from '../../../../core/services/sql-editor.service';

/**
 * Feature: sql-editor, Property 6: El botón Ejecutar depende solo de que haya texto.
 * **Validates: Requirements 2.3**
 */
describe('SqlEditorComponent - Property 6 (Execute button)', () => {
  let fixture: ComponentFixture<SqlEditorComponent>;

  const blankChar = fc.constantFrom(' ', '\t', '\n', '\r', '\u00a0', '\u2003', '\ufeff');
  const blankText = fc.array(blankChar, { maxLength: 20 }).map(chars => chars.join(''));
  const nonBlankChar = fc.string({ minLength: 1, maxLength: 1 }).filter(c => c.trim().length > 0);
  const nonBlankText = fc
    .tuple(blankText, nonBlankChar, fc.string({ maxLength: 30 }))
    .map(([prefix, ch, suffix]) => prefix + ch + suffix);

  function executeDisabled(sql: string): boolean {
    fixture.componentInstance.sql.set(sql);
    fixture.detectChanges();
    const button: HTMLButtonElement = fixture.nativeElement.querySelector('[data-testid="sql-editor-execute"]');
    return button.disabled;
  }

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [SqlEditorComponent],
      providers: [
        provideTranslateService({ lang: 'en', fallbackLang: 'en' }),
        {
          provide: SqlEditorService,
          useValue: { execute: () => of(), findHistory: () => of({ content: [], page: { size: 10, number: 0, totalElements: 0, totalPages: 0 } }) },
        },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(SqlEditorComponent);
    fixture.detectChanges();
  });

  it('should disable Execute for any blank (or empty) text', () => {
    fc.assert(fc.property(blankText, sql => executeDisabled(sql) === true), { numRuns: 100 });
  });

  it('should enable Execute for any text with a non-blank character when not running', () => {
    fc.assert(fc.property(nonBlankText, sql => executeDisabled(sql) === false), { numRuns: 100 });
  });
});
