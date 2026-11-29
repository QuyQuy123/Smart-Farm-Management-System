export const emptySalesLine = () => ({ flockId: '', quantity: '', totalWeight: '', unitPrice: '', maleQuantity: '', femaleQuantity: '' });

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
      const wanted = classified && !line.flockId ? (flock.gender === 'MALE' ? males : flock.gender === 'FEMALE' ? females : 0) : remaining;
      const taken = Math.max(0, Math.min(wanted, remaining, stock.get(id)));
      stock.set(id, stock.get(id) - taken); remaining -= taken;
      if (flock.gender === 'MALE') males -= taken;
      if (flock.gender === 'FEMALE') females -= taken;
    }
  });
  if (lines[index].flockId) return stock.get(String(lines[index].flockId));
  const gender = lines[index].ocrGender;
  return flocks.filter(flock => !gender || flock.gender === gender)
    .reduce((sum, flock) => sum + stock.get(String(flock.id)), 0);
}

