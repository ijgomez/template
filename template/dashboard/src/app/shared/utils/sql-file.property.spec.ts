import * as fc from 'fast-check';
import { SQL_FILE_MAX_BYTES, SQL_FILE_MAX_LENGTH, validateSqlFile } from './sql-file';

/**
 * Feature: sql-editor, Property 7: Validación de ficheros SQL
 *
 * validateSqlFile accepts if and only if the name ends in `.sql` (case-insensitive),
 * the size is at most 1 MB and the content has at most 100000 characters; otherwise it
 * returns the code of the first rule not met (extension, size, length).
 *
 * **Validates: Requirements 11.4, 11.5, 11.6**
 */
describe('Property 7: Validación de ficheros SQL', () => {
  const baseName = fc.string({ maxLength: 20 });
  const extension = fc.oneof(
    fc.constantFrom('.sql', '.SQL', '.Sql', '.sQl'),
    fc.constantFrom('.txt', '.sq', 'sql', '.sql ', '.sqlx', ''),
    fc.string({ maxLength: 6 }),
  );
  const name = fc.tuple(baseName, extension).map(([b, e]) => b + e);
  const size = fc.oneof(
    fc.integer({ min: 0, max: SQL_FILE_MAX_BYTES + 10 }),
    fc.constantFrom(SQL_FILE_MAX_BYTES - 1, SQL_FILE_MAX_BYTES, SQL_FILE_MAX_BYTES + 1),
  );
  const contentLength = fc.oneof(
    fc.integer({ min: 0, max: SQL_FILE_MAX_LENGTH + 10 }),
    fc.constantFrom(SQL_FILE_MAX_LENGTH - 1, SQL_FILE_MAX_LENGTH, SQL_FILE_MAX_LENGTH + 1),
  );

  it('accepts iff all rules hold, otherwise returns the first failing rule', () => {
    fc.assert(
      fc.property(name, size, contentLength, (n, s, len) => {
        const result = validateSqlFile(n, s, 'x'.repeat(len));
        const extOk = n.toLowerCase().endsWith('.sql');
        const sizeOk = s <= SQL_FILE_MAX_BYTES;
        const lenOk = len <= SQL_FILE_MAX_LENGTH;
        if (!extOk) {
          expect(result).toEqual({ ok: false, error: 'extension' });
        } else if (!sizeOk) {
          expect(result).toEqual({ ok: false, error: 'size' });
        } else if (!lenOk) {
          expect(result).toEqual({ ok: false, error: 'length' });
        } else {
          expect(result).toEqual({ ok: true });
        }
      }),
      { numRuns: 100 },
    );
  });
});
