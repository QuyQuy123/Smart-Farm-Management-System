// Offline only: run the existing form mapper against saved OCR drafts, never save sales.
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';
import crypto from 'node:crypto';

const out = path.dirname(fileURLToPath(import.meta.url));
let repo = out;
while (!fs.existsSync(path.join(repo, 'frontendFarmShift'))) {
  const parent = path.dirname(repo);
  if (parent === repo) throw new Error('Workspace not found');
  repo = parent;
}
const source = path.join(repo, 'frontendFarmShift/src/utils/salesOcr.js');
const { buildOcrSalesLines } = await import(pathToFileURL(source));
const golden = JSON.parse(fs.readFileSync(path.join(out, 'golden.json'), 'utf8'));
const records = golden.invoices.map(entry => {
  const record = JSON.parse(fs.readFileSync(path.join(out, 'results', `${entry.id}.json`), 'utf8'));
  if (!record.success) return { id: entry.id, success: false, lines: [] };
  try {
    return { id: entry.id, success: true, lines: buildOcrSalesLines(record.result) };
  } catch (error) {
    return { id: entry.id, success: false, error: error.message, lines: [] };
  }
});
fs.writeFileSync(path.join(out, 'frontend_sales_lines.json'), JSON.stringify({
  source_sha256: crypto.createHash('sha256').update(fs.readFileSync(source)).digest('hex'), records,
}, null, 2));
console.log(`Mapped ${records.filter(row => row.success).length}/${records.length} drafts offline`);
