import { safeOAuthNext } from './oauth';

describe('safeOAuthNext', () => {
  it('keeps the web app OAuth pages', () => {
    expect(safeOAuthNext('/oauth/continue?request=abc')).toBe('/oauth/continue?request=abc');
    expect(safeOAuthNext('/oauth/consent?client_id=x&scope=mcp&state=s')).toBe(
      '/oauth/consent?client_id=x&scope=mcp&state=s',
    );
  });

  it('refuses anything else', () => {
    for (const next of [
      null,
      undefined,
      '',
      '/supporter',
      'https://evil.example/oauth/continue',
      '//evil.example/oauth/',
      '/oauth/..//evil.example',
      '/oauth/\\evil.example',
      '/oauth/continue\n',
    ]) {
      expect(safeOAuthNext(next)).toBeNull();
    }
  });
});
