/** Valor JSON de un atributo JMX ya convertido y enmascarado por el backend. */
export type JmxValue = string | number | boolean | null | JmxValue[] | { [key: string]: JmxValue };

/** Dominio JMX con su número de MBeans. */
export interface JmxDomain {
  name: string;
  mbeanCount: number;
}

/** Resumen de un MBean para el árbol. */
export interface JmxMBeanSummary {
  objectName: string;
  domain: string;
}

export interface JmxAttribute {
  name: string;
  type: string;
  readable: boolean;
  writable: boolean;
  /** Ausente si el atributo no es legible o la lectura falló. */
  value: JmxValue;
  masked: boolean;
  truncated: boolean;
  /** Nombre simple de la excepción si la lectura falló; null en otro caso. */
  error: string | null;
}

export interface JmxParameter {
  name: string;
  type: string;
}

export interface JmxOperation {
  name: string;
  returnType: string;
  description: string | null;
  parameters: JmxParameter[];
}

/** Detalle de un MBean (solo lectura). */
export interface JmxMBeanDetail {
  objectName: string;
  className: string;
  description: string | null;
  attributes: JmxAttribute[];
  operations: JmxOperation[];
}
