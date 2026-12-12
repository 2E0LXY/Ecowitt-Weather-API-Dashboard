const fs = require('fs');
const path = require('path');

const root = path.resolve(__dirname, '..');
const dist = path.join(root, 'dist');

fs.rmSync(dist, { recursive: true, force: true });
fs.mkdirSync(dist, { recursive: true });

let html = fs.readFileSync(path.join(root, 'static', 'weather.html'), 'utf8');
if (process.env.DASHBOARD_API_BASE) {
  const base = new URL(process.env.DASHBOARD_API_BASE);
  if (base.protocol !== 'https:' || base.username || base.password || base.search || base.hash) {
    throw new Error('Expected a plain HTTPS backend URL');
  }
  html = html.replace("BACKEND_API_CANDIDATE_BASES: ['', '/weather-dashboard']",
    () => 'BACKEND_API_CANDIDATE_BASES: ' + JSON.stringify([base.href.replace(/\/$/, '')]));
} else {
  console.warn('DASHBOARD_API_BASE missing. Bundled assets require a same-origin API.');
}
fs.writeFileSync(path.join(dist, 'index.html'), html);

fs.writeFileSync(
  path.join(dist, 'assetlinks-placeholder.txt'),
  'This Android build bundles the dashboard locally and uses the configured FastAPI backend for API calls.\n'
);

console.log(`Built Capacitor web assets in ${dist}`);
