import { HttpInterceptorFn } from '@angular/common/http';
export const authInterceptor:HttpInterceptorFn=(req,next)=>{const token=localStorage.getItem('nexus-token');if(token&&req.url.includes('/api/v1/'))req=req.clone({setHeaders:{Authorization:`Bearer ${token}`}});return next(req);};
