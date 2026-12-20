import { Routes } from '@angular/router';
import { actionGuard } from '../../core/guards/action.guard';
import { ReportListComponent } from './pages/report-list/report-list.component';
export const REPORTS_ROUTES: Routes = [
  {
    path: ':id/definition',
    loadComponent: () =>
      import('./pages/report-definition-form/report-definition-form.component').then((m) => m.ReportDefinitionFormComponent),
    canActivate: [actionGuard],
    data: { actions: ['REPORT_DEFINITION_WRITE'] },
  },
  {
    path: ':id',
    component: ReportListComponent,
  },
  {
    path: '',
    redirectTo: '/dashboard',
    pathMatch: 'full',
  },
];
