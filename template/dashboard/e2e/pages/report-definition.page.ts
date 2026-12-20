import { type Locator, type Page } from '@playwright/test';

/**
 * Page Object del editor de definición de informes (`/reports/:id/definition`).
 *
 * Usa los `data-testid` de `report-definition-form.component.html` y del
 * componente de notificaciones.
 */
export class ReportDefinitionPage {
  private readonly page: Page;
  readonly form: Locator;
  readonly json: Locator;
  readonly saveButton: Locator;
  readonly testButton: Locator;
  readonly errors: Locator;
  readonly successToast: Locator;

  constructor(page: Page) {
    this.page = page;
    this.form = page.getByTestId('definition-form');
    this.json = page.getByTestId('definition-json');
    this.saveButton = page.getByTestId('definition-btn-save');
    this.testButton = page.getByTestId('definition-btn-test');
    this.errors = page.getByTestId('definition-errors');
    this.successToast = page.getByTestId('notification-success');
  }

  async goto(reportId: number): Promise<void> {
    await this.page.goto(`/reports/${reportId}/definition`);
    await this.form.waitFor({ state: 'visible' });
    // El editor se rellena tras cargar la definición.
    await this.page.waitForFunction(
      () => ((document.querySelector('[data-testid="definition-json"]') as HTMLTextAreaElement | null)?.value ?? '') !== '',
    );
  }

  /** Devuelve la definición actual del editor ya parseada. */
  async readDefinition(): Promise<Record<string, any>> {
    return JSON.parse(await this.json.inputValue()) as Record<string, any>;
  }

  /** Sustituye el contenido del editor por la definición indicada. */
  async writeDefinition(definition: unknown): Promise<void> {
    await this.json.fill(JSON.stringify(definition, null, 2));
  }

  /** Guarda y espera la respuesta del `PUT` de la definición. */
  async save(): Promise<void> {
    const response = this.page.waitForResponse(
      (res) => res.request().method() === 'PUT' && res.url().includes('/definition'),
    );
    await this.saveButton.click();
    await response;
  }
}
