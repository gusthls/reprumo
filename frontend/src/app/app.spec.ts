import { ComponentFixture, TestBed } from '@angular/core/testing';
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

  function render(): HTMLSelectElement {
    fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    return fixture.nativeElement.querySelector('select');
  }

  it('changes the theme through the labeled native selector', () => {
    const select = render();
    expect(select.labels?.[0]?.textContent).toContain('Tema');
    select.value = 'dark';
    select.dispatchEvent(new Event('change'));
    fixture.detectChanges();
    expect(document.documentElement.getAttribute('data-theme')).toBe('dark');
    expect(localStorage.getItem('reprumo.theme')).toBe('dark');
    expect(select.value).toBe('dark');
  });

  it('shows a live persistence warning instead of pretending the choice was saved', () => {
    const select = render();
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new DOMException('Storage blocked', 'SecurityError');
    });
    select.value = 'dark';
    select.dispatchEvent(new Event('change'));
    fixture.detectChanges();
    const warning = fixture.nativeElement.querySelector('[role="status"]');
    expect(warning.textContent).toContain('apenas nesta aba');
    expect(select.getAttribute('aria-describedby')).toBe(warning.id);
  });
});
