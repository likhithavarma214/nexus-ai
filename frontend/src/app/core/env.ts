/** Where the Spring Boot API lives. Local dev talks to :8081; any other host uses same-origin /api (proxied by the host, see netlify.toml). */
const local = typeof location !== 'undefined' && ['localhost', '127.0.0.1'].includes(location.hostname);
export const API_ORIGIN = local ? 'http://localhost:8081' : '';
export const API_BASE = API_ORIGIN + '/api/v1';
