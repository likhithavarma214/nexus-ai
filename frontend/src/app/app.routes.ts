import { Routes } from '@angular/router';
import { WorkspaceComponent } from './layout/workspace.component';
import { LoginComponent } from './features/login.component';
import { RegisterComponent } from './features/register.component';
import { CompareComponent } from './features/compare.component';
import { ExtractionComponent } from './features/extraction.component';
import { WorkflowsComponent } from './features/workflows.component';
import { AgentsComponent } from './features/agents.component';
import { IntegrationsComponent } from './features/integrations.component';
import { AdminComponent } from './features/admin.component';
import { authGuard, guestGuard } from './core/auth.guard';

/**
 * Overview, Documents, AI Assistant and Knowledge Search are rendered by the workspace shell itself
 * (component-less child routes). The other modules are routed components shown in the shell's outlet.
 * Because the shell is the parent route it is created once and survives navigation.
 */
export const routes: Routes = [
  { path: 'login', component: LoginComponent, canActivate: [guestGuard], title: 'Nexus AI | Sign in' },
  { path: 'register', component: RegisterComponent, canActivate: [guestGuard], title: 'Nexus AI | Create account' },
  {
    path: '',
    component: WorkspaceComponent,
    canActivate: [authGuard],
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'overview' },
      { path: 'overview', children: [], title: 'Nexus AI | Overview' },
      { path: 'documents', children: [], title: 'Nexus AI | Documents' },
      { path: 'assistant', children: [], title: 'Nexus AI | AI Assistant' },
      { path: 'knowledge-search', children: [], title: 'Nexus AI | Knowledge Search' },
      { path: 'compare', component: CompareComponent, title: 'Nexus AI | Document Compare' },
      { path: 'extraction', component: ExtractionComponent, title: 'Nexus AI | Data Extraction' },
      { path: 'workflows', component: WorkflowsComponent, title: 'Nexus AI | Workflows' },
      { path: 'agents', component: AgentsComponent, title: 'Nexus AI | AI Agents' },
      { path: 'integrations', component: IntegrationsComponent, title: 'Nexus AI | Integrations & MCP' },
      { path: 'administration', component: AdminComponent, title: 'Nexus AI | Administration' }
    ]
  },
  { path: '**', redirectTo: 'overview' }
];
