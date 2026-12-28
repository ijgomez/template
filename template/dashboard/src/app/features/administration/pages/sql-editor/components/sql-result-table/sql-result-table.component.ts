import { ChangeDetectionStrategy, Component, computed, input, signal } from '@angular/core';
import { TranslatePipe } from '@ngx-translate/core';
import { ColumnDef, TpColumnDirective, TpDataTableComponent } from '../../../../../../shared/components/data-table';
import { SqlCellValue, SqlStatementResult } from '../../../../../../core/models/sql-editor.model';

interface ResultRow {
  id: number;
  [key: string]: SqlCellValue;
}

/** Tabla de resultado de una sentencia SELECT del editor SQL. */
@Component({
  selector: 'tp-sql-result-table',
  standalone: true,
  imports: [TranslatePipe, TpDataTableComponent, TpColumnDirective],
  templateUrl: './sql-result-table.component.html',
  styleUrl: './sql-result-table.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SqlResultTableComponent {
  /** Resultado de una sentencia de tipo QUERY. */
  readonly result = input.required<SqlStatementResult>();
  /** Número máximo de filas aplicado por el backend (se muestra en el aviso de truncado). */
  readonly maxRows = input<number | null>(null);

  protected readonly pageSizes = [10, 20, 50, 100];
  protected readonly currentPage = signal(0);
  protected readonly pageSize = signal(20);

  protected readonly columnNames = computed(() => this.result().columns ?? []);

  /** Las claves son posicionales (c0, c1...) porque el SQL puede devolver nombres de columna repetidos. */
  protected readonly columns = computed<ColumnDef[]>(() =>
    this.columnNames().map((name, i) => ({ key: 'c' + i, header: name, resizable: true })),
  );

  private readonly allRows = computed<ResultRow[]>(() =>
    (this.result().rows ?? []).map((values, rowIndex) => {
      const row: ResultRow = { id: rowIndex };
      values.forEach((value, i) => (row['c' + i] = value));
      return row;
    }),
  );

  protected readonly rowCount = computed(() => this.allRows().length);
  protected readonly pageRows = computed(() => {
    const start = this.currentPage() * this.pageSize();
    return this.allRows().slice(start, start + this.pageSize());
  });
  protected readonly appliedMaxRows = computed(() => this.maxRows() ?? this.rowCount());

  protected goToPage(page: number): void {
    this.currentPage.set(page);
  }

  protected changePageSize(size: number): void {
    this.pageSize.set(size);
    this.currentPage.set(0);
  }

  protected cell(row: ResultRow, key: string): SqlCellValue {
    return row[key];
  }
}
