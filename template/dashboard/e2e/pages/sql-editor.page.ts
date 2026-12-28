import { type Locator, type Page } from '@playwright/test';

/**
 * Page Object del editor SQL.
 *
 * Encapsula la interacción con `/administration/sql-editor` usando los
 * `data-testid` de la vista, sus resultados y el panel de histórico.
 */
export class SqlEditorPage {
  private readonly page: Page;

  readonly input: Locator;
  readonly executeButton: Locator;
  readonly clearButton: Locator;
  readonly results: Locator;
  readonly error: Locator;
  readonly historyPanel: Locator;

  constructor(page: Page) {
    this.page = page;
    this.input = page.getByTestId('sql-editor-input');
    this.executeButton = page.getByTestId('sql-editor-execute');
    this.clearButton = page.getByTestId('sql-editor-clear');
    this.results = page.getByTestId('sql-editor-results');
    this.error = page.getByTestId('sql-editor-error');
    this.historyPanel = page.getByTestId('sql-history-panel');
  }

  async goto(): Promise<void> {
    await this.page.goto('/administration/sql-editor');
    await this.page.waitForURL(/\/administration\/sql-editor$/);
    await this.input.waitFor({ state: 'visible' });
  }

  async setSql(sql: string): Promise<void> {
    await this.input.fill(sql);
  }

  /** Escribe y ejecuta el script, esperando a que termine la petición. */
  async execute(sql: string): Promise<void> {
    await this.setSql(sql);
    const response = this.page.waitForResponse(
      (r) => r.request().method() === 'POST' && /sql/i.test(r.url()) && !/history/i.test(r.url()),
    );
    await this.executeButton.click();
    await response;
  }

  /** Resultado tabular de la sentencia en la posición indicada (1-based). */
  result(position: number): Locator {
    return this.page.getByTestId(`sql-editor-result-${position}`);
  }

  resultTable(position: number): Locator {
    return this.page.getByTestId(`sql-editor-result-table-${position}`);
  }

  /** Textarea de resultado no tabular (UPDATE/DDL) de la posición indicada. */
  resultText(position: number): Locator {
    return this.page.getByTestId(`sql-editor-result-${position}-text`);
  }

  /** Entrada del histórico cuyo SQL contiene el texto indicado (la más reciente primero). */
  historyItemByText(text: string): Locator {
    return this.page.locator('[data-testid^="sql-history-item-"]').filter({ hasText: text }).first();
  }

  /** Obtiene el id numérico de una entrada del histórico a partir de su data-testid. */
  async historyIdByText(text: string): Promise<string> {
    const item = this.historyItemByText(text);
    await item.waitFor({ state: 'visible' });
    const testId = (await item.getAttribute('data-testid')) ?? '';
    return testId.replace('sql-history-item-', '');
  }

  historyLoadButton(id: string): Locator {
    return this.page.getByTestId(`sql-history-load-${id}`);
  }

  historyRunButton(id: string): Locator {
    return this.page.getByTestId(`sql-history-run-${id}`);
  }

  historyDeleteButton(id: string): Locator {
    return this.page.getByTestId(`sql-history-delete-${id}`);
  }
}
