import { chromium } from '/Users/nitheeshvellaiyan/.nvm/versions/node/v24.5.0/lib/node_modules/playwright/index.mjs';
import fs from 'fs';

const BASE_URL = 'http://localhost:4174';
const envText = fs.readFileSync('.env', 'utf8');
const getEnv = (key) => (envText.match(new RegExp(`^${key}=(.*)$`, 'm'))?.[1] || '').trim();

const out = { dropdowns: {}, subroutes: {}, popovers: {} };

async function getDropdowns(page) {
  return await page.evaluate(() => {
    const clean = (s) => (s || '').replace(/\s+/g, ' ').trim();
    return [...document.querySelectorAll('select')].map((s) => {
      const id = s.id;
      let label = '';
      if (id) {
        const l = document.querySelector(`label[for="${CSS.escape(id)}"]`);
        if (l) label = clean(l.innerText);
      }
      if (!label) {
        const l = s.closest('.field, .form-group, div')?.querySelector('label');
        if (l) label = clean(l.innerText);
      }
      return {
        label: label || s.name || s.id,
        options: [...s.options].map((o) => ({ value: o.value, text: clean(o.text) }))
      };
    });
  });
}

async function getSummary(page) {
  return await page.evaluate(() => {
    const clean = (s) => (s || '').replace(/\s+/g, ' ').trim();
    const visible = (el) => {
      const st = window.getComputedStyle(el);
      const r = el.getBoundingClientRect();
      return st.display !== 'none' && st.visibility !== 'hidden' && r.width > 0 && r.height > 0;
    };
    return {
      url: location.pathname,
      headings: [...document.querySelectorAll('h1,h2,h3')].filter(visible).map(h => `${h.tagName}:${clean(h.innerText)}`),
      buttons: [...document.querySelectorAll('button,a.btn')].filter(visible).map(b => clean(b.innerText || b.getAttribute('aria-label'))).filter(Boolean),
      inputs: [...document.querySelectorAll('input,select,textarea')].filter(visible).map(i => ({
        tag: i.tagName, type: i.type, name: i.name, id: i.id, placeholder: i.placeholder
      })),
      tables: [...document.querySelectorAll('table')].filter(visible).map(t => ({
        headers: [...t.querySelectorAll('thead th')].map(th => clean(th.innerText)),
        rows: t.querySelectorAll('tbody tr').length
      })),
      badges: [...new Set([...document.querySelectorAll('[class*="badge"],[class*="status"],[class*="pill"]')].filter(visible).map(b => clean(b.innerText)).filter(Boolean))]
    };
  });
}

async function run() {
  const browser = await chromium.launch({ headless: true });
  const page = await browser.newPage({ viewport: { width: 1440, height: 900 } });

  await page.goto(`${BASE_URL}/login`, { waitUntil: 'networkidle' });
  await page.fill('input[type=text]', getEnv('INITIAL_ADMIN_USERNAME'));
  await page.fill('input[type=password]', getEnv('INITIAL_ADMIN_PASSWORD'));
  await Promise.all([
    page.waitForURL((u) => !u.pathname.includes('/login'), { timeout: 10000 }),
    page.click('button[type=submit]')
  ]);
  await page.waitForTimeout(800);

  // Dropdowns on key pages
  for (const [name, p] of [
    ['availability', '/availability'],
    ['holidaysNew', '/holidays/new'],
    ['roster', '/roster'],
    ['replacements', '/replacements'],
    ['replacementsNew', '/replacements/new'],
    ['handover', '/handover'],
    ['help', '/help'],
    ['helpNew', '/help/manage/new']
  ]) {
    await page.goto(`${BASE_URL}${p}`, { waitUntil: 'networkidle' });
    await page.waitForTimeout(500);
    out.dropdowns[name] = await getDropdowns(page);
    if (name === 'helpNew') {
      out.subroutes.helpNew = await getSummary(page);
    }
  }

  // Roster subroutes
  for (const [name, p] of [
    ['rosterGenerate', '/roster/1/generate'],
    ['rosterDraft', '/roster/1/draft'],
    ['rosterHistory', '/roster/1/history'],
    ['rosterAssign', '/roster/1/versions/1/assign'],
    ['rosterPublish', '/roster/1/versions/1/publish']
  ]) {
    await page.goto(`${BASE_URL}${p}`, { waitUntil: 'networkidle' });
    await page.waitForTimeout(500);
    out.subroutes[name] = await getSummary(page);
    out.dropdowns[name] = await getDropdowns(page);
  }

  // Quick jump modal
  await page.goto(`${BASE_URL}/`, { waitUntil: 'networkidle' });
  await page.waitForTimeout(400);
  await page.click('button[aria-label="Quick jump (Ctrl+K)"]');
  await page.waitForTimeout(300);
  out.popovers.quickJump = await page.evaluate(() => {
    const dlg = document.querySelector('[role="dialog"], .modal, .quick-jump');
    return dlg ? dlg.innerText.replace(/\s+/g, ' ').trim().slice(0, 500) : 'not found';
  });

  fs.writeFileSync('scratch/modals_inventory.json', JSON.stringify(out, null, 2));
  await browser.close();
  console.log('Modals & subroutes inspection complete.');
}

run().catch((e) => { console.error(e); process.exit(1); });
