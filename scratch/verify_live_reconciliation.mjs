import { chromium } from '/Users/nitheeshvellaiyan/.nvm/versions/node/v24.5.0/lib/node_modules/playwright/index.mjs';
import fs from 'fs';

const BASE_URL = 'http://localhost:4174';
const envText = fs.readFileSync('.env', 'utf8');
const getEnv = (key) => (envText.match(new RegExp(`^${key}=(.*)$`, 'm'))?.[1] || '').trim();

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

  const navLinks = await page.evaluate(() =>
    [...document.querySelectorAll('aside a, nav a')].map((a) => `${a.innerText.trim()} -> ${a.getAttribute('href')}`)
  );
  const overviewHasStrayNull = await page.evaluate(() => document.body.innerText.includes('\nnull\n'));

  const checkRoute = async (path) => {
    await page.goto(`${BASE_URL}${path}`, { waitUntil: 'networkidle' });
    await page.waitForTimeout(600);
    return await page.evaluate(() => ({
      url: location.pathname,
      h1: document.querySelector('h1')?.innerText?.trim(),
      buttons: [...document.querySelectorAll('button, a.btn')].map((b) => b.innerText.trim()).filter(Boolean),
      tables: document.querySelectorAll('table').length,
      rows: document.querySelectorAll('table tbody tr').length,
    }));
  };

  const results = {
    navLinks,
    overviewHasStrayNull,
    employees: await checkRoute('/employees'),
    employeesNew: await checkRoute('/employees/new'),
    teams: await checkRoute('/teams'),
    dutyHistory: await checkRoute('/duty-history'),
    holidays: await checkRoute('/holidays'),
    holidayDetail1: await checkRoute('/holidays/1'),
    roster: await checkRoute('/roster'),
    standby: await checkRoute('/standby'),
  };

  // Verify role options in /employees/new
  await page.goto(`${BASE_URL}/employees/new`, { waitUntil: 'networkidle' });
  await page.waitForTimeout(400);
  results.employeeRoleOptions = await page.evaluate(() => {
    const sel = document.querySelector('select[name="roleCode"]');
    return sel ? [...sel.options].map((o) => o.value) : [];
  });

  // Verify holiday selection on /roster when entering 2026-12-01..2026-12-31
  await page.goto(`${BASE_URL}/roster`, { waitUntil: 'networkidle' });
  await page.waitForTimeout(400);
  await page.fill('input[name="startDate"]', '2026-12-01');
  await page.fill('input[name="endDate"]', '2026-12-31');
  await page.dispatchEvent('input[name="endDate"]', 'change');
  await page.waitForTimeout(700);
  results.rosterPeriodHolidayCheckboxes = await page.evaluate(() =>
    [...document.querySelectorAll('input[name="holidayIds"]')].map((cb) => cb.parentElement?.innerText?.trim())
  );

  // Verify Bulk CSV Preview via API inside authenticated session
  results.bulkPreview = await page.evaluate(async () => {
    const csrf = document.cookie.match(/XSRF-TOKEN=([^;]+)/)?.[1] || '';
    const r = await fetch('/api/v1/holidays/import/preview', {
      method: 'POST',
      credentials: 'include',
      headers: { 'Content-Type': 'application/json', 'X-CSRF-TOKEN': decodeURIComponent(csrf) },
      body: JSON.stringify({
        csvContent: 'holiday_name,holiday_date,description,category,primary_required,standby_required,status\nNew Year 2027,2027-01-01,Test,PUBLIC,1,1,ACTIVE\nBad,invalid-date,Bad,PUBLIC,0,0,ACTIVE\n'
      })
    });
    return { status: r.status, body: await r.json().catch(() => null) };
  });

  console.log(JSON.stringify(results, null, 2));
  await browser.close();
}

run().catch((e) => { console.error(e); process.exit(1); });
