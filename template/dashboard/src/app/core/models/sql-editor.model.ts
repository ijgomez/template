/** Estado de una ejecución en el editor SQL. */
export type SqlExecutionStatus = 'SUCCESS' | 'REJECTED' | 'FAILED';

/** Tipo de sentencia: QUERY (SELECT) o UPDATE (INSERT, UPDATE, DELETE). */
export type SqlStatementType = 'QUERY' | 'UPDATE';

/** Valor de una celda devuelta por un SELECT. */
export type SqlCellValue = string | number | boolean | null;

export interface SqlExecutionRequest {
  sql: string;
}

export interface SqlStatementResult {
  position: number;
  statement: string;
  type: SqlStatementType;
  /** Solo para QUERY. */
  columns: string[] | null;
  /** Solo para QUERY. */
  rows: SqlCellValue[][] | null;
  truncated: boolean;
  /** Solo para UPDATE. */
  affectedRows: number | null;
  durationMs: number;
  rolledBack: boolean;
}

export interface SqlStatementError {
  position: number;
  statement: string;
  message: string;
}

export interface SqlExecutionResponse {
  status: SqlExecutionStatus;
  durationMs: number;
  results: SqlStatementResult[];
  error: SqlStatementError | null;
}

export interface SqlHistory {
  id: number;
  sqlText: string;
  status: SqlExecutionStatus;
  durationMs: number;
  createdAt: string;
}
