import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal, viewChild } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { TranslatePipe } from '@ngx-translate/core';
import { Subscription, finalize } from 'rxjs';
import { JmxMBeanDetail } from '../../../../core/models/jmx-viewer.model';
import { JmxViewerService } from '../../../../core/services/jmx-viewer.service';
import { NotificationService } from '../../../../core/services/notification.service';
import { TpExecuteButtonComponent } from '../../../../shared/components/execute-button';
import { JmxMBeanDetailComponent } from './components/jmx-mbean-detail/jmx-mbean-detail.component';
import { JmxTreeComponent } from './components/jmx-tree/jmx-tree.component';

/**
 * Read-only JMX viewer screen: tree of domains/MBeans next to the detail of the selected MBean.
 * "Refresh" reloads the attributes of the selected MBean, or the tree when none is selected.
 * Errors go through the shared notification mechanism; a 404 on the MBean is shown inline.
 * On narrow screens the tree and the detail are stacked.
 */
@Component({
  selector: 'app-jmx-viewer',
  standalone: true,
  imports: [TranslatePipe, TpExecuteButtonComponent, JmxTreeComponent, JmxMBeanDetailComponent],
  templateUrl: './jmx-viewer.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class JmxViewerComponent {
  private readonly service = inject(JmxViewerService);
  private readonly notifications = inject(NotificationService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly tree = viewChild(JmxTreeComponent);
  private detailRequest?: Subscription;

  readonly selected = signal<string | null>(null);
  readonly detail = signal<JmxMBeanDetail | null>(null);
  /** True when the selected MBean is no longer registered (HTTP 404). */
  readonly notFound = signal(false);
  readonly treeLoading = signal(false);
  readonly detailLoading = signal(false);
  readonly loading = computed(() => this.treeLoading() || this.detailLoading());

  constructor() {
    this.destroyRef.onDestroy(() => this.detailRequest?.unsubscribe());
  }

  onMBeanSelected(objectName: string): void {
    this.selected.set(objectName);
    this.loadDetail(objectName);
  }

  onTreeError(error: unknown): void {
    this.notifyError(error);
  }

  refresh(): void {
    const name = this.selected();
    if (name) {
      this.loadDetail(name);
    } else {
      this.tree()?.refresh();
    }
  }

  private loadDetail(name: string): void {
    this.detailRequest?.unsubscribe();
    this.detailLoading.set(true);
    this.notFound.set(false);
    this.detailRequest = this.service
      .findMBean(name)
      .pipe(finalize(() => this.detailLoading.set(false)))
      .subscribe({
        next: detail => this.detail.set(detail),
        error: (error: unknown) => {
          this.detail.set(null);
          if (error instanceof HttpErrorResponse && error.status === 404) {
            this.notFound.set(true);
          } else {
            this.notifyError(error);
          }
        },
      });
  }

  private notifyError(error: unknown): void {
    const message = error instanceof HttpErrorResponse ? (error.error?.message ?? undefined) : undefined;
    this.notifications.showError('notification.error', typeof message === 'string' ? message : undefined);
  }
}
