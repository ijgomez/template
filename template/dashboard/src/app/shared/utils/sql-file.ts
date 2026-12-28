/** Maximum size of a loadable SQL file: 1 MB. */
export const SQL_FILE_MAX_BYTES = 1024 * 1024;

/** Maximum number of characters of a loadable SQL file. */
export const SQL_FILE_MAX_LENGTH = 100000;

export type SqlFileError = 'extension' | 'size' | 'length';

export type SqlFileValidation = { ok: true } | { ok: false; error: SqlFileError };

/**
 * Validates a SQL file before loading it into the editor. Returns the error of the
 * first rule not met, checked in order: extension, size, length.
 */
export function validateSqlFile(name: string, size: number, content: string): SqlFileValidation {
  if (!name.toLowerCase().endsWith('.sql')) {
    return { ok: false, error: 'extension' };
  }
  if (size > SQL_FILE_MAX_BYTES) {
    return { ok: false, error: 'size' };
  }
  if (content.length > SQL_FILE_MAX_LENGTH) {
    return { ok: false, error: 'length' };
  }
  return { ok: true };
}
