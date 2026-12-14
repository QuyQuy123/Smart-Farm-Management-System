export function permissionForPath(path) {
  if (/^\/(dashboard|system-map|energy|accountant-dashboard|owner-dashboard)(\/|$)/.test(path)) return 'dashboard.view';
  if (/^\/(areas|barns)$/.test(path) || /^\/areas\//.test(path)) return 'farm.view';
  if (/^\/(barns\/|cycles\/history)/.test(path)) return 'farm.view';
  if (/^\/(cycles|batches)$/.test(path)) return 'farm.view';
  if (/^\/(today-tasks|journal|tasks)(\/|$)/.test(path)) return 'journal.access';
  if (/^\/inventory(\/|$)/.test(path)) return 'inventory.view';
  if (/^\/(transfers|internal-stock)(\/|$)/.test(path)) return 'stock.view';
  if (/^\/purchases(\/|$)/.test(path)) return 'purchase.view';
  if (/^\/sales(\/|$)/.test(path)) return 'sales.view';
  if (/^\/reports(\/|$)/.test(path)) return 'reports.view';
  if (/^\/(?:view\/)?iot(\/|$)/.test(path)) return 'iot.view';
  return null;
}
