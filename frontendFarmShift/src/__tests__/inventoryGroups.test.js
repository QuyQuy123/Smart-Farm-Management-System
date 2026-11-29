import { describe, expect, it } from 'vitest';
import { formatPackagedStock, groupInventoryItems, inventoryStockKg, splitPackagedStock } from '../utils/inventoryGroups';

describe('inventory summaries', () => {
  it('keeps package and kg balances consistent after feeding and undo', () => {
    const bag = { unitContentQuantity: 25, unitContentUnit: 'KG' };
    expect(inventoryStockKg({ ...bag, stock: 100 })).toBe(2500);
    expect(inventoryStockKg({ ...bag, stock: 97.72 })).toBe(2443);
    expect(inventoryStockKg({ ...bag, stock: 99.99996 })).toBe(2499.999);
    expect(inventoryStockKg({ stock: 2, unitContentQuantity: 500, unitContentUnit: 'G' })).toBe(1);
    expect(inventoryStockKg({ stock: 2, unitContentQuantity: 25, unitContentUnit: 'L' })).toBeNull();
    expect(inventoryStockKg({ stock: 2 })).toBeNull();
  });

  it('splits packaged mass stock into whole bags and partial bag weight', () => {
    const bag = { unitName: 'Bao (25kg)', unitContentQuantity: 25, unitContentUnit: 'KG' };
    expect(splitPackagedStock({ ...bag, stock: 29 })).toEqual({
      whole: 29, hasRemainder: false, remainder: 0, remainderUnit: 'kg', remainderText: '', unitLabel: 'bao',
    });
    expect(formatPackagedStock({ ...bag, stock: 29 })).toBeNull();
    expect(formatPackagedStock({ ...bag, stock: 5.3 })).toBe('5 bao (1 bao lẻ 7,5 kg)');
    expect(formatPackagedStock({ ...bag, stock: 0.3 })).toBe('1 bao lẻ 7,5 kg');
    expect(splitPackagedStock({ ...bag, stock: 99.99996 })).toEqual({
      whole: 100, hasRemainder: false, remainder: 0, remainderUnit: 'kg', remainderText: '', unitLabel: 'bao',
    });
    expect(formatPackagedStock({ unitName: 'Gói 50g', unitContentQuantity: 50, unitContentUnit: 'G', stock: 5.5 })).toBe('5 gói (1 gói lẻ 25 g)');
    expect(splitPackagedStock({ stock: 2, unitContentQuantity: 25, unitContentUnit: 'L' })).toBeNull();
    expect(formatPackagedStock({ stock: 2 })).toBeNull();
  });
  const base = { warehouseId: 1, productId: 10, name: 'Cám', unitId: 1 };
  it('weights current lot prices by remaining stock and excludes depleted receipts', () => {
    const result = groupInventoryItems([
      { ...base, id: 1, price: 500000, stock: 0, receipt: { price: 300000, quantity: 100 } },
      { ...base, id: 2, price: 400000, stock: 200, receipt: { price: 400000, quantity: 200 } },
      { ...base, id: 3, price: 999999, stock: 0 }
    ]);
    expect(result).toHaveLength(1);
    expect(result[0].price).toBe(400000);
    expect(result[0].stock).toBe(200);
    expect(result[0].lots).toHaveLength(3);
  });
  it('matches remaining stock values, including fractional quantities and HALF_UP rounding', () => {
    const [group] = groupInventoryItems([
      { ...base, stock: '10', price: '335000' },
      { ...base, stock: '200', price: '345000' },
    ]);
    expect(group.price).toBe(344524);
    const [fractional] = groupInventoryItems([
      { ...base, stock: '0.1', price: '10' },
      { ...base, stock: '0.2', price: '20' },
    ]);
    expect(fractional.stock).toBe(0.3);
    expect(fractional.price).toBe(17);
    expect(groupInventoryItems([{ ...base, stock: 1e-6, price: '12.50' }])[0].price).toBe(13);
    expect(groupInventoryItems([{ ...base, stock: 1, price: null }])[0].price).toBeNull();
  });
  it('uses the server BigDecimal average when supplied', () => {
    const [group] = groupInventoryItems([{ ...base, stock: 2, price: 1, averagePrice: 14 }]);
    expect(group.price).toBe(14);
  });
  it('keeps warehouses and incompatible units separate', () => {
    expect(groupInventoryItems([
      { ...base, stock: 1 }, { ...base, warehouseId: 2, stock: 2 }, { ...base, unitId: 2, stock: 3 }
    ])).toHaveLength(3);
  });
  it('handles empty stock and catalogs without purchase receipts', () => {
    expect(groupInventoryItems([])).toEqual([]);
    const [group] = groupInventoryItems([{ ...base, price: 123000, stock: 0 }]);
    expect(group.price).toBe(0);
    expect(group.stock).toBe(0);
  });
});
