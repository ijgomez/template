import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { SqlStatementError, SqlStatementResult } from '../../../../../../core/models/sql-editor.model';

/**
 * Área de texto de solo lectura para el resultado de una sentencia de modificación
 * (INSERT, UPDATE, DELETE) o para un error de ejecución.
 */
@Component({
  selector: 'tp-sql-result-text',
  standalone: true,
  imports: [TranslatePipe],
  templateUrl: './sql-result-text.component.html',
  styleUrl: './sql-result-text.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SqlResultTextComponent {
  private readonly translate = inject(TranslateService);
  /** Se emite al cambiar de idioma para recomponer el texto. */
  private readonly lang = toSignal(this.translate.onLangChange, { initialValue: null });

  /** Resultado de una sentencia de tipo UPDATE. */
  readonly result = input<SqlStatementResult | null>(null);
  /** Error de ejecución o validación. Si se informa, tiene prioridad sobre `result`. */
  readonly error = input<SqlStatementError | null>(null);
  /** Mensaje de error global (sin sentencia asociada). */
  readonly message = input<string | null>(null);
  /** Indica que la transacción se revirtió y no se aplicó ningún cambio. */
  readonly rolledBack = input(false);

  protected readonly isError = computed(() => !!this.error() || !!this.message());

  protected readonly testId = computed(() =>
    this.isError() ? 'sql-editor-error' : 'sql-editor-result-' + (this.result()?.position ?? ''),
  );

  protected readonly text = computed(() => {
    this.lang();
    const t = (key: string, params?: object) => this.translate.instant(key, params);
    const lines: string[] = [];
    const error = this.error();
    const result = this.result();
    if (error) {
      lines.push(t('sqlEditor.error.statement', { position: error.position, statement: error.statement }));
      lines.push(error.message);
    } else if (this.message()) {
      lines.push(this.message() as string);
    } else if (result) {
      lines.push(t('sqlEditor.result.statementType', { type: t('sqlEditor.type.' + result.type) }));
      lines.push(t('sqlEditor.result.affectedRows', { count: result.affectedRows ?? 0 }));
      lines.push(t('sqlEditor.result.duration', { ms: result.durationMs }));
    }
    if (this.rolledBack() || result?.rolledBack) {
      lines.push(t('sqlEditor.error.rolledBack'));
    }
    return lines.join('\n');
  });

  protected readonly rows = computed(() => Math.min(Math.max(this.text().split('\n').length, 2), 10));
}
