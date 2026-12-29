import { TestBed } from '@angular/core/testing';
import { Theme, ThemePreference } from './theme';

describe('Theme', () => {
  const root = document.documentElement;

  beforeEach(() => {
    root.removeAttribute('data-theme');
    root.removeAttribute('data-theme-storage-error');
    localStorage.removeItem('reprumo.theme');
  });

  afterEach(() => {
    vi.restoreAllMocks();
    root.removeAttribute('data-theme');
    root.removeAttribute('data-theme-storage-error');
    localStorage.removeItem('reprumo.theme');
  });

  it.each<ThemePreference>(['system', 'light', 'dark'])(
    'keeps the %s preference applied by the early bootstrap',
    (preference) => {
      root.setAttribute('data-theme', preference);
      const theme = TestBed.inject(Theme);
      expect(theme.preference()).toBe(preference);
      expect(theme.error()).toBe('');
    },
  );

  it('uses the system when there is no preference', () => {
    const theme = TestBed.inject(Theme);
    expect(theme.preference()).toBe('system');
  });

  it('applies and persists choices without overwriting other browser data', () => {
    const theme = TestBed.inject(Theme);
    localStorage.setItem('unrelated', 'preserve');
    const persist = vi.spyOn(Storage.prototype, 'setItem');
    theme.setPreference('dark');
    expect(theme.preference()).toBe('dark');
    expect(root.getAttribute('data-theme')).toBe('dark');
    expect(persist).toHaveBeenLastCalledWith('reprumo.theme', 'dark');
    theme.setPreference('light');
    expect(root.getAttribute('data-theme')).toBe('light');
    theme.setPreference('system');
    expect(theme.preference()).toBe('system');
    expect(root.getAttribute('data-theme')).toBe('system');
    expect(localStorage.getItem('reprumo.theme')).toBe('system');
    expect(localStorage.getItem('unrelated')).toBe('preserve');
    localStorage.removeItem('unrelated');
  });

  it.each(['unavailable', 'invalid'])('surfaces the bootstrap storage warning (%s)', (warning) => {
    root.setAttribute('data-theme', 'system');
    root.setAttribute('data-theme-storage-error', warning);
    const theme = TestBed.inject(Theme);
    expect(theme.error()).not.toBe('');
    theme.setPreference('dark');
    expect(theme.error()).toBe('');
    expect(root.hasAttribute('data-theme-storage-error')).toBe(false);
  });

  it.each(['SecurityError', 'QuotaExceededError'])(
    'keeps the selected theme usable and reports a persistence failure (%s)',
    (name) => {
      const theme = TestBed.inject(Theme);
      const persist = vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
        throw new DOMException('Storage unavailable', name);
      });
      theme.setPreference('dark');
      expect(theme.preference()).toBe('dark');
      expect(root.getAttribute('data-theme')).toBe('dark');
      expect(theme.error()).toContain('apenas nesta aba');
      persist.mockRestore();
      theme.setPreference('light');
      expect(theme.error()).toBe('');
      expect(localStorage.getItem('reprumo.theme')).toBe('light');
    },
  );

  it('does not silently hide unexpected persistence errors', () => {
    const theme = TestBed.inject(Theme);
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new Error('Unexpected failure');
    });
    expect(() => theme.setPreference('dark')).toThrow('Unexpected failure');
  });
});
