import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ApiStatus } from './api-status';

describe('ApiStatus', () => {
  let http: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ApiStatus],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('shows the API and database connection after a successful health check', () => {
    const fixture = TestBed.createComponent(ApiStatus);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Verificando conexao');

    http.expectOne('/api/health').flush({ status: 'UP' });
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('API e PostgreSQL conectados');
  });

  it('shows an explicit error when the API cannot be reached', () => {
    const fixture = TestBed.createComponent(ApiStatus);
    fixture.detectChanges();
    http.expectOne('/api/health').error(new ProgressEvent('error'));
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('[role="alert"]')?.textContent).toContain(
      'API ou banco indisponivel',
    );
  });

  it('does not report a connection when the health endpoint reports DOWN', () => {
    const fixture = TestBed.createComponent(ApiStatus);
    fixture.detectChanges();
    http.expectOne('/api/health').flush(
      { status: 'DOWN' },
      {
        status: 503,
        statusText: 'Service Unavailable',
      },
    );
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('[role="alert"]')).not.toBeNull();
  });
});
