import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, tap } from 'rxjs';
import { API_BASE } from './env';
export interface NexusUser { id:string; email:string; name:string; role:string; workspaceId:string; }
interface AuthResponse { token:string; user:NexusUser; }
@Injectable({providedIn:'root'}) export class AuthService { private http=inject(HttpClient); private base=API_BASE + '/auth';
 constructor(){document.documentElement.dataset['theme']=localStorage.getItem('nexus-theme')==='dark'?'dark':'light';}
 get token(){return localStorage.getItem('nexus-token')||'';} get user():NexusUser|null{try{return JSON.parse(localStorage.getItem('nexus-user')||'null');}catch{return null;}} get isAuthenticated(){return !!this.token&&!!this.user;}
 login(email:string,password:string):Observable<AuthResponse>{return this.http.post<AuthResponse>(this.base+'/login',{email,password}).pipe(tap(r=>this.save(r)));}
 register(name:string,email:string,password:string):Observable<AuthResponse>{return this.http.post<AuthResponse>(this.base+'/register',{name,email,password}).pipe(tap(r=>this.save(r)));}
 me():Observable<NexusUser>{return this.http.get<NexusUser>(this.base+'/me');}
 logout(){localStorage.removeItem('nexus-token');localStorage.removeItem('nexus-user');}
 /** Stores a fresh token/user pair (login, register, profile update). */
 save(r:AuthResponse){localStorage.setItem('nexus-token',r.token);localStorage.setItem('nexus-user',JSON.stringify(r.user));}
}
