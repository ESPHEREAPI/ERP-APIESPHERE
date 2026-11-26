import { Injectable } from '@angular/core';
import { HttpErrorResponse, HttpEvent, HttpHandler, HttpInterceptor, HttpRequest } from '@angular/common/http';
import { Observable, catchError, throwError } from 'rxjs';
import { NavigationTraceService } from '../services/navigation-trace.service';

@Injectable()
export class NavigationTraceInterceptor implements HttpInterceptor {
  constructor(private trace: NavigationTraceService) {}
  intercept(req: HttpRequest<unknown>, next: HttpHandler): Observable<HttpEvent<unknown>> {
    const context = this.trace.beginRequest();
    return next.handle(req).pipe(catchError((error: unknown) => {
      // Observability must never replace an HTTP error or alter navigation.
      try {
        this.trace.httpFailure(context, req.url, req.method,
          error instanceof HttpErrorResponse ? error.status : -1,
          req.headers.has('X-Background-Poll'));
      } catch { }
      return throwError(() => error);
    }));
  }
}