import { test, expect } from '../../fixtures/test';
import {
  apiCreateProfile,
  apiCreateUser,
  apiDeleteProfile,
  apiDeleteUserByUsername,
  apiLogin,
} from '../../fixtures/api-client';
import { testUsers } from '../../fixtures/test-data';
import { JMX_VIEWER_PATH, JmxViewerPage } from '../../pages/jmx-viewer.page';
import { LoginPage } from '../../pages/login.page';

/**
 * Tests E2E del visualizador JMX (`/administration/jmx-viewer`).
 *
 * Requisitos cubiertos: 1.1-1.4, 3.2, 4.2, 8.5 y 8.6 del spec jmx-viewer.
 * Cada título lleva el identificador del caso para facilitar la trazabilidad.
 *
 * El administrador local posee `JMX_VIEWER_READ`. El usuario sin la acción se
 * crea por API con un perfil que solo tiene `USER_READ`, de modo que la sección
 * Administración sigue visible pero sin la entrada "Visualizador JMX".
 */
test.describe.serial('JMX viewer', () => {
  const suffix = Date.now().toString().slice(-8);
  const password = 'Test1234!';
  const noJmxUser = `e2e_nojmx_${suffix}`;
  let profileId: number;

  test.beforeAll(async ({ playwright }) => {
    // Setup: perfil sin JMX_VIEWER_READ y usuario asociado
    const request = await playwright.request.newContext();
    const token = await apiLogin(request, testUsers.valid.username, testUsers.valid.password);
    profileId = await apiCreateProfile(request, token, `e2e_nojmx_${suffix}`, ['USER_READ']);
    await apiCreateUser(request, token, { username: noJmxUser, password, profileId });
    await request.dispose();
  });

  test.afterAll(async ({ playwright }) => {
    // Teardown: eliminar el usuario y el perfil de prueba
    const request = await playwright.request.newContext();
    const token = await apiLogin(request, testUsers.valid.username, testUsers.valid.password);
    await apiDeleteUserByUsername(request, token, noJmxUser);
    await apiDeleteProfile(request, token, profileId);
    await request.dispose();
  });

  test.describe('con JMX_VIEWER_READ', () => {
    test.beforeEach(async ({ page }) => {
      const loginPage = new LoginPage(page);
      await loginPage.goto();
      await loginPage.loginAndWaitForDashboard(testUsers.valid.username, testUsers.valid.password);
    });

    test('TC-JMX-01 should show the menu entry and open the viewer from it', async ({ page }) => {
      const jmx = new JmxViewerPage(page);

      await jmx.expandAdministrationMenu();
      await expect(jmx.menuEntry).toBeVisible();
      await jmx.menuEntry.click();

      await expect(page).toHaveURL(/\/administration\/jmx-viewer$/);
      await expect(jmx.search).toBeVisible();
      await expect(jmx.selectHint).toBeVisible();
    });

    test('TC-JMX-03 should open java.lang and query the Memory MBean', async ({ page }) => {
      const jmx = new JmxViewerPage(page);
      await jmx.goto();

      // 3.2: al expandir el dominio aparecen sus MBeans
      await jmx.domain('java.lang').click();
      await expect(jmx.domain('java.lang')).toHaveAttribute('aria-expanded', 'true');
      await expect(jmx.mbean('java.lang:type=Memory')).toBeVisible();

      // 4.2: el detalle muestra la tabla de atributos con nombre, tipo, valor y escribible
      await jmx.mbean('java.lang:type=Memory').click();
      await expect(jmx.detailObjectName).toHaveText('java.lang:type=Memory');
      await expect(jmx.detailClassName).not.toBeEmpty();
      await expect(jmx.attributesTable).toBeVisible();
      await expect(jmx.attributesTable.getByRole('columnheader')).toHaveCount(4);
      await expect(jmx.attribute('HeapMemoryUsage')).toBeVisible();
      await expect(jmx.attribute('HeapMemoryUsage')).not.toHaveText('');
      await expect(jmx.attribute('Verbose')).toBeVisible();

      // Las operaciones solo se listan: no hay controles para invocarlas
      await expect(jmx.operations).toBeVisible();
      await expect(jmx.operations.getByRole('button')).toHaveCount(0);
    });

    test('TC-JMX-05 should stack the tree and the detail on a mobile viewport', async ({ page }) => {
      await page.setViewportSize({ width: 375, height: 812 });
      const jmx = new JmxViewerPage(page);
      await jmx.goto();
      await jmx.openMBean('java.lang', 'java.lang:type=Memory');

      const treeBox = await jmx.tree.boundingBox();
      const detailBox = await jmx.detail.boundingBox();
      expect(treeBox).not.toBeNull();
      expect(detailBox).not.toBeNull();

      // Vistas apiladas: el detalle queda debajo del árbol y ambos usan el mismo ancho
      expect(detailBox!.y).toBeGreaterThanOrEqual(treeBox!.y + treeBox!.height - 1);
      expect(Math.abs(detailBox!.x - treeBox!.x)).toBeLessThanOrEqual(2);
      expect(treeBox!.width).toBeGreaterThan(300);
      expect(detailBox!.width).toBeGreaterThan(300);

      // Sin desbordamiento horizontal de la página
      const overflow = await page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      );
      expect(overflow).toBeLessThanOrEqual(1);
    });

    test('TC-JMX-06 should expose an accessible tree, table and keyboard navigation', async ({ page }) => {
      const jmx = new JmxViewerPage(page);
      await jmx.goto();

      // Buscador con etiqueta asociada y árbol con nombre accesible
      await expect(page.getByRole('searchbox', { name: /.+/ })).toBeVisible();
      await expect(jmx.tree).toHaveAttribute('aria-label', /.+/);

      // Navegación con teclado: un único elemento del árbol está en el orden de tabulación
      await expect(jmx.tree.locator('[role="treeitem"][tabindex="0"]')).toHaveCount(1);
      const domain = jmx.domain('java.lang');
      await domain.focus();
      await page.keyboard.press('Enter');
      await expect(domain).toHaveAttribute('aria-expanded', 'true');
      // Los MBeans del dominio se cargan al expandir: esperar a que existan antes de navegar
      await expect(jmx.mbean('java.lang:type=Memory')).toBeVisible();
      await page.keyboard.press('ArrowDown');
      await expect(jmx.tree.locator('[role="treeitem"]:focus')).toHaveAttribute('aria-level', '2');
      await page.keyboard.press('Enter');
      await expect(jmx.detail).toBeVisible();

      // Región de detalle anunciada y tabla con caption y cabeceras con scope
      await expect(page.locator('[aria-live="polite"]').filter({ has: jmx.detail })).toHaveCount(1);
      await expect(jmx.attributesTable.locator('caption')).not.toBeEmpty();
      await expect(jmx.attributesTable.locator('thead th[scope="col"]')).toHaveCount(4);
      await expect(jmx.attributesTable.locator('tbody th[scope="row"]').first()).toBeVisible();

      // Todos los botones y enlaces visibles tienen nombre accesible
      const unnamed = await page.evaluate(() =>
        Array.from(document.querySelectorAll<HTMLElement>('button, a[href]'))
          .filter((el) => el.offsetParent !== null)
          .filter(
            (el) =>
              !(el.textContent ?? '').trim() &&
              !el.getAttribute('aria-label') &&
              !el.getAttribute('aria-labelledby') &&
              !el.getAttribute('title'),
          ).length,
      );
      expect(unnamed).toBe(0);
    });
  });

  test.describe('sin JMX_VIEWER_READ', () => {
    test.beforeEach(async ({ page }) => {
      const loginPage = new LoginPage(page);
      await loginPage.goto();
      // Este perfil solo tiene USER_READ: tras el login puede aterrizar en /forbidden,
      // por lo que no se espera /dashboard.
      await loginPage.login(noJmxUser, password);
      await page.waitForURL((url) => !url.pathname.endsWith('/login'));
    });

    test('TC-JMX-02 should hide the menu entry', async ({ page }) => {
      const jmx = new JmxViewerPage(page);

      await page.goto('/administration/security/users');
      await jmx.expandAdministrationMenu();

      // La sección Administración es visible (USER_READ) pero sin la entrada JMX
      await expect(jmx.menuSection).toBeVisible();
      await expect(jmx.menuEntry).toHaveCount(0);
    });

    test('TC-JMX-04 should redirect a direct access to the forbidden page', async ({ page }) => {
      await page.goto(JMX_VIEWER_PATH);

      await expect(page).toHaveURL(/\/forbidden$/);
      await expect(page.getByTestId('link-go-dashboard')).toBeVisible();
      await expect(page.getByTestId('jmx-search')).toHaveCount(0);
    });
  });
});
