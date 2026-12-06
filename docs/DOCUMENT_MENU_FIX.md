# Document action menu update

## What changed
- The document action menu is moved to `document.body` by the Angular component `ViewChild` setter. This removes it from the table/card layout ancestry so ancestor overflow and stacking contexts cannot clip it.
- The menu remains an Angular view: its bindings and click handlers continue to work.
- Positioning uses viewport bounds, flips above the row when there is insufficient room below, and clamps horizontally/vertically to a 12px viewport margin.
- The mobile stylesheet no longer applies a conflicting `right` offset while the component supplies an explicit `left` coordinate.
- Increased overlay stacking order while retaining the existing burgundy theme variables and action handlers.

## Files changed
- `frontend/src/app/layout/workspace.component.ts`
- `frontend/src/app/layout/workspace.component.html`
- `frontend/src/styles.scss`

## Apply and run
1. Back up your existing project folder.
2. Extract this ZIP and copy/merge the `nexus-ai-fullstack` contents over your existing project.
3. Preserve your existing `frontend/node_modules`, MongoDB Docker volume/data, and uploaded-file storage directory.
4. In the frontend terminal run `npm install` if dependencies are missing, then `npm run build` and `npm start`.
5. Keep the backend running on port 8081 as before.
6. Open `/documents`, click a row's three-dot button, then test Preview, Download, Rename, Version history, Access settings, and Delete.

The menu portal change does not add a new npm dependency.
