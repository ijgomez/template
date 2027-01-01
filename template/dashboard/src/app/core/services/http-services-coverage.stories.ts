import { HttpClient } from '@angular/common/http';
import { Component, Injectable, inject } from '@angular/core';
import { applicationConfig, type Meta, type StoryObj } from '@storybook/angular-vite';
import { of, throwError } from 'rxjs';
import { expect, userEvent, within } from 'storybook/test';
import { AuthService } from './auth.service';
import { ClusterService } from './cluster.service';
import { DateService } from './date.service';
import { InterfaceService } from './interface.service';

const csvOptions = { lang: 'es', timeZone: 'Europe/Madrid' };
const onePage = {
  content: [{ id: 1 }],
  page: { size: 100, number: 0, totalElements: 1, totalPages: 1 },
};
/** JWT de ejemplo (payload: sub=admin, profile=Admin, actions=[USER_READ], exp lejano). */
const payload = { sub: 'admin', profile: 'Admin', actions: ['USER_READ'], exp: 4102444800, iat: 1 };
const jwt = `h.${btoa(JSON.stringify(payload)).replaceAll('+', '-').replaceAll('/', '_').replaceAll('=', '')}.s`;

/** HttpClient simulado: responde según la URL; el refresh falla si `failRefresh` está activo. */
@Injectable()
class HttpClientMock {
  static failRefresh = false;
  get(url: string): unknown {
    if (url.endsWith('/count')) return of(3);
    if (url.endsWith('/export')) return of(new Blob(['a;b']));
    if (/\/\d+$/.exec(url)) return of({ id: 1 });
    if (url.endsWith('/tasks') || url.endsWith('/nodes') || /\/jobs$/.exec(url)) return of([{ id: 1 }]);
    return of(onePage);
  }
  post(url: string, body: unknown): unknown {
    if (url.endsWith('/refresh') && HttpClientMock.failRefresh) return throwError(() => new Error('401'));
    if (url.endsWith('/logout') && HttpClientMock.failRefresh) return throwError(() => new Error('500'));
    if (/\/auth\/(login|refresh)$/.exec(url)) return of({ accessToken: jwt });
    return of(body);
  }
  put(_url: string, body: unknown): unknown {
    return of(body);
  }
  patch(_url: string, body: unknown): unknown {
    return of(body);
  }
  delete(): unknown {
    return of(undefined);
  }
}

@Component({
  selector: 'tp-http-services-harness',
  standalone: true,
  template: `
    <button type="button" data-testid="run-interface" (click)="runInterface()">Interface</button>
    <button type="button" data-testid="run-cluster" (click)="runCluster()">Cluster</button>
    <button type="button" data-testid="run-auth" (click)="runAuth()">Auth</button>
    <button type="button" data-testid="run-date" (click)="runDate()">Date</button>
    <span data-testid="calls">{{ calls }}</span>
    <span data-testid="auth-state">{{ authState }}</span>
    <span data-testid="date-state">{{ dateState }}</span>
  `,
})
class HttpServicesHarnessComponent {
  private readonly interfaceService = inject(InterfaceService);
  private readonly clusterService = inject(ClusterService);
  private readonly authService = inject(AuthService);
  private readonly dateService = inject(DateService);
  calls = 0;
  authState = '';
  dateState = '';

  private readonly tick = (): void => {
    this.calls++;
  };

  runInterface(): void {
    const config = { name: 'x', protocol: 'REST', status: 'ACTIVE' as const };
    const log = {
      dateFrom: '2026-01-10',
      dateTo: '2026-01-12',
      operationType: 'GET' as const,
      interfaceName: 'x',
      status: 'SUCCESS' as const,
    };
    this.interfaceService.findAllConfigurations().subscribe(this.tick);
    this.interfaceService.findConfigurationsByCriteria({}, 0, 10).subscribe(this.tick);
    this.interfaceService.findConfigurationsByCriteria(config, 0, 10, 'name,asc').subscribe(this.tick);
    this.interfaceService.exportConfigurationsCsv(config, 'name,asc', csvOptions).subscribe(this.tick);
    this.interfaceService.exportConfigurationsCsv({}, undefined, csvOptions).subscribe(this.tick);
    this.interfaceService.findConfigurationById(1).subscribe(this.tick);
    this.interfaceService.findLogsByCriteria({}, 0, 10).subscribe(this.tick);
    this.interfaceService.findLogsByCriteria(log, 0, 10, 'timestamp,desc').subscribe(this.tick);
    this.interfaceService.exportLogsCsv(log, 'timestamp,desc', csvOptions).subscribe(this.tick);
    this.interfaceService.exportLogsCsv({}, undefined, csvOptions).subscribe(this.tick);
    this.interfaceService.countLogsByCriteria(log).subscribe(this.tick);
    this.interfaceService.countLogsByCriteria({}).subscribe(this.tick);
    this.interfaceService.findLogById(1).subscribe(this.tick);
  }

  runCluster(): void {
    const job = { clusterNodeId: 1, clusterTaskId: 2, priority: 1, enabled: true };
    this.clusterService.findAllNodes().subscribe(this.tick);
    this.clusterService.findNodeById(1).subscribe(this.tick);
    this.clusterService.setMaster(1, true).subscribe(this.tick);
    this.clusterService.findJobsByNode(1).subscribe(this.tick);
    this.clusterService.assignJob(1, job).subscribe(this.tick);
    this.clusterService.updateJob(1, 2, job).subscribe(this.tick);
    this.clusterService.deleteJob(1, 2).subscribe(this.tick);
    this.clusterService.findAllTasks().subscribe(this.tick);
    this.clusterService
      .exportNodesCsv({ hostname: ' host ', status: 'ALIVE', master: 'true' }, 'hostname,asc', csvOptions)
      .subscribe(this.tick);
    this.clusterService.exportNodesCsv({}, undefined, csvOptions).subscribe(this.tick);
    this.clusterService.findBlocksByCriteria({}, 0, 10).subscribe(this.tick);
    this.clusterService.findBlocksByCriteria({ name: 'b' }, 0, 10, 'name,asc').subscribe(this.tick);
    this.clusterService.exportBlocksCsv({ name: 'b' }, 'name,asc', csvOptions).subscribe(this.tick);
    this.clusterService.countBlocksByCriteria({ name: 'b' }).subscribe(this.tick);
    this.clusterService.countBlocksByCriteria({}).subscribe(this.tick);
    this.clusterService.findBlockById(1).subscribe(this.tick);
  }

  runAuth(): void {
    const states: string[] = [];
    states.push(`anon:${this.authService.isAuthenticated()}:${this.authService.hasAction('USER_READ')}`);
    this.authService.login({ username: 'admin', password: 'x' }).subscribe(() => {
      states.push(`login:${this.authService.isAuthenticated()}:${this.authService.hasAction('USER_READ')}`);
      states.push(`user:${this.authService.getCurrentUser()?.username}:${this.authService.getAccessToken() ? 'token' : 'none'}`);
      this.authService.refreshToken().subscribe(() => {
        this.authService.logout().subscribe(() => {
          states.push(`out:${this.authService.isAuthenticated()}`);
          HttpClientMock.failRefresh = true;
          this.authService.tryRestoreSession().subscribe((restored) => {
            states.push(`restore:${restored}:${this.authService.isSessionRestored()}`);
            this.authService.logout().subscribe(() => {
              HttpClientMock.failRefresh = false;
              this.authState = states.join('|');
            });
          });
        });
      });
    });
  }

  runDate(): void {
    const iso = '2026-01-15T10:30:00Z';
    const parts = [
      this.dateService.getUserTimezone().length > 0,
      this.dateService.toLocalDate(iso).getTime() === Date.parse(iso),
      this.dateService.formatDateTime(iso).length > 0,
      this.dateService.formatDate(iso).length > 0,
      this.dateService.formatTime(iso).length > 0,
      this.dateService.toUtcIsoString(new Date(iso)) === '2026-01-15T10:30:00.000Z',
      this.dateService.toUtcStartOfLocalDay('2026-10-25', 'Europe/Madrid') === '2026-10-24T22:00:00.000Z',
      this.dateService.toUtcStartOfNextLocalDay('2026-10-25', 'Europe/Madrid') === '2026-10-25T23:00:00.000Z',
    ];
    let invalid = false;
    try {
      this.dateService.toUtcStartOfLocalDay('25/10/2026');
    } catch {
      invalid = true;
    }
    this.dateState = `${parts.every(Boolean)}:${invalid}`;
  }
}

const meta: Meta<HttpServicesHarnessComponent> = {
  title: 'Core/HttpServicesCoverageHarness',
  component: HttpServicesHarnessComponent,
  decorators: [applicationConfig({ providers: [{ provide: HttpClient, useClass: HttpClientMock }] })],
};
export default meta;
type Story = StoryObj<HttpServicesHarnessComponent>;

export const InterfaceServiceHarness: Story = {
  play: async ({ canvasElement }) => {
    const canvas = within(canvasElement);
    await userEvent.click(canvas.getByTestId('run-interface'));
    await expect(canvas.getByTestId('calls')).toHaveTextContent('13');
  },
};

export const ClusterServiceHarness: Story = {
  play: async ({ canvasElement }) => {
    const canvas = within(canvasElement);
    await userEvent.click(canvas.getByTestId('run-cluster'));
    await expect(canvas.getByTestId('calls')).toHaveTextContent('16');
  },
};

export const AuthServiceHarness: Story = {
  play: async ({ canvasElement }) => {
    const canvas = within(canvasElement);
    await userEvent.click(canvas.getByTestId('run-auth'));
    await expect(canvas.getByTestId('auth-state')).toHaveTextContent(
      'anon:false:false|login:true:true|user:admin:token|out:false|restore:false:true',
    );
  },
};

export const DateServiceHarness: Story = {
  play: async ({ canvasElement }) => {
    const canvas = within(canvasElement);
    await userEvent.click(canvas.getByTestId('run-date'));
    await expect(canvas.getByTestId('date-state')).toHaveTextContent('true:true');
  },
};
