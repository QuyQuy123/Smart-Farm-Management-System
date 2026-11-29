const normalize = value => String(value || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '')
  .replace(/đ/gi, 'd').toLowerCase().replace(/[^a-z0-9]/g, '');
const barnKey = value => normalize(value).replace(/^(?:nha|chuong|barn)/, '');
const areaKey = value => normalize(value).replace(/^(?:khunuoi|khu)/, '');
const cycleKey = value => normalize(value).replace(/^l0*(?=\d)/, '');

export function matchOcrCycle(draft, options) {
  if (!draft.barnName) return null;
  const matches = options.filter(option => option.id && /^\d+$/.test(String(option.id))
    && barnKey(option.barnName) === barnKey(draft.barnName)
    && (!draft.areaName || areaKey(option.areaName) === areaKey(draft.areaName))
    && (!draft.cycleCode || cycleKey(option.cycleCode) === cycleKey(draft.cycleCode)));
  return matches.length === 1 ? matches[0] : null;
}

const countText = value => Number.isSafeInteger(value) && value >= 0 ? String(value) : '';
const positiveText = value => typeof value === 'number' && Number.isFinite(value) && value > 0 ? String(value) : '';
const grams = value => positiveText(value) && Number.isSafeInteger(Math.round(value * 1000))
  && Math.abs(value * 1000 - Math.round(value * 1000)) < 0.000001 ? Math.round(value * 1000) : null;

export function buildOcrSalesLines(draft, flocks = []) {
  const base = { flockId: '', quantity: countText(draft.quantity), totalWeight: positiveText(draft.totalWeight),
    unitPrice: positiveText(draft.unitPrice) ? String(Math.round(draft.unitPrice)) : '',
    maleQuantity: '', femaleQuantity: '', ocrGender: null, ocrCodes: [] };
  const sourceLine = (gender, quantity, weight, codes = []) => {
    const matching = flocks.filter(flock => flock.status === 'ACTIVE' && flock.gender === gender && flock.quantity > 0);
    return { ...base, flockId: matching.length === 1 && matching[0].quantity >= quantity ? String(matching[0].id) : '',
      quantity: String(quantity), totalWeight: weight == null ? '' : String(weight / 1000),
      maleQuantity: gender === 'MALE' ? String(quantity) : '0', femaleQuantity: gender === 'FEMALE' ? String(quantity) : '0',
      ocrGender: gender, ocrCodes: codes, ocrNeedsWeight: weight == null };
  };
  const rows = (draft.weighings || []).map(row => {
    let male = row.maleQuantity, female = row.femaleQuantity;
    const reviews = row.reviewFields || [];
    if (male === row.quantity && female == null && !reviews.includes('femaleQuantity')) female = 0;
    if (female === row.quantity && male == null && !reviews.includes('maleQuantity')) male = 0;
    return { ...row, maleQuantity: male, femaleQuantity: female };
  });
  const complete = rows.length > 0 && rows.every(row => Number.isSafeInteger(row.quantity) && row.quantity > 0
    && Number.isSafeInteger(row.maleQuantity) && row.maleQuantity >= 0 && Number.isSafeInteger(row.femaleQuantity) && row.femaleQuantity >= 0
    && row.quantity === row.maleQuantity + row.femaleQuantity && (row.maleQuantity === 0 || row.femaleQuantity === 0)
    && grams(row.netWeight) > 0
    && !(row.reviewFields || []).some(field => ['quantity', 'maleQuantity', 'femaleQuantity', 'netWeight'].includes(field))
    && !(row.grossWeight != null && row.tareWeight != null
      && Math.abs(Number(row.grossWeight) - Number(row.tareWeight) - row.netWeight) > 0.001));
  if (complete) {
    const groups = new Map();
    for (const row of rows) {
      const gender = row.maleQuantity > 0 ? 'MALE' : 'FEMALE';
      const group = groups.get(gender) || { gender, quantity: 0, weight: 0, codes: [] };
      group.quantity += row.quantity; group.weight += grams(row.netWeight); group.codes.push(String(row.code ?? '?'));
      groups.set(gender, group);
    }
    const total = [...groups.values()].reduce((sum, row) => ({ quantity: sum.quantity + row.quantity, weight: sum.weight + row.weight }), { quantity: 0, weight: 0 });
    // Exact row corroboration can settle a flagged summary; conflicting totals cannot.
    if (total.quantity === draft.quantity && total.weight === grams(draft.totalWeight)
      && (draft.maleQuantity == null || (groups.get('MALE')?.quantity || 0) === draft.maleQuantity)
      && (draft.femaleQuantity == null || (groups.get('FEMALE')?.quantity || 0) === draft.femaleQuantity)) {
      return [...groups.values()].map(group => sourceLine(group.gender, group.quantity, group.weight, group.codes));
    }
  }
  // Counts do not prove separate kg. Keep each known gender as a line and require its missing kg to be entered.
  const male = draft.maleQuantity, female = draft.femaleQuantity;
  const known = Number.isSafeInteger(male) && male >= 0 && Number.isSafeInteger(female) && female >= 0
    && Number.isSafeInteger(draft.quantity) && draft.quantity > 0 && male + female === draft.quantity;
  if (known) {
    const lines = [];
    if (male > 0) lines.push(sourceLine('MALE', male, female === 0 ? grams(draft.totalWeight) : null));
    if (female > 0) lines.push(sourceLine('FEMALE', female, male === 0 ? grams(draft.totalWeight) : null));
    return lines;
  }
  return [base];
}

export function resolveSaleGender({ quantity, maleQuantity, femaleQuantity, hasGenderColumns, flock }) {
  const malePresent = maleQuantity !== '' && maleQuantity != null;
  const femalePresent = femaleQuantity !== '' && femaleQuantity != null;
  if (!hasGenderColumns && !malePresent && !femalePresent) return { maleQuantity: null, femaleQuantity: null };
  const male = Number(maleQuantity), female = Number(femaleQuantity);
  const valid = number => Number.isSafeInteger(number) && number >= 0;
  if ((malePresent && !valid(male)) || (femalePresent && !valid(female))) {
    return { error: 'Số trống và số mái phải là số nguyên không âm.' };
  }
  if (malePresent && femalePresent) {
    if (male + female !== quantity) return { error: 'Tổng số trống và số mái phải bằng số con xuất. Vui lòng đối chiếu phiếu cân.' };
    if ((flock?.gender === 'MALE' && female > 0) || (flock?.gender === 'FEMALE' && male > 0)) {
      return { error: 'Số trống/mái không phù hợp với đàn đã chọn. Vui lòng chọn lại đàn hoặc sửa số con theo phiếu.' };
    }
    return { maleQuantity: male, femaleQuantity: female };
  }
  if (flock) {
    if ((flock.gender === 'MALE' && femalePresent && female > 0) || (flock.gender === 'FEMALE' && malePresent && male > 0)) {
      return { error: 'Số trống/mái không phù hợp với đàn đã chọn. Vui lòng đối chiếu lại phiếu cân.' };
    }
    if ((flock.gender === 'MALE' && malePresent && male !== quantity)
      || (flock.gender === 'FEMALE' && femalePresent && female !== quantity)) {
      return { error: 'Số con theo giới tính của đàn đã chọn phải bằng số con xuất. Vui lòng đối chiếu lại.' };
    }
    if (flock.gender === 'MALE') return { maleQuantity: quantity, femaleQuantity: 0 };
    if (flock.gender === 'FEMALE') return { maleQuantity: 0, femaleQuantity: quantity };
    // A deliberately selected mixed flock is an explicit stock source, even if sex counts remain unknown.
    return { maleQuantity: null, femaleQuantity: null };
  }
  if (hasGenderColumns || malePresent || femalePresent) {
    return { error: 'Chưa xác định đủ số trống/mái. Vui lòng chọn rõ đàn xuất bán hoặc tạo riêng từng dòng theo loại đàn.' };
  }
  return { maleQuantity: null, femaleQuantity: null };
}
