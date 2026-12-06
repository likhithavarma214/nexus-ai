import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../core/auth.service';

@Component({
  selector: 'nexus-login', standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  template: `
    <div class="auth-screen">
      <div class="auth-ambient ambient-one"></div><div class="auth-ambient ambient-two"></div>
      <div class="auth-brand"><span class="brand-mark">N</span><div><b>NEXUS AI</b><small>INTELLIGENCE WORKSPACE</small></div></div>
      <main class="auth-layout">
        <section class="auth-showcase" aria-label="Nexus AI document intelligence platform">
          <div class="showcase-copy"><span class="showcase-pill"><i></i> INTELLIGENCE, IN CONTEXT</span>
            <h1>Make every document<br><em>work smarter.</em></h1>
            <p>Bring your knowledge together. Ask better questions, uncover insights and move work forward with AI you can trust.</p>
          </div>
          <div class="orbit orbit-a"></div><div class="orbit orbit-b"></div>
          <div class="float-card document-float"><span class="float-file pdf">PDF</span><div><b>Quarterly_Report.pdf</b><small>24 pages · Indexed</small></div><span class="float-check">✓</span></div>
          <div class="float-card insight-float"><span class="insight-icon">✧</span><div><b>Key insight found</b><small>Revenue increased 18.4%</small></div></div>
          <div class="ai-core"><div class="core-ring ring-one"></div><div class="core-ring ring-two"></div><div class="core-symbol">N<span>✦</span></div></div>
          <div class="showcase-bottom"><span>✧ AI-POWERED DISCOVERY</span><span>⌁ SECURE BY DESIGN</span><span>◈ ONE CONNECTED WORKSPACE</span></div>
        </section>
        <section class="auth-card">
          <div class="auth-eyebrow">WELCOME BACK</div><h2>Sign in to Nexus</h2><p class="auth-subtitle">Continue to your intelligent workspace.</p>
          <form (ngSubmit)="submit()" #form="ngForm">
            <label for="email">Work email</label><input id="email" name="email" type="email" [(ngModel)]="email" required email autocomplete="username" placeholder="you@company.com">
            <div class="auth-label-row"><label for="password">Password</label><span>SECURE SIGN-IN</span></div>
            <div class="password-field"><input id="password" name="password" [type]="showPassword?'text':'password'" [(ngModel)]="password" required autocomplete="current-password" placeholder="Enter your password"><button type="button" (click)="showPassword=!showPassword">{{showPassword?'Hide':'Show'}}</button></div>
            <div class="auth-error" *ngIf="error">{{error}}</div>
            <button class="auth-submit" type="submit" [disabled]="loading||!form.valid">{{loading?'Signing in…':'Sign in to workspace'}} <span>→</span></button>
          </form>
          <div class="auth-divider"><span>DEMO ACCESS</span></div>
          <div class="demo-credentials"><div><b>admin&#64;nexus.ai</b><small>Demo workspace administrator</small></div><button type="button" (click)="useDemo()">Use demo account <span>↗</span></button></div>
          <p class="auth-foot">New to Nexus AI? <a routerLink="/register">Create an account</a></p>
          <div class="auth-security"><span>◈</span> Protected workspace <i></i> Encrypted session</div>
        </section>
      </main>
      <footer>© 2026 Nexus AI <span>·</span> Enterprise Intelligence Workspace</footer>
    </div>`
})
export class LoginComponent {
  private auth=inject(AuthService); private router=inject(Router);
  email=''; password=''; showPassword=false; loading=false; error='';
  useDemo(){this.email='admin@nexus.ai';this.password='Nexus@12345';}
  submit(){if(this.loading)return;this.loading=true;this.error='';this.auth.login(this.email.trim(),this.password).subscribe({next:()=>this.router.navigateByUrl('/overview'),error:e=>{this.loading=false;this.error=e?.error?.message||'Unable to sign in. Check your credentials and backend connection.';}});}
}
