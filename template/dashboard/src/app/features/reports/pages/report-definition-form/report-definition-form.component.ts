import { ChangeDetectionStrategy, Component, DestroyRef, ElementRef, OnInit, computed, effect, inject, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { TranslatePipe } from '@ngx-translate/core';
import { ReportDefinitionService } from '../../services/report-definition.service';
import { NotificationService } from '../../../../core/services/notification.service';
import { ReportResult } from '../../../../core/models/report.model';
import { TpDataTableComponent } from '../../../../shared/components/data-table/data-table.component';
import { ColumnDef } from '../../../../shared/components/data-table/models/column-def.model';

/** Minimal view of a filter of the definition document, used to generate the test inputs. */
interface FilterField {
  name: string;
  label: string;
  type: string;
  defaultValue: string;
}

/** Empty definition used when the report has none yet. */
const EMPTY_DEFINITION = {
  schemaVersion: 1,
  filters: [],
  query: { language: 'SQL', dataSource: 'default', text: '' },
  columns: [],
};

/**
 * JSON editor of the declarative definition of a report.
 * Loaded with the report id from the route (`:id`). Lets an administrator edit, test (without saving) and save.
 *
 * Requirements: RF-6.3
 */
@Component({
  selector: 'app-report-definition-form',
  standalone: true,
  imports: [FormsModule, TranslatePipe, TpDataTableComponent],
  templateUrl: './report-definition-form.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ReportDefinitionFormComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly service = inject(ReportDefinitionService);
  private readonly notifications = inject(NotificationService);
  private readonly destroyRef = inject(DestroyRef);

  readonly reportId = signal<number | null>(null);
  readonly json = signal('');
  readonly loading = signal(false);
  readonly saving = signal(false);
  readonly testing = signal(false);
  /** Errors of the last save/test/local parse, as plain text. */
  readonly errors = signal<string[]>([]);
  /** Values typed for the filters, by filter name. */
  readonly filterValues = signal<Record<string, string>>({});
  readonly result = signal<ReportResult | null>(null);

  private readonly errorBox = viewChild<ElementRef<HTMLElement>>('errorBox');

  /** Filters of the JSON currently in the editor (empty when it does not parse). */
  readonly filterFields = computed<FilterField[]>(() => {
    const parsed = this.parse(this.json());
    const filters = parsed.ok && parsed.value && typeof parsed.value === 'object' ? (parsed.value as { filters?: unknown }).filters : null;
    if (!Array.isArray(filters)) {
      return [];
    }
    return filters
      .filter((f): f is Record<string, unknown> => !!f && typeof f === 'object' && typeof (f as Record<string, unknown>)['name'] === 'string')
      .map((f) => ({
        name: String(f['name']),
        label: String(f['label'] ?? f['name']),
        type: String(f['type'] ?? 'TEXT'),
        defaultValue: String(f['defaultValue'] ?? ''),
      }));
  });

  readonly tableColumns = computed<ColumnDef[]>(() =>
    (this.result()?.columns ?? []).filter((c) => !c.hidden).map((c) => ({ key: c.field, header: c.label, width: c.width ?? undefined })),
  );
  readonly tableRows = computed(() => this.result()?.rows ?? []);

  constructor() {
    // Move focus to the error list when new errors appear.
    effect(() => {
      if (this.errors().length > 0) {
        this.errorBox()?.nativeElement.focus();
      }
    });
  }

  ngOnInit(): void {
    const id = Number(this.route.snapshot.paramMap.get('id'));
    if (!Number.isInteger(id) || id <= 0) {
      this.errors.set(['reports.definition.errors.invalidId']);
      return;
    }
    this.reportId.set(id);
    this.loading.set(true);
    this.service
      .get(id)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (definition) => {
          this.json.set(definition ? this.pretty(definition.definition) : JSON.stringify(EMPTY_DEFINITION, null, 2));
          this.loading.set(false);
        },
        error: () => {
          this.loading.set(false);
          this.notifications.showError('reports.definition.errors.loadFailed');
        },
      });
  }

  onFilterValue(name: string, value: string): void {
    this.filterValues.update((values) => ({ ...values, [name]: value }));
  }

  /** Value shown in a filter input: typed value, else its default. */
  filterValue(field: FilterField): string {
    return this.filterValues()[field.name] ?? field.defaultValue;
  }

  onTest(): void {
    const id = this.reportId();
    const parsed = this.parse(this.json());
    if (id === null || !this.checkParsed(parsed)) {
      return;
    }
    const filterValues: Record<string, unknown> = {};
    for (const field of this.filterFields()) {
      const value = this.filterValue(field);
      if (value !== '') {
        filterValues[field.name] = value;
      }
    }
    this.errors.set([]);
    this.result.set(null);
    this.testing.set(true);
    this.service
      .test(id, { definition: parsed.value, filterValues })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (outcome) => {
          this.testing.set(false);
          this.errors.set(outcome.errors);
          this.result.set(outcome.result);
        },
        error: () => {
          this.testing.set(false);
          this.notifications.showError('reports.definition.errors.testFailed');
        },
      });
  }

  onSave(): void {
    const id = this.reportId();
    if (id === null || !this.checkParsed(this.parse(this.json()))) {
      return;
    }
    this.errors.set([]);
    this.saving.set(true);
    this.service
      .save(id, this.json())
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (outcome) => {
          this.saving.set(false);
          if (outcome.errors.length > 0) {
            this.errors.set(outcome.errors);
            return;
          }
          if (outcome.definition) {
            this.json.set(this.pretty(outcome.definition.definition));
          }
          this.notifications.showSuccess('reports.definition.saved');
        },
        error: () => {
          this.saving.set(false);
          this.notifications.showError('reports.definition.errors.saveFailed');
        },
      });
  }

  onBack(): void {
    const id = this.reportId();
    void this.router.navigate(id === null ? ['/dashboard'] : ['/reports', id]);
  }

  /** Reports a local parse error; returns whether the JSON is valid. */
  private checkParsed(parsed: { ok: boolean; message?: string }): boolean {
    if (!parsed.ok) {
      this.errors.set([parsed.message ?? '']);
    }
    return parsed.ok;
  }

  private parse(text: string): { ok: boolean; value?: unknown; message?: string } {
    try {
      return { ok: true, value: JSON.parse(text) };
    } catch (e) {
      return { ok: false, message: e instanceof Error ? e.message : String(e) };
    }
  }

  private pretty(text: string): string {
    const parsed = this.parse(text);
    return parsed.ok ? JSON.stringify(parsed.value, null, 2) : text;
  }
}
