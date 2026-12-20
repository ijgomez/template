/**
 * Export format options for reports.
 */
export type ExportFormat = 'PDF' | 'XLSX' | 'CSV' | 'TXT';

/**
 * Represents a report available to the user.
 */
export interface Report {
  id: number;
  name: string;
  description: string;
  /** Identifier of the report category. */
  categoryId?: number;
  /** Name of the report category (used to group reports in the menu). */
  categoryName?: string;
}

/**
 * Filter control types supported by report definitions.
 */
export type ReportFilterType = 'TEXT' | 'NUMBER' | 'DATE' | 'BOOLEAN' | 'SELECT';

/**
 * Represents a filter definition for a report.
 */
export interface ReportFilter {
  name: string;
  label: string;
  type: ReportFilterType;
  required: boolean;
  options?: string[];
  /** Default value (string form) pre-filled in the filter form. */
  defaultValue?: string | null;
}

/**
 * Data type of a result column.
 */
export type ReportColumnType = 'STRING' | 'NUMBER' | 'DATE' | 'DATETIME' | 'BOOLEAN';

/**
 * Column metadata of a report result.
 */
export interface ReportColumn {
  field: string;
  label: string;
  type: ReportColumnType;
  sortable: boolean;
  hidden: boolean;
  width?: string | null;
}

/**
 * Represents a report execution result page.
 */
export interface ReportResult {
  columns: ReportColumn[];
  rows: Record<string, unknown>[];
  totalElements: number;
  totalPages: number;
  size: number;
  /** Zero-based page number. */
  number: number;
  /** True when the report has no definition (legacy behaviour). */
  withoutDefinition: boolean;
}

/**
 * Persisted declarative definition of a report.
 */
export interface ReportDefinition {
  reportId: number;
  schemaVersion: number;
  /** Definition document as JSON text. */
  definition: string;
  createdAt: string;
  lastModifiedAt: string;
}

/**
 * Outcome of saving a definition: either the saved definition or the list of errors.
 */
export interface ReportDefinitionSaveResult {
  errors: string[];
  definition: ReportDefinition | null;
}

/**
 * Request body to test a definition without saving it.
 */
export interface ReportDefinitionTestRequest {
  definition: unknown;
  filterValues: Record<string, unknown>;
}

/**
 * Outcome of testing a definition: either the limited result or the list of errors.
 */
export interface ReportDefinitionTestResult {
  errors: string[];
  result: ReportResult | null;
}
