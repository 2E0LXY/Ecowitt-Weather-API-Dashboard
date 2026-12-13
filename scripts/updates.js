(() => {
  const installed = Number('__VERSION_CODE__');
  const page = 'https://www.2e0lxy.uk/weather-android/';
  let lastCheck = 0;
  async function check() {
    if (document.hidden || Date.now() - lastCheck < 60000) return;
    lastCheck = Date.now();
    try {
      const response = await fetch(page + 'latest.json?t=' + Math.floor(Date.now()/60000), {cache:'no-store'});
      if (!response.ok) return;
      const {code, version} = await response.json();
      if (!Number.isInteger(code) || code <= installed || !/^\d+\.\d+\.\d+$/.test(version)
          || Number(localStorage.getItem('later-'+code)) > Date.now()) return;
      document.querySelector('#updateNotice')?.remove();
      const notice = document.createElement('aside');
      notice.id = 'updateNotice';
      notice.setAttribute('role','status');
      notice.style.cssText = 'position:fixed;z-index:99999;left:4%;right:4%;bottom:max(20px,env(safe-area-inset-bottom));margin:auto;max-width:430px;padding:18px;background:#102137;color:#fff;border:1px solid #64dfce;border-radius:18px;box-shadow:0 8px 32px #0009';
      notice.innerHTML = '<strong>Weather update '+version+' available</strong><div style="display:flex;justify-content:space-between;margin-top:12px"><a style="color:#70edda;padding:10px" href="'+page+'">View download ↗</a><button style="padding:10px">Remind me tomorrow</button></div>';
      notice.querySelector('button').onclick = () => {
        localStorage.setItem('later-'+code, String(Date.now()+86400000));
        notice.remove();
      };
      document.body.append(notice);
    } catch { /* Offline weather remains usable without an update check. */ }
  }
  check();
  document.addEventListener('visibilitychange',check);
  window.addEventListener('online',check);
  setInterval(check,3600000);
})();
