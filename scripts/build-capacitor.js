const fs = require('fs');
const path = require('path');

const root = path.resolve(__dirname, '..');
const dist = path.join(root, 'dist');

fs.rmSync(dist, { recursive: true, force: true });
fs.mkdirSync(dist, { recursive: true });

let html = fs.readFileSync(path.join(root, 'static', 'weather.html'), 'utf8');
// The site navigation and approved web layout are maintained by the web host.
html = html.replace(/<script src="\/(global-nav|weather-approved)\.js[^"]*"><\/script>/g, '')
  .replace(/<link [^>]*href="\/(radio-theme|weather-approved)\.css[^"]*">/g, '')
  .replace(/<link [^>]*href="\/weather-tailwind.css[^"]*">/, '<link rel="stylesheet" href="dashboard.css">');
require('child_process').execFileSync(process.execPath, [
  require.resolve('tailwindcss/lib/cli.js'), '--content', 'static/weather.html', '--output', 'dist/dashboard.css', '--minify'
]);
fs.copyFileSync('node_modules/chart.js/dist/chart.umd.js', path.join(dist, 'chart.js'));
const fonts = ['regular','bold','fill'];
for (const weight of fonts) {
  fs.cpSync('node_modules/@phosphor-icons/web/src/' + weight, path.join(dist, weight), {
    recursive: true, filter: name => !/\.(svg|json)$/.test(name)
  });
}
html = html.replace('https://cdn.jsdelivr.net/npm/chart.js', 'chart.js')
  .replace('<script src="https://unpkg.com/@phosphor-icons/web"></script>',
    fonts.map(w => '<link rel="stylesheet" href="' + w + '/style.css">').join(''));
if (process.env.DASHBOARD_API_BASE) {
  const base = new URL(process.env.DASHBOARD_API_BASE);
  if (base.protocol !== 'https:' || base.username || base.password || base.search || base.hash) {
    throw new Error('Expected a plain HTTPS backend URL');
  }
  html = html.replace("BACKEND_API_CANDIDATE_BASES: ['', '/weather-dashboard']",
    () => 'BACKEND_API_CANDIDATE_BASES: ' + JSON.stringify([base.href.replace(/\/$/, '')]));
} else {
  throw new Error('Set DASHBOARD_API_BASE to your HTTPS server');
}
const code = Number(process.env.VERSION_CODE || 0);
if (!Number.isSafeInteger(code)) throw Error('Invalid build number');
const updateScript = fs.readFileSync(path.join(root,'scripts/updates.js'),'utf8');
fs.writeFileSync(path.join(dist,'updates.js'), updateScript.replace('__VERSION_CODE__',String(code)));
html = html.replace(/<a href="\/weather-android\/" id="android-download"[^>]*>[^<]*<\/a>/, '')
  .replace('</body>', '<script src="updates.js"></script></body>')
  .replace(/<button id="bsky-btn"[\s\S]*?<\/button>/, '<a href="https://www.2e0lxy.uk/weather-android/#privacy">Privacy</a>')
  .replace(/<link href="https:\/\/fonts.googleapis.com[^>]*>/g,'');
fs.writeFileSync(path.join(dist, 'index.html'), html);

fs.writeFileSync(
  path.join(dist, 'assetlinks-placeholder.txt'),
  'This Android build bundles the dashboard locally and uses the configured FastAPI backend for API calls.\n'
);

console.log(`Built Capacitor web assets in ${dist}`);
