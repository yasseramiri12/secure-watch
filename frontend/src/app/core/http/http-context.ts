import { HttpContext, HttpContextToken } from '@angular/common/http';

/** Set on a request to let the caller render the error itself (e.g. the login form). */
export const SILENT_ERRORS = new HttpContextToken<boolean>(() => false);

export const silent = () => new HttpContext().set(SILENT_ERRORS, true);
