import { SQL_FILE_MAX_BYTES, SQL_FILE_MAX_LENGTH, validateSqlFile } from './sql-file';

describe('validateSqlFile', () => {
  it('accepts a valid file', () => {
    expect(validateSqlFile('query.sql', 10, 'SELECT 1')).toEqual({ ok: true });
  });

  it('ignores the case of the extension', () => {
    expect(validateSqlFile('QUERY.SQL', 10, 'SELECT 1')).toEqual({ ok: true });
  });

  it('rejects other extensions', () => {
    expect(validateSqlFile('query.txt', 10, 'x')).toEqual({ ok: false, error: 'extension' });
    expect(validateSqlFile('sql', 10, 'x')).toEqual({ ok: false, error: 'extension' });
  });

  it('accepts the exact limits and rejects one above', () => {
    expect(validateSqlFile('a.sql', SQL_FILE_MAX_BYTES, 'x')).toEqual({ ok: true });
    expect(validateSqlFile('a.sql', SQL_FILE_MAX_BYTES + 1, 'x')).toEqual({ ok: false, error: 'size' });
    expect(validateSqlFile('a.sql', 1, 'x'.repeat(SQL_FILE_MAX_LENGTH))).toEqual({ ok: true });
    expect(validateSqlFile('a.sql', 1, 'x'.repeat(SQL_FILE_MAX_LENGTH + 1))).toEqual({ ok: false, error: 'length' });
  });

  it('reports the first rule not met', () => {
    const tooLong = 'x'.repeat(SQL_FILE_MAX_LENGTH + 1);
    expect(validateSqlFile('a.txt', SQL_FILE_MAX_BYTES + 1, tooLong)).toEqual({ ok: false, error: 'extension' });
    expect(validateSqlFile('a.sql', SQL_FILE_MAX_BYTES + 1, tooLong)).toEqual({ ok: false, error: 'size' });
  });
});
