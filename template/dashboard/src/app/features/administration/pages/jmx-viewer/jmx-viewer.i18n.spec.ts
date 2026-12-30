import en from '../../../../../assets/i18n/en.json';
import es from '../../../../../assets/i18n/es.json';

/** All i18n files must define the same `jmxViewer.*` keys (requirement 8.4). */
function flatten(node: unknown, prefix: string): string[] {
  if (node !== null && typeof node === 'object') {
    return Object.entries(node).flatMap(([key, value]) => flatten(value, `${prefix}.${key}`));
  }
  return [prefix];
}

describe('jmxViewer i18n keys', () => {
  const files: Record<string, unknown> = { en, es };
  const keysOf = (file: string) => flatten((files[file] as Record<string, unknown>)['jmxViewer'], 'jmxViewer').sort();

  it('defines the keys in every language file', () => {
    for (const file of Object.keys(files)) {
      expect(keysOf(file).length).toBeGreaterThan(0);
    }
  });

  it('has the same jmxViewer.* keys in all files', () => {
    const reference = keysOf('en');
    for (const file of Object.keys(files)) {
      expect(keysOf(file), file).toEqual(reference);
    }
  });

  it('defines the menu entry in every file', () => {
    for (const file of Object.keys(files)) {
      const menu = JSON.stringify((files[file] as Record<string, unknown>)['menu']);
      expect(menu, file).toContain('administration.jmxViewer');
    }
  });
});
