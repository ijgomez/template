import { readFile } from 'node:fs/promises';

import { test, expect } from '../../fixtures/test';

import {
  apiCreateProfile,
  apiCreateUser,
  apiDeleteProfile,
  apiDeleteUserByUsername,
  apiListReports,
  apiLogin,
} from '../../fixtures/api-client';
import { testUsers } from '../../fixtures/test-data';
import { LoginPage } from '../../pages/login.page';
import { ReportDefinitionPage } from '../../pages/report-definition.page';
import { ReportPage } from '../../pages/report.page';

/**
 * Tests E2E del motor de definición de informes (RNF-4.1).
 *
 * Casos (IDs consistentes; se documentan en el Plan Maestro de Pruebas en la tarea 5.3):
 * - TC-RPT-13: el administrador (REPORT_DEFINITION_WRITE) guarda la definición y ve el éxito.
 * - TC-RPT-14: una definición inválida muestra errores de validación visibles.
 * - TC-RPT-15: sin el filtro obligatorio `from` el informe no se ejecuta.
 * - TC-RPT-16: un usuario con el informe asignado ejecuta con filtros, ordena (vuelve a página 0)
 *   y exporta CSV con cabecera de columnas.
 *
 * Requiere backend `local` (semilla «Resumen de accesos» con filtro `from` DATE obligatorio)
 * y el dashboard en marcha.
 */
const REPORT_NAME = 'Resumen de accesos';
const FROM_DATE = '2000-01-01';

test.describe.serial('Report definition engine', () => {
  const suffix = Date.now().toString().slice(-8);
  const password = 'Test1234!';
  const runnerUser = `e2e_rde_runner_${suffix}`;
  let reportId: number;
  let adminToken: string;
  let profileId: number;
  let originalDefinition: Record<string, any>;

  test.beforeAll(async ({ playwright }) => {
    const request = await playwright.request.newContext();
    adminToken = await apiLogin(request, testUsers.valid.username, testUsers.valid.password);
    const reports = await apiListReports(request, adminToken);
    const report = reports.find((r) => r.name === REPORT_NAME);
    expect(report, `informe semilla «${REPORT_NAME}» (perfil local)`).toBeDefined();
    reportId = report!.id;

    profileId = await apiCreateProfile(
      request,
      adminToken,
      `e2e_rde_runner_${suffix}`,
      ['REPORT_READ', 'REPORT_EXECUTE'],
      [reportId],
    );
    await apiCreateUser(request, adminToken, { username: runnerUser, password, profileId });
    await request.dispose();
  });

  test.afterAll(async ({ playwright }) => {
    const request = await playwright.request.newContext();
    await apiDeleteUserByUsername(request, adminToken, runnerUser);
    await apiDeleteProfile(request, adminToken, profileId);
    await request.dispose();
  });

  async function login(page: import('@playwright/test').Page, username: string, pass: string): Promise<void> {
    const loginPage = new LoginPage(page);
    await loginPage.goto();
    await loginPage.login(username, pass);
    // Un usuario sin acceso al dashboard aterriza en /forbidden: basta con salir de /login.
    await page.waitForURL((url) => !url.pathname.endsWith('/login'));
  }

  test('TC-RPT-13 should let the administrator save the definition and show success', async ({ page }) => {
    // Arrange
    await login(page, testUsers.valid.username, testUsers.valid.password);
    const definitionPage = new ReportDefinitionPage(page);
    await definitionPage.goto(reportId);
    originalDefinition = await definitionPage.readDefinition();
    const modified = structuredClone(originalDefinition);
    modified['columns'][2]['width'] = '200px';

    // Act
    await definitionPage.writeDefinition(modified);
    await definitionPage.save();

    // Assert
    await expect(definitionPage.successToast).toBeVisible();
    await expect(definitionPage.errors).toHaveCount(0);

    // Cleanup: restaurar la definición semilla
    await definitionPage.writeDefinition(originalDefinition);
    await definitionPage.save();
    await expect(definitionPage.errors).toHaveCount(0);
  });

  test('TC-RPT-14 should show a visible validation error for an invalid definition', async ({ page }) => {
    // Arrange
    await login(page, testUsers.valid.username, testUsers.valid.password);
    const definitionPage = new ReportDefinitionPage(page);
    await definitionPage.goto(reportId);
    const invalid = await definitionPage.readDefinition();
    invalid['query']['language'] = 'HQL'; // lenguaje no soportado

    // Act
    await definitionPage.writeDefinition(invalid);
    await definitionPage.save();

    // Assert
    await expect(definitionPage.errors).toBeVisible();
    await expect(definitionPage.successToast).toHaveCount(0);
  });

  test('TC-RPT-15 should not execute without the required filter', async ({ page }) => {
    // Arrange
    await login(page, runnerUser, password);
    const reportPage = new ReportPage(page);
    await reportPage.goto(reportId);
    let executeCalls = 0;
    page.on('request', (req) => {
      if (req.method() === 'POST' && req.url().includes('/execute')) {
        executeCalls++;
      }
    });

    // Act
    await reportPage.executeButton.click();

    // Assert
    await expect(reportPage.filterInput('from')).toHaveAttribute('aria-invalid', 'true');
    await expect(reportPage.table).toHaveCount(0);
    expect(executeCalls).toBe(0);
  });

  test('TC-RPT-16 should execute with filters, sort back to page 0 and export CSV', async ({ page }) => {
    // Arrange
    await login(page, runnerUser, password);
    const reportPage = new ReportPage(page);
    await reportPage.goto(reportId);

    // Act: ejecutar con el filtro obligatorio
    await reportPage.fillFilter('from', FROM_DATE);
    await reportPage.execute();

    // Assert: tabla con resultados
    await expect(reportPage.table).toBeVisible();
    expect(await reportPage.rows.count()).toBeGreaterThan(0);

    // Act: ordenar por una columna (si hay más de una página, ir primero a la siguiente)
    const pageSize = page.getByTestId('pagination-page-size');
    const resized = page.waitForResponse(
      (res) => res.request().method() === 'POST' && res.url().includes('/execute') && res.url().includes('size=5'),
    );
    await pageSize.selectOption({ label: '5' });
    await resized;
    const next = page.getByTestId('pagination-next');
    if (await next.isEnabled()) {
      const nextPage = page.waitForResponse(
        (res) => res.request().method() === 'POST' && res.url().includes('/execute') && res.url().includes('page=1'),
      );
      await next.click();
      await nextPage;
    }
    const sortRequest = await reportPage.sortBy('username');

    // Assert: el orden se envía al servidor y vuelve a la página 0
    expect(sortRequest.url()).toContain('sort=username');
    expect(sortRequest.url()).toContain('page=0');
    await expect(reportPage.rows.first()).toBeVisible();

    // Act: exportar CSV
    const download = await reportPage.exportCsv();

    // Assert: nombre .csv y cabecera de columnas
    expect(download.suggestedFilename()).toMatch(/\.csv$/);
    const path = await download.path();
    const csv = (await readFile(path, 'utf-8')).replace(/^\uFEFF/, '');
    const header = csv.split(/\r?\n/)[0].split(',');
    expect(header).toHaveLength(3);
    expect(header[0].toLowerCase()).toContain('username');
  });
});
