import { chromium } from '/Users/nitheeshvellaiyan/.nvm/versions/node/v24.5.0/lib/node_modules/playwright/index.mjs';
import fs from 'fs';
import path from 'path';

const mdPath = path.resolve('ROSTER_COMPLETE_APPLICATION_OWNER_HANDBOOK.md');
const pdfPath = path.resolve('ROSTER_COMPLETE_APPLICATION_OWNER_HANDBOOK.pdf');
const md = fs.readFileSync(mdPath, 'utf8');

function escapeHtml(s) {
  return s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
}

function inlineMd(s) {
  s = escapeHtml(s);
  s = s.replace(/!\[([^\]]*)\]\(([^)]+)\)/g, (_, alt, src) => {
    const abs = path.resolve(src);
    return `<div class="img-wrap"><img src="file://${abs}" alt="${alt}" /></div>`;
  });
  s = s.replace(/\[([^\]]+)\]\(([^)]+)\)/g, '<a href="$2">$1</a>');
  s = s.replace(/`([^`]+)`/g, '<code>$1</code>');
  s = s.replace(/\*\*([^*]+)\*\*/g, '<strong>$1</strong>');
  s = s.replace(/\*([^*]+)\*/g, '<em>$1</em>');
  return s;
}

function mdToHtml(markdown) {
  const lines = markdown.split('\n');
  let html = '';
  let i = 0;

  while (i < lines.length) {
    const line = lines[i];

    // Code block
    if (line.startsWith('```')) {
      let code = [];
      i++;
      while (i < lines.length && !lines[i].startsWith('```')) {
        code.push(escapeHtml(lines[i]));
        i++;
      }
      html += `<pre><code>${code.join('\n')}</code></pre>\n`;
      i++;
      continue;
    }

    // Horizontal rule
    if (/^---+$/.test(line.trim())) {
      html += '<hr />\n';
      i++;
      continue;
    }

    // Headings
    const hMatch = line.match(/^(#{1,4})\s+(.*)$/);
    if (hMatch) {
      const level = hMatch[1].length;
      const text = hMatch[2].trim();
      const id = text.toLowerCase().replace(/[^a-z0-9\s-]/g, '').replace(/\s+/g, '-');
      html += `<h${level} id="${id}">${inlineMd(text)}</h${level}>\n`;
      i++;
      continue;
    }

    // Table
    if (line.trim().startsWith('|') && i + 1 < lines.length && lines[i + 1].trim().startsWith('|---')) {
      const headers = line.trim().slice(1, -1).split('|').map((c) => c.trim());
      i += 2; // skip header and separator
      let rows = [];
      while (i < lines.length && lines[i].trim().startsWith('|')) {
        rows.push(lines[i].trim().slice(1, -1).split('|').map((c) => c.trim()));
        i++;
      }
      html += '<table><thead><tr>' + headers.map((h) => `<th>${inlineMd(h)}</th>`).join('') + '</tr></thead><tbody>';
      for (const r of rows) {
        html += '<tr>' + r.map((c) => `<td>${inlineMd(c)}</td>`).join('') + '</tr>';
      }
      html += '</tbody></table>\n';
      continue;
    }

    // Blockquote
    if (line.startsWith('>')) {
      let bq = [];
      while (i < lines.length && lines[i].startsWith('>')) {
        bq.push(inlineMd(lines[i].replace(/^>\s?/, '')));
        i++;
      }
      html += `<blockquote>${bq.join('<br />')}</blockquote>\n`;
      continue;
    }

    // Unordered list
    if (/^\s*[-*]\s+/.test(line)) {
      let items = [];
      while (i < lines.length && /^\s*[-*]\s+/.test(lines[i])) {
        items.push(`<li>${inlineMd(lines[i].replace(/^\s*[-*]\s+/, ''))}</li>`);
        i++;
      }
      html += `<ul>${items.join('')}</ul>\n`;
      continue;
    }

    // Ordered list
    if (/^\s*\d+\.\s+/.test(line)) {
      let items = [];
      while (i < lines.length && /^\s*\d+\.\s+/.test(lines[i])) {
        items.push(`<li>${inlineMd(lines[i].replace(/^\s*\d+\.\s+/, ''))}</li>`);
        i++;
      }
      html += `<ol>${items.join('')}</ol>\n`;
      continue;
    }

    // Empty line
    if (!line.trim()) {
      i++;
      continue;
    }

    // Paragraph
    let p = [];
    while (
      i < lines.length &&
      lines[i].trim() &&
      !lines[i].startsWith('#') &&
      !lines[i].startsWith('```') &&
      !lines[i].startsWith('>') &&
      !/^---+$/.test(lines[i].trim()) &&
      !lines[i].trim().startsWith('|') &&
      !/^\s*[-*]\s+/.test(lines[i]) &&
      !/^\s*\d+\.\s+/.test(lines[i])
    ) {
      p.push(inlineMd(lines[i]));
      i++;
    }
    html += `<p>${p.join(' ')}</p>\n`;
  }
  return html;
}

const bodyHtml = mdToHtml(md);
const fullHtml = `<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8" />
<style>
  body { font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; color: #1e293b; line-height: 1.55; font-size: 11px; }
  h1 { color: #1e1b4b; border-bottom: 2px solid #4338ca; padding-bottom: 6px; margin-top: 26px; font-size: 18px; page-break-after: avoid; }
  h2 { color: #312e81; margin-top: 20px; font-size: 14px; page-break-after: avoid; }
  h3 { color: #1e293b; margin-top: 14px; font-size: 12px; page-break-after: avoid; }
  p { margin: 6px 0; }
  ul, ol { margin: 6px 0 8px 18px; padding: 0; }
  li { margin: 3px 0; }
  table { width: 100%; border-collapse: collapse; margin: 10px 0 14px; font-size: 10px; page-break-inside: auto; }
  tr { page-break-inside: avoid; }
  th { background: #eef2ff; color: #1e1b4b; text-align: left; padding: 6px 8px; border: 1px solid #cbd5e1; font-weight: 600; }
  td { padding: 5px 8px; border: 1px solid #cbd5e1; vertical-align: top; }
  pre { background: #f8fafc; border: 1px solid #e2e8f0; border-radius: 6px; padding: 10px; font-size: 9.5px; overflow-x: auto; white-space: pre-wrap; page-break-inside: avoid; }
  code { background: #f1f5f9; padding: 1px 4px; border-radius: 3px; font-size: 10px; }
  pre code { background: transparent; padding: 0; }
  blockquote { border-left: 4px solid #4338ca; background: #f8fafc; margin: 10px 0; padding: 8px 12px; color: #334155; }
  hr { border: none; border-top: 1px solid #e2e8f0; margin: 16px 0; }
  .img-wrap { margin: 10px 0; text-align: center; page-break-inside: avoid; }
  img { max-width: 96%; max-height: 430px; border: 1px solid #cbd5e1; border-radius: 6px; box-shadow: 0 2px 6px rgba(0,0,0,0.08); }
  a { color: #4338ca; text-decoration: none; }
</style>
</head>
<body>
${bodyHtml}
</body>
</html>`;

async function run() {
  const htmlPath = path.resolve('scratch/handbook_render.html');
  fs.writeFileSync(htmlPath, fullHtml);
  const browser = await chromium.launch({ headless: true });
  const page = await browser.newPage();
  await page.goto(`file://${htmlPath}`, { waitUntil: 'networkidle' });
  await page.pdf({
    path: pdfPath,
    format: 'A4',
    printBackground: true,
    displayHeaderFooter: true,
    headerTemplate: '<div style="font-size:8px;color:#64748b;width:100%;text-align:right;padding-right:15mm;">Roster — Owner\'s Handbook</div>',
    footerTemplate: '<div style="font-size:8px;color:#64748b;width:100%;text-align:center;">Page <span class="pageNumber"></span> of <span class="totalPages"></span></div>',
    margin: { top: '16mm', bottom: '16mm', left: '13mm', right: '13mm' }
  });
  await browser.close();
  console.log('PDF generated:', pdfPath, fs.statSync(pdfPath).size, 'bytes');
}

run().catch((e) => { console.error(e); process.exit(1); });
