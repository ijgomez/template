import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { NgForm } from '@angular/forms';
import { provideTranslateService } from '@ngx-translate/core';
import { of } from 'rxjs';

import { ProfileFormComponent } from './profile-form.component';
import { Profile } from '../../models/profile.model';
import { ProfileService } from '../../../../core/services/profile.service';
import { AuthService } from '../../../../core/services/auth.service';
import { ReportService } from '../../../../core/services/report.service';

describe('ProfileFormComponent', () => {
  let component: ProfileFormComponent;
  let fixture: ComponentFixture<ProfileFormComponent>;
  const profileServiceMock = { findByCriteria: vi.fn(), findAllActions: vi.fn() };
  const reportServiceMock = { findAll: vi.fn(), search: vi.fn() };
  const authServiceMock = { hasAction: vi.fn() };

  beforeEach(() => {
    reportServiceMock.findAll.mockReset();
    reportServiceMock.findAll.mockReturnValue(of([{ id: 10, name: 'Sales' }, { id: 11, name: 'Stock' }]));
    reportServiceMock.search.mockReset();
    reportServiceMock.search.mockReturnValue(of({ content: [], totalElements: 0 }));
    authServiceMock.hasAction.mockReset();
    authServiceMock.hasAction.mockReturnValue(true);
    profileServiceMock.findByCriteria.mockReset();
    profileServiceMock.findByCriteria.mockReturnValue(of({ content: [] }));
    profileServiceMock.findAllActions.mockReset();
    profileServiceMock.findAllActions.mockReturnValue(of({ content: [] }));
  });

  const buildProfile = (overrides: Partial<Profile> = {}): Profile => ({
    id: 1,
    name: 'Administrador',
    description: 'Perfil de administración',
    actions: [],
    ...overrides,
  });

  /**
   * Marks the named control as touched + dirty through Angular's forms API
   * (robust against one-way [ngModel] + signal rebinding) and refreshes the view.
   */
  async function touchControl(name: string) {
    await fixture.whenStable();
    fixture.detectChanges();
    const form = fixture.debugElement.query(By.directive(NgForm)).injector.get(NgForm);
    const control = form.controls[name];
    control.markAsTouched();
    control.markAsDirty();
    control.updateValueAndValidity();
    fixture.detectChanges();
  }

  async function setup(mode: 'create' | 'edit' | 'view' = 'create', profile: Profile = buildProfile(), actionIds: number[] = [1, 2], reportIds: number[] = []): Promise<void> {
    await TestBed.configureTestingModule({
      imports: [ProfileFormComponent],
      providers: [
        provideTranslateService({ lang: 'en', fallbackLang: 'en' }),
        { provide: ProfileService, useValue: profileServiceMock },
        { provide: ReportService, useValue: reportServiceMock },
        { provide: AuthService, useValue: authServiceMock },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(ProfileFormComponent);
    component = fixture.componentInstance;
    fixture.componentRef.setInput('mode', mode);
    fixture.componentRef.setInput('profile', profile);
    fixture.componentRef.setInput('actionIds', actionIds);
    fixture.componentRef.setInput('reportIds', reportIds);
    fixture.detectChanges();
  }

  describe('name uniqueness', () => {
    it('should flag an existing name in create mode and block save', async () => {
      await setup('create', buildProfile({ id: null, name: '' }), []);
      profileServiceMock.findByCriteria.mockReturnValue(of({ content: [buildProfile({ id: 5, name: 'Operador' })] }));

      component.updateField('name', 'Operador');

      expect(component.nameExistsError()).not.toBe('');
      expect(component.isSaveDisabled()).toBe(true);
    });

    it('should ignore partial matches', async () => {
      await setup('create', buildProfile({ id: null, name: '' }), []);
      profileServiceMock.findByCriteria.mockReturnValue(of({ content: [buildProfile({ id: 5, name: 'Operador2' })] }));

      component.updateField('name', 'Operador');

      expect(component.nameExistsError()).toBe('');
    });

    it('should ignore the profile being edited but flag other profiles in edit mode', async () => {
      await setup('edit', buildProfile({ id: 1, name: 'Administrador' }), []);
      profileServiceMock.findByCriteria.mockReturnValue(of({ content: [buildProfile({ id: 1, name: 'Auditor' })] }));
      component.updateField('name', 'Auditor');
      expect(component.nameExistsError()).toBe('');

      profileServiceMock.findByCriteria.mockReturnValue(of({ content: [buildProfile({ id: 2, name: 'Auditor' })] }));
      component.updateField('name', 'Auditor');
      expect(component.nameExistsError()).not.toBe('');
    });
  });

  it('should sync profile data when input changes in edit mode', async () => {
    await setup('edit', buildProfile({ id: 10, name: 'Auditor', description: 'Auditoría' }), [9, 8]);

    fixture.componentRef.setInput('profile', buildProfile({ id: 10, name: 'Consultor', description: 'Consultoría' }));
    fixture.componentRef.setInput('actionIds', [7]);
    fixture.detectChanges();

    expect(component.formProfile().name).toBe('Consultor');
    expect(component.selectedActionIds()).toEqual([7]);
  });

  it('should disable save when the required profile name is empty', async () => {
    await setup('create', buildProfile({ name: '' }), []);

    expect(component.isSaveDisabled()).toBe(true);

    component.updateField('name', '   ');
    expect(component.isSaveDisabled()).toBe(true);

    component.updateField('name', 'Operador');
    expect(component.isSaveDisabled()).toBe(false);
  });

  it('should emit the form payload and keep the selected action ids in sync on submit', async () => {
    await setup('create', buildProfile({ name: 'Gestor', description: 'Gestión' }), [2, 4]);
    const saveSpy = vi.fn();
    component.save.subscribe(saveSpy);

    component.updateField('description', 'Nueva descripción');
    component.selectedActionIds.set([8, 9]);
    component.selectedReportIds.set([10, 11]);
    component.onSubmit();

    expect(saveSpy).toHaveBeenCalledWith({
      profile: expect.objectContaining({ name: 'Gestor', description: 'Nueva descripción' }),
      actionIds: [8, 9],
      reportIds: [10, 11],
    });
  });

  describe('reports section', () => {
    const addBtn = () => fixture.nativeElement.querySelector('[data-testid="profile-reports-btn-add"]');
    const removeBtn = () => fixture.nativeElement.querySelector('[data-testid="profile-reports-btn-remove-0"]');

    it('should render the section with the received reportIds in edit mode', async () => {
      await setup('edit', buildProfile(), [], [10, 11]);
      await fixture.whenStable();
      fixture.detectChanges();
      expect(fixture.nativeElement.querySelector('[data-testid="profile-reports"]')).toBeTruthy();
      expect(component.selectedReportIds()).toEqual([10, 11]);
      expect(fixture.nativeElement.querySelector('[data-testid="profile-reports-item-0"]')).toBeTruthy();
    });

    it('should show add and remove with PROFILE_GRANT in edit mode', async () => {
      await setup('edit', buildProfile(), [], [10]);
      await fixture.whenStable();
      fixture.detectChanges();
      expect(component.canEditReports()).toBe(true);
      expect(addBtn()).toBeTruthy();
      expect(removeBtn()).toBeTruthy();
    });

    it('should hide add and remove without PROFILE_GRANT', async () => {
      authServiceMock.hasAction.mockReturnValue(false);
      await setup('edit', buildProfile(), [], [10]);
      await fixture.whenStable();
      fixture.detectChanges();
      expect(component.canEditReports()).toBe(false);
      expect(fixture.nativeElement.querySelector('[data-testid="profile-reports"]')).toBeTruthy();
      expect(addBtn()).toBeNull();
      expect(removeBtn()).toBeNull();
    });

    it('should hide add and remove in readonly mode even with PROFILE_GRANT', async () => {
      await setup('view', buildProfile(), [], [10]);
      await fixture.whenStable();
      fixture.detectChanges();
      expect(component.canEditReports()).toBe(false);
      expect(fixture.nativeElement.querySelector('[data-testid="profile-reports"]')).toBeTruthy();
      expect(addBtn()).toBeNull();
      expect(removeBtn()).toBeNull();
    });
  });

  it('should emit cancel, edit and delete actions in readonly mode and ignore direct edits', async () => {
    const cancelSpy = vi.fn();
    const editSpy = vi.fn();
    const deleteSpy = vi.fn();

    await setup('view', buildProfile({ id: 12, name: 'Auditor', description: 'Auditoría', createdAt: '2026-01-01T00:00:00Z', lastModifiedAt: '2026-01-02T00:00:00Z' }), [3]);
    fixture.componentRef.setInput('canWrite', true);
    fixture.detectChanges();

    component.cancelled.subscribe(cancelSpy);
    component.edit.subscribe(editSpy);
    component.delete.subscribe(deleteSpy);

    component.updateField('name', 'Cambiado');
    expect(component.formProfile().name).toBe('Auditor');

    const editButton = fixture.nativeElement.querySelector('[data-testid="profile-form-btn-edit"]');
    const deleteButton = fixture.nativeElement.querySelector('[data-testid="profile-form-btn-delete"]');
    const backButton = fixture.nativeElement.querySelector('[data-testid="profile-form-btn-back"]');

    expect(editButton).toBeTruthy();
    expect(deleteButton).toBeTruthy();
    expect(backButton).toBeTruthy();

    editButton.click();
    deleteButton.click();
    backButton.click();
    fixture.detectChanges();

    expect(editSpy).toHaveBeenCalledWith(expect.objectContaining({ id: 12, name: 'Auditor' }));
    expect(deleteSpy).toHaveBeenCalledWith(expect.objectContaining({ id: 12, name: 'Auditor' }));
    expect(cancelSpy).toHaveBeenCalledTimes(1);
  });

  it('should return the expected CSS classes for action types', async () => {
    await setup('edit', buildProfile());

    expect(component.getActionTypeBadgeClass('READ')).toBe('bg-info-subtle text-info');
    expect(component.getActionTypeBadgeClass('WRITE')).toBe('bg-warning-subtle text-warning');
    expect(component.getActionTypeBadgeClass('DELETE')).toBe('bg-danger-subtle text-danger');
    expect(component.getActionTypeBadgeClass('OTHER')).toBe('bg-secondary-subtle text-secondary');
  });

  describe('inline validation errors (accessibility)', () => {
    it('should show an inline required error for an empty name, linked via aria-describedby', async () => {
      await setup('create', buildProfile({ name: '' }), []);
      await touchControl('profileName');

      const el: HTMLElement = fixture.nativeElement;
      const input = el.querySelector<HTMLInputElement>('[data-testid="input-name"]');
      const error = el.querySelector<HTMLElement>('[data-testid="error-name"]');
      expect(error).toBeTruthy();
      expect(error?.id).toBe('profileName-error');
      expect(input?.getAttribute('aria-describedby')).toBe('profileName-error');
      expect(input?.getAttribute('aria-invalid')).toBe('true');
    });

    it('should NOT render an error nor aria-describedby when the name is valid', async () => {
      await setup('edit', buildProfile({ name: 'Operador' }));
      const el: HTMLElement = fixture.nativeElement;
      const input = el.querySelector<HTMLInputElement>('[data-testid="input-name"]');

      expect(el.querySelector('[data-testid="error-name"]')).toBeNull();
      expect(input?.getAttribute('aria-describedby')).toBeNull();
    });
  });

  describe('error summary (accessibility)', () => {
    it('should not render the summary before a submit is attempted', async () => {
      await setup('create', buildProfile({ name: '' }), []);
      expect(fixture.nativeElement.querySelector('[data-testid="error-summary"]')).toBeNull();
    });

    it('should list the name error and move focus to the summary after a failed submit', async () => {
      await setup('create', buildProfile({ name: '' }), []);

      component.onSubmit();
      await fixture.whenStable();
      fixture.detectChanges();

      const el: HTMLElement = fixture.nativeElement;
      const summary = el.querySelector<HTMLElement>('[data-testid="error-summary"]');
      expect(summary).toBeTruthy();
      expect(summary?.getAttribute('role')).toBe('alert');
      expect(summary?.getAttribute('tabindex')).toBe('-1');

      const link = summary?.querySelector<HTMLAnchorElement>('a.alert-link');
      expect(link?.getAttribute('href')).toBe('#profileName');

      expect(summary).toBe(document.activeElement);
    });

    it('should NOT render the summary when the submit is valid', async () => {
      await setup('create', buildProfile({ name: 'Operador' }), []);
      const spy = vi.fn();
      component.save.subscribe(spy);

      component.onSubmit();
      fixture.detectChanges();

      expect(spy).toHaveBeenCalledTimes(1);
      expect(fixture.nativeElement.querySelector('[data-testid="error-summary"]')).toBeNull();
    });
  });
});
