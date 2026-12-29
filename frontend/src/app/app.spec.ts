import { TestbedHarnessEnvironment } from '@angular/cdk/testing/testbed';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatMenuHarness } from '@angular/material/menu/testing';
import { provideRouter } from '@angular/router';
import { App } from './app';

describe('App theme control', () => {
  let fixture: ComponentFixture<App>;

  beforeEach(async () => {
    localStorage.removeItem('reprumo.theme');
    document.documentElement.setAttribute('data-theme', 'system');
    document.documentElement.removeAttribute('data-theme-storage-error');
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [provideRouter([])],
    }).compileComponents();
  });

  afterEach(() => {
    vi.restoreAllMocks();
    localStorage.removeItem('reprumo.theme');
    document.documentElement.removeAttribute('data-theme');
    document.documentElement.removeAttribute('data-theme-storage-error');
  });

  async function render(): Promise<MatMenuHarness> {
    fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    return TestbedHarnessEnvironment.loader(fixture).getHarness(MatMenuHarness);
  }

  it('changes the theme through a labeled menu and marks the active choice', async () => {
    const menu = await render();
    expect(await (await menu.host()).getAttribute('aria-label')).toBe('Tema: Sistema');
    await menu.open();
    const system = (await menu.getItems({ text: 'Sistema' }))[0];
    expect(await (await system.host()).getAttribute('role')).toBe('menuitemradio');
    expect(await (await system.host()).getAttribute('aria-checked')).toBe('true');
    const dark = (await menu.getItems({ text: 'Escuro' }))[0];
    await dark.click();
    expect(document.documentElement.getAttribute('data-theme')).toBe('dark');
    expect(localStorage.getItem('reprumo.theme')).toBe('dark');
    expect(await menu.isOpen()).toBe(false);
    expect(await (await menu.host()).isFocused()).toBe(true);
    expect(await (await menu.host()).getAttribute('aria-label')).toBe('Tema: Escuro');
    await menu.open();
    const selected = (await menu.getItems({ text: 'Escuro' }))[0];
    expect(await (await selected.host()).getAttribute('aria-checked')).toBe('true');
    const previous = (await menu.getItems({ text: 'Sistema' }))[0];
    expect(await (await previous.host()).getAttribute('aria-checked')).toBe('false');
    await menu.close();
  });

  it('shows a live persistence warning instead of pretending the choice was saved', async () => {
    const menu = await render();
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new DOMException('Storage blocked', 'SecurityError');
    });
    await menu.open();
    await (await menu.getItems({ text: 'Escuro' }))[0].click();
    const warning = fixture.nativeElement.querySelector('[role="status"]');
    expect(warning.textContent).toContain('apenas nesta aba');
    expect(await (await menu.host()).getAttribute('aria-describedby')).toBe(warning.id);
  });
});
