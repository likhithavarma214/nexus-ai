import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { AuthService } from './auth.service';

/** Sends the user back to sign-in when the session expires (any 401 outside the auth endpoints). */
export const apiErrorInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  return next(req).pipe(catchError((error: HttpErrorResponse) => {
    const isAuthCall = /\/auth\/(login|register)$/.test(req.url);
    if (error.status === 401 && !isAuthCall && auth.isAuthenticated) {
      auth.logout();
      router.navigateByUrl('/login');
    }
    return throwError(() => error);
  }));
};
