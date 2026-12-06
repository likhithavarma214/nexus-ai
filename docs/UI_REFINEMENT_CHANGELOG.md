# Nexus AI UI refinement

## Included
- Replaced the plain sign-in card with a responsive split-screen experience, burgundy document-intelligence visual, animated orbit/core elements, floating document and insight cards, and a more polished sign-in panel.
- Kept the existing authentication service and demo-account autofill behavior.
- Replaced the browser `prompt()` profile editor with a branded in-app modal. Display name is editable; email and role are shown read-only because the current profile API only updates the display name.
- Added fixed-viewport app layout and hidden scrollbar styling while retaining scrolling inside the content region and sidebar where needed.
- Replaced the dashboard's visible localhost backend error with user-friendly wording. Local API URLs remain in development service configuration and are not displayed in the UI.

## Validation status
- Static source checks: balanced delimiters in modified TypeScript and template files; profile update API signature matches the component call.
- Angular production build and browser interaction tests were not run in this environment because dependencies were not present and `npm install` did not complete before timeout. Run `npm install` and `npm run build` locally before replacing your working copy.

## Notes
- No API behavior was added for changing email or role; these remain read-only in the edit profile modal.
- The animated login illustration is CSS-based, so it does not require external image assets or introduce a character/mascot.
