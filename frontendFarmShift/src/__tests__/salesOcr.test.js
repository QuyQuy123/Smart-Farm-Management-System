import { expect, it } from 'vitest';
import { buildOcrSalesLines, matchOcrCycle, resolveSaleGender } from '../utils/salesOcr';
import { remainingForSalesLine } from '../utils/salesLines';

const separateGenderSlip = {
 quantity: 600, totalWeight: 1080, maleQuantity: 300, femaleQuantity: 300, unitPrice: 78000,
 weighings: [185, 190, 185, 175, 175, 170].map((weight, index) => ({ code: String(index + 1),
  quantity: 100, netWeight: weight, maleQuantity: index < 3 ? 100 : 0, femaleQuantity: index < 3 ? 0 : 100 }))
};

it('groups only proven single-sex weighing rows and keeps their exact net weights', () => {
 const lines = buildOcrSalesLines(separateGenderSlip, [
  { id: 11, gender: 'MALE', status: 'ACTIVE', quantity: 423 }, { id: 12, gender: 'FEMALE', status: 'ACTIVE', quantity: 931 }
 ]);
 expect(lines).toEqual([
  expect.objectContaining({ flockId: '', gender: 'MALE', quantity: '300', totalWeight: '560', unitPrice: '78000', maleQuantity: '300', femaleQuantity: '0', ocrGender: 'MALE' }),
  expect.objectContaining({ flockId: '', gender: 'FEMALE', quantity: '300', totalWeight: '520', unitPrice: '78000', maleQuantity: '0', femaleQuantity: '300', ocrGender: 'FEMALE' })
 ]);
 expect(lines.reduce((sum, line) => sum + Number(line.totalWeight) * Number(line.unitPrice), 0)).toBe(84240000);
});
it('does not guess separate gender weights from a mixed weighing or conflicting summary', () => {
 const mixed = { ...separateGenderSlip, weighings: [{ quantity: 600, netWeight: 1080, maleQuantity: 300, femaleQuantity: 300 }] };
 for (const draft of [mixed, { ...separateGenderSlip, totalWeight: 1081 },
  { ...separateGenderSlip, weighings: separateGenderSlip.weighings.map((row, index) => index ? row : { ...row, netWeight: null }) }]) {
  const lines = buildOcrSalesLines(draft);
  expect(lines).toHaveLength(2);
  expect(lines.map(line => line.totalWeight)).toEqual(['', '']);
  expect(lines.map(line => line.quantity)).toEqual(['300', '300']);
 }
 const corroborated = buildOcrSalesLines({ ...separateGenderSlip, reviewFields: ['quantity', 'maleQuantity', 'femaleQuantity', 'weighings'] });
 expect(corroborated.map(line => line.totalWeight)).toEqual(['560', '520']);
});
it('leaves ambiguous or insufficient flock matches for explicit review', () => {
 const lines = buildOcrSalesLines(separateGenderSlip, [
  { id: 11, gender: 'MALE', status: 'ACTIVE', quantity: 423 }, { id: 14, gender: 'MALE', status: 'ACTIVE', quantity: 100 },
  { id: 12, gender: 'FEMALE', status: 'ACTIVE', quantity: 200 }, { id: 13, gender: 'MIXED', status: 'ACTIVE', quantity: 1000 }
 ]);
 expect(lines.every(line => line.flockId === '')).toBe(true);
 expect(lines.map(line => line.ocrGender)).toEqual(['MALE', 'FEMALE']);
});
it('fills all only from matching gender stock for an automatically allocated OCR line', () => {
 const flocks = [
  { id: 11, gender: 'MALE', status: 'ACTIVE', quantity: 100 },
  { id: 14, gender: 'MALE', status: 'ACTIVE', quantity: 323 },
  { id: 12, gender: 'FEMALE', status: 'ACTIVE', quantity: 931 }
 ];
 const lines = buildOcrSalesLines(separateGenderSlip, flocks);
 expect(lines[0].flockId).toBe('');
 expect(remainingForSalesLine(flocks, lines, 0)).toBe(423);
 expect(remainingForSalesLine(flocks, lines, 1)).toBe(931);
});
it('sums decimal weighing weights in whole grams and rejects unsupported extra precision', () => {
 const slip = { quantity: 2, maleQuantity: 2, femaleQuantity: 0, totalWeight: 0.303, unitPrice: 78000,
  weighings: [{ quantity: 1, maleQuantity: 1, femaleQuantity: 0, netWeight: 0.101 }, { quantity: 1, maleQuantity: 1, femaleQuantity: 0, netWeight: 0.202 }] };
 expect(buildOcrSalesLines(slip)[0]).toEqual(expect.objectContaining({ totalWeight: '0.303', ocrGender: 'MALE' }));
 expect(buildOcrSalesLines({ ...slip, weighings: [{ ...slip.weighings[0], netWeight: 0.1014 }, slip.weighings[1]] })[0]).toEqual(expect.objectContaining({ totalWeight: '0.303', ocrCodes: [] }));
});

const cycle = { id: '2', barnName: 'Nhà A1', areaName: 'Khu Mía Thịt', cycleCode: 'L000002' };

it('only selects a uniquely matched barn/cycle and does not confuse A1 with B1', () => {
  expect(matchOcrCycle({ barnName: 'A1', areaName: 'Mía Thịt', cycleCode: 'L2' }, [cycle])).toBe(cycle);
  expect(matchOcrCycle({ barnName: 'Nhà B1' }, [cycle])).toBeNull();
  expect(matchOcrCycle({ barnName: 'A1' }, [cycle, { ...cycle, id: '3', cycleCode: 'L000003' }])).toBeNull();
  expect(matchOcrCycle({ areaName: 'Khu Mía Thịt' }, [cycle])).toBeNull();
});

it('does not match a partial area name to a different area', () => {
  expect(matchOcrCycle({ barnName: 'A1', areaName: 'Khu A' }, [{ ...cycle, areaName: 'Khu A1' }])).toBeNull();
});

it('keeps both sex counts including explicit zero and requires conservation', () => {
  expect(resolveSaleGender({ quantity: 100, maleQuantity: '0', femaleQuantity: '100' })).toEqual({ maleQuantity: 0, femaleQuantity: 100 });
  expect(resolveSaleGender({ quantity: 100, maleQuantity: '40', femaleQuantity: '61' }).error).toMatch(/phải bằng số con xuất/);
  expect(resolveSaleGender({ quantity: 100, maleQuantity: '-1', femaleQuantity: '101' }).error).toMatch(/không âm/);
});

it('requires unknown sex counts to be reviewed or an explicit stock source to be chosen', () => {
  expect(resolveSaleGender({ quantity: 100, maleQuantity: '', femaleQuantity: '', hasGenderColumns: true }).error).toMatch(/chọn rõ đàn/);
  expect(resolveSaleGender({ quantity: 100, maleQuantity: '40', femaleQuantity: '' }).error).toMatch(/chọn rõ đàn/);
  expect(resolveSaleGender({ quantity: 100, maleQuantity: '40', femaleQuantity: '', hasGenderColumns: true, flock: { gender: 'MIXED' } }))
    .toEqual({ maleQuantity: null, femaleQuantity: null });
});

it('rejects gender counts incompatible with a selected male or female flock', () => {
  expect(resolveSaleGender({ quantity: 100, maleQuantity: '40', femaleQuantity: '60', flock: { gender: 'MALE' } }).error).toMatch(/không phù hợp/);
  expect(resolveSaleGender({ quantity: 100, maleQuantity: '40', femaleQuantity: '', flock: { gender: 'FEMALE' } }).error).toMatch(/không phù hợp/);
  expect(resolveSaleGender({ quantity: 100, maleQuantity: '40', femaleQuantity: '', flock: { gender: 'MALE' } }).error).toMatch(/phải bằng số con xuất/);
});

it('uses a deliberately selected single-sex flock as the source for an unclear breakdown', () => {
  expect(resolveSaleGender({ quantity: 100, maleQuantity: '', femaleQuantity: '', hasGenderColumns: true, flock: { gender: 'FEMALE' } }))
    .toEqual({ maleQuantity: 0, femaleQuantity: 100 });
  expect(resolveSaleGender({ quantity: 100, maleQuantity: '', femaleQuantity: '' })).toEqual({ maleQuantity: null, femaleQuantity: null });
  expect(resolveSaleGender({ quantity: 100, maleQuantity: '', femaleQuantity: '', flock: { gender: 'MALE' } }))
    .toEqual({ maleQuantity: null, femaleQuantity: null });
});

it('ignores unrelated cage review flags but never trusts disputed row sex or inconsistent net', () => {
 const unrelated = { ...separateGenderSlip, weighings: separateGenderSlip.weighings.map(row => ({...row, reviewFields:['cages']})) };
 expect(buildOcrSalesLines(unrelated).map(line => line.totalWeight)).toEqual(['560','520']);
 const critical = { ...separateGenderSlip, weighings: separateGenderSlip.weighings.map((row,index) => index ? row : {...row, reviewFields:['maleQuantity']}) };
 expect(buildOcrSalesLines(critical).every(line=>line.totalWeight==='')).toBe(true);
 const badNet = { ...separateGenderSlip, weighings: separateGenderSlip.weighings.map((row,index) => index ? row : {...row, grossWeight:200, tareWeight:20}) };
 expect(buildOcrSalesLines(badNet).every(line=>line.totalWeight==='')).toBe(true);
});
it('derives only a proven zero from a row and can classify rows without readable gender summaries', () => {
 const draft = { ...separateGenderSlip, maleQuantity:null, femaleQuantity:null, reviewFields:['maleQuantity','femaleQuantity'],
  weighings: separateGenderSlip.weighings.map(row => ({...row, maleQuantity:row.maleQuantity||null, femaleQuantity:row.femaleQuantity||null})) };
 expect(buildOcrSalesLines(draft).map(line=>[line.quantity,line.totalWeight])).toEqual([['300','560'],['300','520']]);
});
