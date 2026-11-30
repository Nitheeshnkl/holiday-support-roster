import { chromium } from '/Users/nitheeshvellaiyan/.nvm/versions/node/v24.5.0/lib/node_modules/playwright/index.mjs';
import fs from 'fs';
import path from 'path';

const BASE_URL = 'http://localhost:4174';
const SCREENSHOT_DIR = path.resolve('docs/handbook_screenshots');
fs.mkdirSync(SCREENSHOT_DIR, { recursive: true });

// Read credentials from .env without logging them
const envText = fs.readFileSync('.env', 'utf8');
const getEnv = (key) => {
  const m = envText.match(new RegExp(`^${key}=(.*)$`, 'm'));
  return m ? m[1].trim().replace(/^['"]|['"]$/g, '') : '';
};
const USERNAME = getEnv('INITIAL_ADMIN_USERNAME');
const PASSWORD = getEnv('INITIAL_ADMIN_PASSWORD');

const report = {
  publicPages: {},
  shell: {},
  pages: {},
  errors: []
};

async function extractPageDetails(page) {
  return await page.evaluate(() => {
    const clean = (s) => (s || '').replace(/\s+/g, ' ').trim();
    const visible = (el) => {
      if (!el) return false;
      const st = window.getComputedStyle(el);
      if (st.display === 'none' || st.visibility === 'hidden' || st.opacity === '0') return false;
      const r = el.getBoundingClientRect();
      return r.width > 0 && r.height > 0;
    };

    const headings = [...document.querySelectorAll('h1, h2, h3, h4')]
      .filter(visible)
      .map((h) => ({ tag: h.tagName, text: clean(h.innerText) }));

    const buttons = [...document.querySelectorAll('button, a.btn, [role="button"]')]
      .filter(visible)
      .map((b) => ({
        text: clean(b.innerText || b.getAttribute('aria-label') || b.getAttribute('title') || ''),
        ariaLabel: b.getAttribute('aria-label') || '',
        title: b.getAttribute('title') || '',
        disabled: b.disabled || b.getAttribute('aria-disabled') === 'true',
        classes: b.className
      }))
      .filter((b) => b.text || b.ariaLabel || b.title);

    const links = [...document.querySelectorAll('main a, .main-content a, [role="main"] a')]
      .filter(visible)
      .map((a) => ({ text: clean(a.innerText), href: a.getAttribute('href') }))
      .filter((a) => a.text);

    const forms = [...document.querySelectorAll('form, .modal, [role="dialog"]')].filter(visible).map((f) => {
      const fields = [...f.querySelectorAll('input, select, textarea')].map((el) => {
        const id = el.id;
        let label = '';
        if (id) {
          const lbl = document.querySelector(`label[for="${CSS.escape(id)}"]`);
          if (lbl) label = clean(lbl.innerText);
        }
        if (!label) {
          const parentLabel = el.closest('label');
          if (parentLabel) label = clean(parentLabel.innerText);
        }
        if (!label) {
          const fieldWrap = el.closest('.field, .form-group, .form-field, div');
          const lbl = fieldWrap?.querySelector('label, .field-label');
          if (lbl) label = clean(lbl.innerText);
        }
        const options = el.tagName === 'SELECT'
          ? [...el.options].map((o) => ({ value: o.value, text: clean(o.text) }))
          : undefined;
        return {
          tag: el.tagName,
          type: el.type || '',
          name: el.name || '',
          id: id || '',
          label,
          placeholder: el.placeholder || '',
          required: el.required || false,
          options
        };
      });
      return { fields };
    });

    const tables = [...document.querySelectorAll('table')].filter(visible).map((t) => {
      const headers = [...t.querySelectorAll('thead th')].map((th) => clean(th.innerText));
      const rowCount = t.querySelectorAll('tbody tr').length;
      const sampleBadges = [...t.querySelectorAll('tbody .badge, tbody .status-badge, tbody [class*="badge"], tbody [class*="pill"], tbody [class*="status"]')]
        .slice(0, 15)
        .map((b) => clean(b.innerText));
      return { headers, rowCount, sampleBadges: [...new Set(sampleBadges)] };
    });

    const badges = [...document.querySelectorAll('.badge, .status-badge, [class*="badge"], [class*="status-pill"], [class*="tag"]')]
      .filter(visible)
      .map((b) => clean(b.innerText))
      .filter(Boolean);

    const tabs = [...document.querySelectorAll('[role="tab"], .tab, .tabs button, .tabs a')]
      .filter(visible)
      .map((t) => clean(t.innerText));

    const emptyStates = [...document.querySelectorAll('.empty-state, [class*="empty"]')]
      .filter(visible)
      .map((e) => clean(e.innerText));

    return {
      url: window.location.pathname + window.location.search,
      title: document.title,
      headings,
      tabs: [...new Set(tabs)],
      buttons: buttons.slice(0, 60),
      links: links.slice(0, 30),
      forms,
      tables,
      badges: [...new Set(badges)].slice(0, 30),
      emptyStates
    };
  });
}

async function run() {
  const browser = await chromium.launch({ headless: true });
  const context = await browser.newContext({ viewport: { width: 1440, height: 900 } });
  const page = await context.newPage();

  // 1. Login page
  await page.goto(`${BASE_URL}/login`, { waitUntil: 'networkidle' });
  await page.waitForTimeout(500);
  report.publicPages.login = await extractPageDetails(page);
  await page.screenshot({ path: path.join(SCREENSHOT_DIR, '01-login.png'), fullPage: true });

  // Forgot password page
  await page.goto(`${BASE_URL}/forgot-password`, { waitUntil: 'networkidle' });
  await page.waitForTimeout(300);
  report.publicPages.forgotPassword = await extractPageDetails(page);

  // 2. Log in
  await page.goto(`${BASE_URL}/login`, { waitUntil: 'networkidle' });
  await page.fill('input[name="username"], input[type="text"], #username', USERNAME);
  await page.fill('input[name="password"], input[type="password"], #password', PASSWORD);
  await Promise.all([
    page.waitForURL((url) => !url.pathname.includes('/login'), { timeout: 10000 }),
    page.click('button[type="submit"]')
  ]);
  await page.waitForTimeout(1000);

  // Extract Shell (sidebar + header)
  report.shell = await page.evaluate(() => {
    const clean = (s) => (s || '').replace(/\s+/g, ' ').trim();
    const navItems = [...document.querySelectorAll('nav a, aside a, .sidebar a, [class*="nav"] a')].map((a) => ({
      text: clean(a.innerText),
      href: a.getAttribute('href')
    })).filter((x) => x.text);
    const navSections = [...document.querySelectorAll('aside h2, aside h3, .sidebar-section, [class*="nav-group"], [class*="nav-section"]')]
      .map((s) => clean(s.innerText))
      .filter(Boolean);
    const headerButtons = [...document.querySelectorAll('header button, header a, .topbar button, .topbar a')]
      .map((b) => ({ text: clean(b.innerText), ariaLabel: b.getAttribute('aria-label') || '', title: b.getAttribute('title') || '' }))
      .filter((x) => x.text || x.ariaLabel || x.title);
    return { navItems, navSections, headerButtons };
  });

  // 3. Visit all primary routes
  const routesToVisit = [
    { key: 'dashboard', path: '/', shot: '02-dashboard.png' },
    { key: 'calendar', path: '/calendar', shot: '03-calendar.png' },
    { key: 'availability', path: '/availability', shot: '04-availability.png' },
    { key: 'holidays', path: '/holidays', shot: '05-holidays.png' },
    { key: 'holidaysNew', path: '/holidays/new', shot: null },
    { key: 'employees', path: '/employees', shot: '06-employees.png' },
    { key: 'employeesNew', path: '/employees/new', shot: null },
    { key: 'teams', path: '/teams', shot: '07-teams.png' },
    { key: 'authorityGrants', path: '/authority/grants', shot: '08-authority-grants.png' },
    { key: 'roster', path: '/roster', shot: '09-roster.png' },
    { key: 'replacements', path: '/replacements', shot: '10-replacements.png' },
    { key: 'replacementsNew', path: '/replacements/new', shot: null },
    { key: 'standby', path: '/standby', shot: '11-standby.png' },
    { key: 'dutyHistory', path: '/duty-history', shot: '12-duty-history.png' },
    { key: 'handover', path: '/handover', shot: '13-handover.png' },
    { key: 'notifications', path: '/notifications', shot: '14-notifications.png' },
    { key: 'help', path: '/help', shot: '15-help.png' },
    { key: 'audit', path: '/audit', shot: '16-audit.png' },
    { key: 'account', path: '/account', shot: '17-account.png' }
  ];

  for (const r of routesToVisit) {
    try {
      await page.goto(`${BASE_URL}${r.path}`, { waitUntil: 'networkidle' });
      await page.waitForTimeout(700);
      report.pages[r.key] = await extractPageDetails(page);
      if (r.shot) {
        await page.screenshot({ path: path.join(SCREENSHOT_DIR, r.shot), fullPage: true });
      }
    } catch (err) {
      report.errors.push({ route: r.path, error: err.message });
    }
  }

  // Also check if there's an existing roster period, employee detail, team-lead page, or handover modal we can inspect safely
  try {
    await page.goto(`${BASE_URL}/roster`, { waitUntil: 'networkidle' });
    await page.waitForTimeout(500);
    const firstRosterLink = await page.locator('table tbody a, a[href^="/roster/"]').first();
    if (await firstRosterLink.count() > 0) {
      const href = await firstRosterLink.getAttribute('href');
      if (href) {
        await page.goto(`${BASE_URL}${href}`, { waitUntil: 'networkidle' });
        await page.waitForTimeout(600);
        report.pages.rosterDetail = await extractPageDetails(page);
        await page.screenshot({ path: path.join(SCREENSHOT_DIR, '18-roster-detail.png'), fullPage: true });
      }
    }
  } catch (err) {
    report.errors.push({ route: 'rosterDetail', error: err.message });
  }

  try {
    await page.goto(`${BASE_URL}/teams`, { waitUntil: 'networkidle' });
    await page.waitForTimeout(500);
    const tlLink = await page.locator('a[href*="/team-leads"]').first();
    if (await tlLink.count() > 0) {
      const href = await tlLink.getAttribute('href');
      if (href) {
        await page.goto(`${BASE_URL}${href}`, { waitUntil: 'networkidle' });
        await page.waitForTimeout(600);
        report.pages.teamLeads = await extractPageDetails(page);
        await page.screenshot({ path: path.join(SCREENSHOT_DIR, '19-team-leads.png'), fullPage: true });
      }
    }
  } catch (err) {
    report.errors.push({ route: 'teamLeads', error: err.message });
  }

  // Check employee detail
  try {
    await page.goto(`${BASE_URL}/employees`, { waitUntil: 'networkidle' });
    await page.waitForTimeout(500);
    const empLink = await page.locator('a[href^="/employees/"]').filter({ hasNotText: 'Add' }).first();
    if (await empLink.count() > 0) {
      const href = await empLink.getAttribute('href');
      if (href && href !== '/employees/new') {
        await page.goto(`${BASE_URL}${href}`, { waitUntil: 'networkidle' });
        await page.waitForTimeout(600);
        report.pages.employeeDetail = await extractPageDetails(page);
        await page.screenshot({ path: path.join(SCREENSHOT_DIR, '20-employee-detail.png'), fullPage: true });
      }
    }
  } catch (err) {
    report.errors.push({ route: 'employeeDetail', error: err.message });
  }

  fs.writeFileSync('scratch/ui_inventory.json', JSON.stringify(report, null, 2));
  await browser.close();
  console.log('UI inspection complete. Errors:', report.errors.length);
}

run().catch((e) => {
  console.error(e);
  process.exit(1);
});
