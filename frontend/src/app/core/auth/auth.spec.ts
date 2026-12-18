import { TestBed } from '@angular/core/testing';
import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter, Router, UrlTree } from '@angular/router';
import { AuthStore } from './auth.store';
import { authInterceptor } from './auth.interceptor';
import { errorInterceptor } from '../http/error.interceptor';
import { permissionGuard } from './guards';
import { P } from './permissions';
import { ConnexionResponse } from '../api/models';

const LOGIN: ConnexionResponse = {
  token: 'jwt-token',
  type: 'Bearer',
  expireDansSecondes: 3600,
  utilisateur: { id: 1, nomUtilisateur: 'analyste', nom: null, prenom: null, email: 'a@b.c', actif: true, derniereConnexion: null, roles: ['SECURITY_ANALYST'] },
};

describe('AuthStore + interceptors + guards', () => {
  let store: AuthStore;
  let http: HttpTestingController;

  beforeEach(() => {
    sessionStorage.clear();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([authInterceptor, errorInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    store = TestBed.inject(AuthStore);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  async function login(permissions: string[]) {
    const done = store.login({ nomUtilisateur: 'analyste', motDePasse: 'secret' });
    const loginReq = http.expectOne('api/auth/login');
    expect(loginReq.request.headers.has('Authorization')).toBe(false);
    loginReq.flush(LOGIN);
    await Promise.resolve();
    const permReq = http.expectOne('api/auth/me/permissions');
    expect(permReq.request.headers.get('Authorization')).toBe('Bearer jwt-token');
    permReq.flush(permissions);
    await done;
  }

  it('logs in, loads permissions and persists the session in sessionStorage', async () => {
    await login([P.ALERT_READ, P.INCIDENT_READ]);
    expect(store.isAuthenticated()).toBe(true);
    expect(store.has(P.ALERT_READ)).toBe(true);
    expect(store.has(P.ALERT_READ, P.INCIDENT_CLOSE)).toBe(false);
    expect(sessionStorage.getItem('securewatch.session')).toContain('jwt-token');
  });

  it('never sends the token to non-API URLs', async () => {
    await login([]);
    TestBed.inject(HttpClient).get('https://example.org/x').subscribe({ error: () => undefined });
    const req = http.expectOne('https://example.org/x');
    expect(req.request.headers.has('Authorization')).toBe(false);
    req.flush({});
  });

  it('clears the session when the API answers 401', async () => {
    await login([P.ALERT_READ]);
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    TestBed.inject(HttpClient).get('api/alertes').subscribe({ error: () => undefined });
    http.expectOne('api/alertes').flush(null, { status: 401, statusText: 'Unauthorized' });
    expect(store.isAuthenticated()).toBe(false);
    expect(sessionStorage.getItem('securewatch.session')).toBeNull();
    expect(navigate).toHaveBeenCalledWith(['/login'], expect.objectContaining({ queryParams: expect.objectContaining({ raison: 'expiree' }) }));
  });

  it('drops an expired stored session on restore without calling the API', async () => {
    sessionStorage.setItem('securewatch.session', JSON.stringify({ token: 't', expiresAt: Date.now() - 1, user: LOGIN.utilisateur, permissions: [] }));
    await store.restore();
    expect(store.isAuthenticated()).toBe(false);
  });

  it('permissionGuard redirects to /acces-refuse when a permission is missing', async () => {
    await login([P.ALERT_READ]);
    const allowed = TestBed.runInInjectionContext(() => permissionGuard(P.ALERT_READ)({} as never, [], {} as never));
    const denied = TestBed.runInInjectionContext(() => permissionGuard(P.RULE_DELETE)({} as never, [], {} as never));
    expect(allowed).toBe(true);
    expect(TestBed.inject(Router).serializeUrl(denied as UrlTree)).toBe('/acces-refuse');
  });
});
