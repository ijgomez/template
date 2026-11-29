import { Component, ChangeDetectionStrategy, inject, signal, OnInit } from '@angular/core';
import { TranslatePipe } from '@ngx-translate/core';
import { Router } from '@angular/router';

import { AuthService } from '../../../../core/services/auth.service';
import { NotificationService } from '../../../../core/services/notification.service';
import { ReportService } from '../../../../core/services/report.service';
import { Report } from '../../../../core/models/report.model';
import { UserDTO } from '../../../../core/models/user.model';
import { UserFormComponent } from '../user-form/user-form.component';
import { UserMeService } from '../../services/user-me.service';
import { UpdateProfileRequest, UserProfile } from '../../models/user-me.model';

/**
 * User Profile page.
 * Reuses the unified user form in read-only mode for "Mi perfil".
 */
@Component({
  selector: 'app-user-me',
  standalone: true,
  imports: [TranslatePipe, UserFormComponent],
  templateUrl: './user-me.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class UserMeComponent implements OnInit {
  private readonly router = inject(Router);
  private readonly authService = inject(AuthService);
  private readonly userMeService = inject(UserMeService);
  private readonly reportService = inject(ReportService);
  private readonly notificationService = inject(NotificationService);

  readonly loading = signal(true);
  readonly saving = signal(false);
  readonly mode = signal<'view' | 'edit'>('view');
  readonly profileUser = signal<UserDTO>(this.emptyUser());
  /** Reports visible to the current user (GET /api/v1/reports), independent of UserDTO. */
  readonly visibleReports = signal<Report[]>([]);

  ngOnInit(): void {
    this.loadProfileContext();
    this.loadVisibleReports();
  }

  onEdit(): void {
    this.mode.set('edit');
  }

  onBack(): void {
    this.router.navigate(['/dashboard']);
  }

  onCancel(): void {
    if (this.mode() === 'edit') {
      this.mode.set('view');
    } else {
      this.onBack();
    }
  }

  onSave(user: UserDTO): void {
    this.saving.set(true);
    const progressId = this.notificationService.showProgress('notification.update.progress');

    const payload: UpdateProfileRequest = {
      nombre: user.firstName ?? '',
      apellidos: user.lastName ?? '',
      email: user.email ?? '',
    };

    this.userMeService.updateProfile(payload).subscribe({
      next: (profile) => {
        this.patchEditableFields(profile);
        this.saving.set(false);
        this.mode.set('view');
        this.notificationService.updateToSuccess(progressId, 'notification.update.success');
      },
      error: () => {
        this.saving.set(false);
        this.notificationService.updateToError(progressId, 'notification.update.error');
      },
    });
  }

  private loadVisibleReports(): void {
    this.reportService.findUserReports().subscribe({
      next: (reports) => this.visibleReports.set(reports),
      error: () => this.visibleReports.set([]),
    });
  }

  private loadProfileContext(): void {
    this.userMeService.getProfile().subscribe({
      next: (profile) => {
        this.patchEditableFields(profile);
        this.profileUser.set(this.toUserDto(profile));
        this.loading.set(false);
      },
      error: () => {
        this.loading.set(false);
        this.notificationService.showError('profile.load.error');
      },
    });
  }

  private patchEditableFields(profile: UserProfile): void {
    this.profileUser.update((user) => ({
      ...user,
      username: profile.username,
      firstName: profile.nombre ?? null,
      lastName: profile.apellidos ?? null,
      email: profile.email ?? null,
      lastAccess: profile.lastAccess,
    }));
  }

  private toUserDto(profile: UserProfile): UserDTO {
    return {
      id: null,
      username: profile.username,
      password: '',
      firstName: profile.nombre ?? null,
      lastName: profile.apellidos ?? null,
      email: profile.email ?? null,
      profileId: null,
      profileName: this.authService.getCurrentUser()?.profile,
      lastAccess: profile.lastAccess,
      createdAt: null,
      lastModifiedAt: null,
      locked: false,
    };
  }

  private emptyUser(): UserDTO {
    return {
      id: null,
      username: '',
      password: '',
      firstName: null,
      lastName: null,
      email: null,
      profileId: null,
      profileName: undefined,
      lastAccess: null,
      createdAt: null,
      lastModifiedAt: null,
      locked: false,
    };
  }
}
