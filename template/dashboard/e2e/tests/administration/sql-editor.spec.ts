import { test, expect } from '../../fixtures/test';
import { testUsers } from '../../fixtures/test-data';
import { LoginPage } from '../../pages/login.page';
import { SqlEditorPage } from '../../pages/sql-editor.page';

test.describe.serial('SQL editor', () => {
  test.beforeEach(async ({ page }) => {
    const loginPage = new LoginPage(page);
    await loginPage.goto();
    await loginPage.loginAndWaitForDashboard(testUsers.valid.username, testUsers.valid.password);
  });

  test('TC-SQL-01 should execute a SELECT and show a result table', async ({ page }) => {
    const sqlEditor = new SqlEditorPage(page);
    await sqlEditor.goto();

    await sqlEditor.execute('SELECT 1 AS one, 2 AS two');

    await expect(sqlEditor.result(1)).toBeVisible();
    await expect(sqlEditor.resultTable(1)).toBeVisible();
    await expect(sqlEditor.result(1)).toContainText('one');
    await expect(sqlEditor.result(1)).toContainText('two');
  });

  test('TC-SQL-02 should execute an UPDATE and show a text result', async ({ page }) => {
    const sqlEditor = new SqlEditorPage(page);
    await sqlEditor.goto();

    // WHERE falso: valida la ruta de sentencias de modificación sin alterar datos.
    await sqlEditor.execute('UPDATE profile SET id = id WHERE 1 = 0');

    await expect(sqlEditor.resultText(1)).toBeVisible();
    await expect(sqlEditor.resultText(1)).not.toHaveValue('');
    await expect(sqlEditor.resultTable(1)).toHaveCount(0);
  });

  test('TC-SQL-03 should reload and re-execute a statement from history', async ({ page }) => {
    const sqlEditor = new SqlEditorPage(page);
    await sqlEditor.goto();

    const marker = `e2e_${Date.now()}`;
    const sql = `SELECT 1 AS ${marker}`;
    await sqlEditor.execute(sql);
    const id = await sqlEditor.historyIdByText(marker);

    // Cargar: el SQL vuelve al editor sin ejecutarse.
    await sqlEditor.clearButton.click();
    await expect(sqlEditor.input).toHaveValue('');
    await sqlEditor.historyLoadButton(id).click();
    await expect(sqlEditor.input).toHaveValue(sql);

    // Ejecutar: reejecuta directamente desde el histórico.
    await sqlEditor.clearButton.click();
    await sqlEditor.historyRunButton(id).click();
    await expect(sqlEditor.input).toHaveValue(sql);
    await expect(sqlEditor.resultTable(1)).toBeVisible();
    await expect(sqlEditor.result(1)).toContainText(marker);
  });
});
