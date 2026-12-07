import { test, expect } from '../../fixtures/test';

import {
  API_URL,
  PROFILES_PATH,
  apiCreateProfile,
  apiCreateUser,
  apiDeleteProfile,
  apiDeleteUserByUsername,
  apiFindActionIds,
  apiGetProfile,
  apiLogin,
  authHeaders,
} from '../../fixtures/api-client';
import { buildNewProfile, testUsers } from '../../fixtures/test-data';
import { LoginPage } from '../../pages/login.page';
import { ProfilesPage } from '../../pages/profiles.page';

test.describe.serial('Profiles management', () => {
  test.beforeEach(async ({ page }) => {
    const loginPage = new LoginPage(page);
    await loginPage.goto();
    await loginPage.loginAndWaitForDashboard(testUsers.valid.username, testUsers.valid.password);
  });

  test('TC-PRO-01 should list profiles', async ({ page }) => {
    const profilesPage = new ProfilesPage(page);
    await profilesPage.goto();

    await expect(profilesPage.table).toBeVisible();
    await expect(profilesPage.rows.first()).toBeVisible();
    expect(await profilesPage.rows.count()).toBeGreaterThan(0);
    await expect(profilesPage.filterForm).toBeVisible();
    await expect(profilesPage.createButton).toBeVisible();
  });

  test('TC-PRO-02 should filter profiles by name', async ({ page }) => {
    const profilesPage = new ProfilesPage(page);
    await profilesPage.goto();

    const newProfile = buildNewProfile();
    await profilesPage.openCreateForm();
    await profilesPage.createProfile(newProfile);

    await profilesPage.searchByName(newProfile.name);
    await expect(profilesPage.rows.first()).toBeVisible();
    await expect(profilesPage.rows.first()).toContainText(newProfile.name);

    await profilesPage.clearFilters();
    await expect(profilesPage.rows.first()).toBeVisible();
  });

  test('TC-PRO-03 should create a new profile', async ({ page }) => {
    const profilesPage = new ProfilesPage(page);
    await profilesPage.goto();

    const newProfile = buildNewProfile();
    await profilesPage.openCreateForm();
    await profilesPage.createProfile(newProfile);

    await profilesPage.searchByName(newProfile.name);
    await expect(profilesPage.rows.first()).toContainText(newProfile.name);
  });

  test('TC-PRO-04 should edit an existing profile', async ({ page }) => {
    const profilesPage = new ProfilesPage(page);
    await profilesPage.goto();

    const newProfile = buildNewProfile();
    await profilesPage.openCreateForm();
    await profilesPage.createProfile(newProfile);

    const updatedName = `${newProfile.name} Updated`;
    await profilesPage.searchByName(newProfile.name);
    await profilesPage.openEditForm(newProfile.name);
    await profilesPage.saveEdit({ name: updatedName, description: 'Perfil actualizado por E2E' });

    await profilesPage.searchByName(updatedName);
    await expect(profilesPage.rows.first()).toContainText(updatedName);
  });

  test('TC-PRO-05 should delete a profile', async ({ page }) => {
    const profilesPage = new ProfilesPage(page);
    await profilesPage.goto();

    const newProfile = buildNewProfile();
    await profilesPage.openCreateForm();
    await profilesPage.createProfile(newProfile);

    await profilesPage.searchByName(newProfile.name);
    await profilesPage.deleteProfile(newProfile.name);

    await profilesPage.searchByName(newProfile.name);
    await expect(profilesPage.rows).toHaveCount(0);
  });

  test('TC-PRO-08 should export profiles to CSV', async ({ page }) => {
    const profilesPage = new ProfilesPage(page);
    await profilesPage.goto();

    const download = await profilesPage.exportCsv();
    expect(download.suggestedFilename()).toMatch(/^profiles_\d{4}-\d{2}-\d{2}\.csv$/);
  });
});

test.describe.serial('Profiles reports assignment', () => {
  const suffix = Date.now().toString().slice(-8);
  let adminToken: string;
  const profileIds: number[] = [];

  test.beforeAll(async ({ playwright }) => {
    const request = await playwright.request.newContext();
    adminToken = await apiLogin(request, testUsers.valid.username, testUsers.valid.password);
    await request.dispose();
  });

  test.afterAll(async ({ playwright }) => {
    const request = await playwright.request.newContext();
    for (const profileId of profileIds) {
      await apiDeleteProfile(request, adminToken, profileId);
    }
    await request.dispose();
  });

  test.beforeEach(async ({ page }) => {
    const loginPage = new LoginPage(page);
    await loginPage.goto();
    await loginPage.loginAndWaitForDashboard(testUsers.valid.username, testUsers.valid.password);
  });

  test('TC-PRO-12 should assign one or more reports to a profile', async ({ page, request }) => {
    // Arrange
    const profilesPage = new ProfilesPage(page);
    await profilesPage.goto();
    const newProfile = buildNewProfile();

    // Act
    await profilesPage.openCreateForm();
    await profilesPage.createProfile({ ...newProfile, reportIndexes: [0, 1] });
    await profilesPage.searchByName(newProfile.name);
    await profilesPage.openEditForm(newProfile.name);

    // Assert
    await expect(profilesPage.selectedReportItems()).toHaveCount(2);
    await expect(profilesPage.selectedReportItems().first()).toBeVisible();
    await expect(profilesPage.selectedReportItems().nth(1)).toBeVisible();

    // Cleanup: se elimina por API para no dejar datos residuales
    const list = await request.get(`${API_URL}${PROFILES_PATH}`, {
      headers: authHeaders(adminToken),
      params: { name: newProfile.name, page: 0, size: 10 },
    });
    const body = (await list.json()) as { content?: { id: number; name: string }[] };
    const created = body.content?.find((profile) => profile.name === newProfile.name);
    if (created) {
      profileIds.push(created.id);
    }
  });

  test('TC-PRO-13 should replace and remove the reports of a profile', async ({ request }) => {
    // Arrange: perfil con el informe 1
    const profileId = await apiCreateProfile(request, adminToken, `e2e_prof_rep_${suffix}`, ['PROFILE_READ'], [1]);
    profileIds.push(profileId);
    const created = await apiGetProfile(request, adminToken, profileId);
    expect(created.reportIds).toEqual([1]);

    // Act: se vacía la lista de informes
    const response = await request.put(`${API_URL}${PROFILES_PATH}/${profileId}`, {
      headers: authHeaders(adminToken),
      data: {
        id: profileId,
        name: created.name,
        description: created.description,
        actionIds: created.actionIds,
        reportIds: [],
      },
    });

    // Assert
    expect(response.status()).toBe(200);
    const updated = await apiGetProfile(request, adminToken, profileId);
    expect(updated.reportIds).toEqual([]);
  });

  test('TC-PRO-14 should reject duplicate or unknown reports in a profile', async ({ request }) => {
    // Arrange
    const actionIds = await apiFindActionIds(request, adminToken, ['PROFILE_READ']);
    const send = (reportIds: number[]) =>
      request.post(`${API_URL}${PROFILES_PATH}`, {
        headers: authHeaders(adminToken),
        data: { id: null, name: `e2e_prof_bad_${suffix}`, description: null, actionIds, reportIds },
      });

    // Act + Assert
    expect((await send([1, 1])).status()).toBe(400);
    expect((await send([999999999])).status()).toBe(404);
  });
});

test.describe.serial('Profiles segregation of duties', () => {
  const suffix = Date.now().toString().slice(-8);
  const password = 'Test1234!';
  // Perfil con permiso de escritura pero SIN PROFILE_GRANT: puede administrar
  // perfiles, pero no debe poder concederles acciones.
  const writerUser = `e2e_prof_writer_${suffix}`;
  const writerProfileName = `e2e_prof_writer_${suffix}`;
  const profileIds: number[] = [];

  let adminToken: string;
  let writerToken: string;
  let writerProfileId: number;
  let writerProfileNameValue: string;
  let writerProfileDescription: string | null;
  let writerProfileActionIds: number[];
  let otherActionId: number;

  test.beforeAll(async ({ playwright }) => {
    // Setup: un perfil de escritura sin PROFILE_GRANT y un usuario con ese perfil,
    // creados por el administrador (que sí tiene PROFILE_GRANT).
    const request = await playwright.request.newContext();
    adminToken = await apiLogin(request, testUsers.valid.username, testUsers.valid.password);

    writerProfileId = await apiCreateProfile(request, adminToken, writerProfileName, [
      'PROFILE_READ',
      'PROFILE_WRITE',
    ]);
    profileIds.push(writerProfileId);

    const writerProfile = await apiGetProfile(request, adminToken, writerProfileId);
    writerProfileNameValue = writerProfile.name;
    writerProfileDescription = writerProfile.description;
    writerProfileActionIds = writerProfile.actionIds;

    // Acción distinta de las que ya tiene el perfil, para forzar un cambio de acciones.
    otherActionId = (await apiFindActionIds(request, adminToken, ['USER_READ']))[0];

    await apiCreateUser(request, adminToken, { username: writerUser, password, profileId: writerProfileId });
    writerToken = await apiLogin(request, writerUser, password);
    await request.dispose();
  });

  test.afterAll(async ({ playwright }) => {
    // Teardown: eliminar el usuario y los perfiles de prueba
    const request = await playwright.request.newContext();
    await apiDeleteUserByUsername(request, adminToken, writerUser);
    for (const profileId of profileIds) {
      await apiDeleteProfile(request, adminToken, profileId);
    }
    await request.dispose();
  });

  test('TC-PRO-10 should forbid creating a profile with actions without PROFILE_GRANT', async ({ request }) => {
    // Arrange: token con PROFILE_WRITE pero sin PROFILE_GRANT (paso 1)
    // Act
    const response = await request.post(`${API_URL}${PROFILES_PATH}`, {
      headers: authHeaders(writerToken),
      data: {
        id: null,
        name: `e2e_prof_denied_${suffix}`,
        description: 'Alta denegada por segregación de funciones',
        actionIds: [otherActionId],
      },
    });

    // Assert
    expect(response.status()).toBe(403);
  });

  test('TC-PRO-10 should forbid changing the actions of a profile without PROFILE_GRANT', async ({ request }) => {
    // Arrange: se intenta reemplazar las acciones del perfil por otra distinta (paso 2)
    // Act
    const response = await request.put(`${API_URL}${PROFILES_PATH}/${writerProfileId}`, {
      headers: authHeaders(writerToken),
      data: {
        id: writerProfileId,
        name: writerProfileNameValue,
        description: writerProfileDescription,
        actionIds: [otherActionId],
      },
    });

    // Assert
    expect(response.status()).toBe(403);
  });

  test('TC-PRO-10 should allow editing a profile without changing its actions', async ({ request }) => {
    // Arrange: mismos actionIds, solo cambia la descripción (paso 3)
    // Act
    const response = await request.put(`${API_URL}${PROFILES_PATH}/${writerProfileId}`, {
      headers: authHeaders(writerToken),
      data: {
        id: writerProfileId,
        name: writerProfileNameValue,
        description: 'Descripción editada sin tocar las acciones',
        actionIds: writerProfileActionIds,
      },
    });

    // Assert
    expect(response.status()).toBe(200);
    const updated = (await response.json()) as { description: string; actionIds: number[] };
    expect(updated.description).toBe('Descripción editada sin tocar las acciones');
    expect([...updated.actionIds].sort((a, b) => a - b)).toEqual(
      [...writerProfileActionIds].sort((a, b) => a - b),
    );
  });

  test('TC-PRO-10 should allow creating a profile with actions when PROFILE_GRANT is present', async ({
    request,
  }) => {
    // Arrange: el administrador sí tiene PROFILE_GRANT (paso 4)
    // Act: `apiCreateProfile` exige el 201 en el alta
    const createdProfileId = await apiCreateProfile(request, adminToken, `e2e_prof_granted_${suffix}`, [
      'USER_READ',
    ]);
    profileIds.push(createdProfileId);

    // Assert: el perfil se ha creado con la acción indicada
    const created = await apiGetProfile(request, adminToken, createdProfileId);
    expect(created.actionIds).toEqual([otherActionId]);
  });

  test('TC-PRO-15 should forbid changing the reports of a profile without PROFILE_GRANT', async ({ request }) => {
    // Arrange: mismas acciones, pero se añade un informe
    // Act
    const response = await request.put(`${API_URL}${PROFILES_PATH}/${writerProfileId}`, {
      headers: authHeaders(writerToken),
      data: {
        id: writerProfileId,
        name: writerProfileNameValue,
        description: writerProfileDescription,
        actionIds: writerProfileActionIds,
        reportIds: [1],
      },
    });

    // Assert
    expect(response.status()).toBe(403);
  });
});
