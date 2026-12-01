import { chromium } from '/Users/nitheeshvellaiyan/.nvm/versions/node/v24.5.0/lib/node_modules/playwright/index.mjs';

const BASE_URL = 'http://localhost:4174';

async function run() {
  const browser = await chromium.launch({ headless: true });
  const results = {};

  for (const role of ['ADMIN', 'MANAGER', 'TEAM_LEAD', 'MEMBER']) {
    const context = await browser.newContext({ viewport: { width: 1440, height: 900 } });
    const page = await context.newPage();

    await page.goto(`${BASE_URL}/login`, { waitUntil: 'networkidle' });
    await page.waitForSelector('details summary', { timeout: 5000 });

    const devSelectorVisible = await page.locator('details summary').innerText();
    const row = page.locator('details li', { hasText: role }).first();
    await row.locator('button', { hasText: 'Fill' }).click();

    await Promise.all([
      page.waitForURL((u) => !u.pathname.includes('/login'), { timeout: 10000 }),
      page.click('button[type="submit"]')
    ]);
    await page.waitForTimeout(700);

    const navLinks = await page.evaluate(() =>
      [...document.querySelectorAll('aside a, nav a')].map((a) => `${a.innerText.trim()} (${a.getAttribute('href')})`)
    );

    const apiChecks = await page.evaluate(async () => {
      const meRes = await fetch('/api/v2/session/me', { credentials: 'include' });
      const me = await meRes.json();
      const auditRes = await fetch('/api/v2/audit-events?page=0&pageSize=1', { credentials: 'include' });
      const empRes = await fetch('/api/v2/employees?page=0&pageSize=1', { credentials: 'include' });
      const availRes = await fetch('/api/v1/availability?page=0&pageSize=1', { credentials: 'include' });
      return {
        username: me.user?.username,
        roles: me.user?.roles,
        scopes: me.user?.scopes,
        hasReplacementApprove: (me.user?.permissions || []).includes('REPLACEMENT.APPROVE'),
        hasRosterPublish: (me.user?.permissions || []).includes('ROSTER.PUBLISH'),
        auditStatus: auditRes.status,
        employeesStatus: empRes.status,
        availabilityStatus: availRes.status
      };
    });

    results[role] = { devSelectorVisible, navLinks, apiChecks };
    await context.close();
  }

  console.log(JSON.stringify(results, null, 2));
  await browser.close();
}

run().catch((e) => { console.error(e); process.exit(1); });
