import { type Locator, type Page } from '@playwright/test';

/** Ruta del visualizador JMX. */
export const JMX_VIEWER_PATH = '/administration/jmx-viewer';

/**
 * Page Object del visualizador JMX.
 *
 * Encapsula la interacción con `/administration/jmx-viewer` y con su entrada
 * del menú lateral, usando los `data-testid` de la vista.
 */
export class JmxViewerPage {
  private readonly page: Page;

  readonly menuSection: Locator;
  readonly menuEntry: Locator;
  readonly search: Locator;
  readonly refreshButton: Locator;
  readonly tree: Locator;
  readonly detail: Locator;
  readonly detailObjectName: Locator;
  readonly detailClassName: Locator;
  readonly attributesTable: Locator;
  readonly operations: Locator;
  readonly selectHint: Locator;
  readonly error: Locator;
  readonly empty: Locator;

  constructor(page: Page) {
    this.page = page;
    this.menuSection = page.getByTestId('nav-toggle-menu.administration');
    this.menuEntry = page.getByTestId('nav-menu.administration.jmxViewer');
    this.search = page.getByTestId('jmx-search');
    this.refreshButton = page.getByTestId('jmx-refresh');
    this.tree = page.getByRole('tree');
    this.detail = page.getByTestId('jmx-detail');
    this.detailObjectName = page.getByTestId('jmx-detail-object-name');
    this.detailClassName = page.getByTestId('jmx-detail-class-name');
    this.attributesTable = this.detail.getByRole('table');
    this.operations = page.getByTestId('jmx-operations');
    this.selectHint = page.getByTestId('jmx-select-hint');
    this.error = page.getByTestId('jmx-error');
    this.empty = page.getByTestId('jmx-empty');
  }

  /** Navega al visualizador y espera a que el árbol de dominios se cargue. */
  async goto(): Promise<void> {
    await this.page.goto(JMX_VIEWER_PATH);
    await this.page.waitForURL(/\/administration\/jmx-viewer$/);
    await this.search.waitFor({ state: 'visible' });
    await this.domain('java.lang').waitFor({ state: 'visible' });
  }

  /** Despliega la sección Administración del menú si está plegada. */
  async expandAdministrationMenu(): Promise<void> {
    await this.menuSection.waitFor({ state: 'visible' });
    if ((await this.menuSection.getAttribute('aria-expanded')) !== 'true') {
      await this.menuSection.click();
    }
  }

  /** Nodo de dominio del árbol. */
  domain(name: string): Locator {
    return this.page.getByTestId(`jmx-domain-${name}`);
  }

  /** Nodo de un MBean identificado por su `ObjectName` exacto. */
  mbean(objectName: string): Locator {
    return this.tree.locator(`[role="treeitem"][title="${objectName}"]`);
  }

  /** Fila de un atributo del detalle. */
  attribute(name: string): Locator {
    return this.page.getByTestId(`jmx-attribute-${name}`);
  }

  /** Expande un dominio (si no lo está) y selecciona el MBean indicado. */
  async openMBean(domain: string, objectName: string): Promise<void> {
    const domainNode = this.domain(domain);
    if ((await domainNode.getAttribute('aria-expanded')) !== 'true') {
      await domainNode.click();
    }
    await this.mbean(objectName).click();
    await this.detailObjectName.waitFor({ state: 'visible' });
  }
}
