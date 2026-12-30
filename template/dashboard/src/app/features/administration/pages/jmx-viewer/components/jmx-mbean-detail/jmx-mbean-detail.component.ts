import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { TranslatePipe } from '@ngx-translate/core';
import { JmxMBeanDetail, JmxOperation } from '../../../../../../core/models/jmx-viewer.model';
import { JmxValueComponent } from '../jmx-value/jmx-value.component';

/** Detalle de solo lectura de un MBean: cabecera, atributos y operaciones (sin invocación). */
@Component({
  selector: 'app-jmx-mbean-detail',
  standalone: true,
  imports: [TranslatePipe, JmxValueComponent],
  templateUrl: './jmx-mbean-detail.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class JmxMBeanDetailComponent {
  readonly detail = input.required<JmxMBeanDetail>();

  signature(operation: JmxOperation): string {
    const params = operation.parameters.map(p => `${p.type} ${p.name}`).join(', ');
    return `${operation.returnType} ${operation.name}(${params})`;
  }
}
