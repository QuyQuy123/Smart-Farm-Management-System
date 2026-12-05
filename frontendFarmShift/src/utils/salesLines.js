export const salesGenderLabel = gender => ({ MALE: 'Trống', FEMALE: 'Mái', MIXED: 'Xô' })[gender] || 'Chưa phân loại';
export function salesLineGender(line) {
  if (line.gender || line.ocrGender) return line.gender || line.ocrGender;
  if (line.maleQuantity === '' || line.maleQuantity == null || line.femaleQuantity === '' || line.femaleQuantity == null) return null;
  return Number(line.maleQuantity) > 0 && Number(line.femaleQuantity) === 0 ? 'MALE'
    : Number(line.femaleQuantity) > 0 && Number(line.maleQuantity) === 0 ? 'FEMALE' : null;
}
export const salesGroups = flocks => ['MALE', 'FEMALE', 'MIXED'].map(gender => ({ gender,
  quantity: flocks.filter(flock => flock.gender === gender).reduce((sum, flock) => sum + Number(flock.quantity), 0),
})).filter(group => group.quantity > 0);

// Editing restores sold quantities to their original type before checking the replacement lines.
export function editableSalesFlocks(flocks, previousLines = []) {
  const result = flocks.map(flock => ({ ...flock }));
  const restore = (quantity, gender, id) => {
    const target = result.find(flock => id ? String(flock.id) === String(id) : !gender || flock.gender === gender);
    if (target) target.quantity += Number(quantity || 0);
  };
  for (const line of previousLines) {
    const gender = salesLineGender(line);
    if (line.flockId || gender) restore(line.quantity, gender, line.flockId);
    else if (line.maleQuantity != null && line.femaleQuantity != null) {
      restore(line.maleQuantity, 'MALE'); restore(line.femaleQuantity, 'FEMALE');
    } else restore(line.quantity);
  }
  return result.filter(flock => flock.quantity > 0 || previousLines.some(line => String(line.flockId) === String(flock.id)));
}

export const emptySalesLine = () => ({ flockId: '', gender: '', quantity: '', totalWeight: '', unitPrice: '', maleQuantity: '', femaleQuantity: '' });

// Reserve other lines in their display order, including whole-cycle allocations.
export function remainingForSalesLine(flocks, lines, index) {
  const stock = new Map(flocks.map(flock => [String(flock.id), Number(flock.quantity)]));
  lines.forEach((line, other) => {
    if (other === index) return;
    let remaining = Math.max(0, Number(line.quantity) || 0);
    let males = Number(line.maleQuantity), females = Number(line.femaleQuantity);
    const classified = line.maleQuantity !== '' && line.maleQuantity != null && line.femaleQuantity !== '' && line.femaleQuantity != null;
    for (const flock of flocks) {
      const id = String(flock.id);
      if (line.flockId && String(line.flockId) !== id) continue;
      if (!line.flockId && salesLineGender(line) && flock.gender !== salesLineGender(line)) continue;
      const wanted = classified && !line.flockId && !line.gender ? (flock.gender === 'MALE' ? males : flock.gender === 'FEMALE' ? females : 0) : remaining;
      const taken = Math.max(0, Math.min(wanted, remaining, stock.get(id)));
      stock.set(id, stock.get(id) - taken); remaining -= taken;
      if (flock.gender === 'MALE') males -= taken;
      if (flock.gender === 'FEMALE') females -= taken;
    }
  });
  if (lines[index].flockId) return stock.get(String(lines[index].flockId));
  const gender = salesLineGender(lines[index]);
  return flocks.filter(flock => !gender || flock.gender === gender)
    .reduce((sum, flock) => sum + stock.get(String(flock.id)), 0);
}

