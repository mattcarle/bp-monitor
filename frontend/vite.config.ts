import { existsSync, readFileSync } from 'node:fs';
import { defineConfig, loadEnv } from 'vite';
import react from '@vitejs/plugin-react';

// The dev backend (see ../src/main/resources/application.yml). It serves HTTPS with the dev certificate in ../certs unless
// started with SSL_ENABLED=false; set BACKEND_URL=http://localhost:8082 in that case.
const backend = process.env.BACKEND_URL || 'https://localhost:8082';

// Self-signed dev certificate (../certs, git-ignored) so the dev site is served over HTTPS (needed for the Secure session
// cookie and the https links in emails). ../certs/dev-*.pem also covers the LAN address, so a phone can open
// https://<LAN IP>:5175/bp-monitor/ - see the README to create it; otherwise the localhost cert is used.
// Only used by the dev server.
const pick = (name: string) => (existsSync(`../certs/dev-${name}.pem`) ? `../certs/dev-${name}.pem` : `../certs/localhost-${name}.pem`);
const devHttps = () =>
  existsSync(pick('key')) && existsSync(pick('cert')) ? { key: readFileSync(pick('key')), cert: readFileSync(pick('cert')) } : undefined;

export default defineConfig(({ mode, command }) => {
  const env = loadEnv(mode, process.cwd(), '');

  // Deployed, the app is served at https://<domain>/bp-monitor/ behind the shared carle7-edge proxy
  // (see frontend/Caddyfile), not the site root, so every built asset reference needs this prefix.
  // Keep in sync with frontend/Dockerfile's APP_BASE_PATH and the Caddyfile.
  const basePath = env.APP_BASE_PATH || '/bp-monitor/';
  const apiPathPrefix = basePath.replace(/\/$/, '');

  return {
    base: basePath,
    plugins: [
      react(),
      {
        // React Router shows the main page as "<base>" (no trailing slash), which Vite's dev server refuses on a refresh.
        // Redirect to "<base>/" - what Caddy does in production (see Caddyfile).
        name: 'redirect-base-without-slash',
        configureServer(server) {
          server.middlewares.use((req, res, next) => {
            const [path, query] = (req.url ?? '').split('?');
            if (path === apiPathPrefix) {
              res.statusCode = 308;
              res.setHeader('Location', `${basePath}${query ? '?' + query : ''}`);
              res.end();
            } else {
              next();
            }
          });
        },
      },
    ],
    server: {
      port: 5175,
      strictPort: true,
      // listen on every network interface, so the dev server can be opened from a phone on the LAN
      host: true,
      https: command === 'serve' ? devHttps() : undefined,
      // The frontend calls <basePath>/api/... in dev too (as deployed); the backend itself is mapped at
      // bare /api, so the prefix is stripped.
      proxy: {
        [`${apiPathPrefix}/api`]: {
          target: backend,
          secure: false, // self-signed dev certificate
          rewrite: (path: string) => path.replace(new RegExp(`^${apiPathPrefix}`), ''),
        },
      },
    },
  };
});
