import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { TranslatePipe } from '@ngx-translate/core';
import { JmxValue } from '../../../../../../core/models/jmx-viewer.model';

/** Texto con el que el backend sustituye los valores sensibles. */
export const JMX_MASK = '******';

/**
 * Muestra un valor JMX ya convertido por el backend. Es recursivo: mapas y listas
 * se presentan como estructura plegable cuyos hijos reutilizan este componente.
 */
@Component({
  selector: 'app-jmx-value',
  standalone: true,
  imports: [TranslatePipe],
  templateUrl: './jmx-value.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class JmxValueComponent {
  readonly value = input<JmxValue>(null);
  /** Indica que el backend ha enmascarado el valor. */
  readonly masked = input(false);
  /** Indica que el backend ha recortado el valor. */
  readonly truncated = input(false);

  readonly kind = computed<'masked' | 'null' | 'list' | 'map' | 'scalar'>(() => {
    const v = this.value();
    if (this.masked()) {
      return 'masked';
    }
    if (v === null || v === undefined) {
      return 'null';
    }
    if (Array.isArray(v)) {
      return 'list';
    }
    return typeof v === 'object' ? 'map' : 'scalar';
  });

  readonly items = computed<JmxValue[]>(() => {
    const v = this.value();
    return Array.isArray(v) ? v : [];
  });

  readonly entries = computed<{ key: string; value: JmxValue }[]>(() => {
    const v = this.value();
    if (v === null || v === undefined || typeof v !== 'object' || Array.isArray(v)) {
      return [];
    }
    return Object.entries(v).map(([key, value]) => ({ key, value }));
  });

  /** Un valor anidado igual a la máscara se muestra como valor enmascarado. */
  isMask(v: JmxValue): boolean {
    return v === JMX_MASK;
  }
}
