import { expect, it } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { CycleComparisonCharts as FcrComparisonChart } from '../features/farmshift/reports/CycleComparisonCharts';

const cycles = Array.from({ length: 16 }, (_, index) => ({
  cycleId: index + 1, cycleCode: `L${index + 1}`,
  areaName: index < 13 ? 'Khu A' : 'Khu B',
  barnName: index < 11 || index >= 13 ? 'Chuồng 1' : 'Chuồng 2',
  fcr: index === 15 ? null : 1.5 + index / 10,
}));
const bars = () => screen.getByRole('img', { name: 'Biểu đồ ngang FCR các chuồng' }).querySelectorAll('g[tabindex]');

it('shows all available cycles and filters every cycle by area and barn without the old ten-row limit', () => {
  render(<FcrComparisonChart cycles={cycles} />);
  expect(bars()).toHaveLength(15);
  expect(screen.getByText(/15\/16 lứa/)).toBeInTheDocument();
  fireEvent.change(screen.getByLabelText('Khu nuôi so sánh'), { target: { value: 'Khu A' } });
  expect(bars()).toHaveLength(13);
  fireEvent.change(screen.getByLabelText('Chuồng nuôi so sánh'), { target: { value: JSON.stringify(['Khu A', 'Chuồng 1']) } });
  expect(bars()).toHaveLength(11);
  fireEvent.change(screen.getByLabelText('Khu nuôi so sánh'), { target: { value: 'Khu B' } });
  expect(bars()).toHaveLength(2);
  expect(screen.getByLabelText('Chuồng nuôi so sánh')).toHaveValue('');
});

it('compares two distinct cycles across areas even after narrowing the browse filters', () => {
  render(<FcrComparisonChart cycles={cycles} />);
  fireEvent.change(screen.getByLabelText('Khu nuôi so sánh'), { target: { value: 'Khu A' } });
  fireEvent.change(screen.getByLabelText('Chế độ so sánh lứa nuôi'), { target: { value: 'compare' } });
  expect(screen.queryByRole('img')).not.toBeInTheDocument();
  fireEvent.change(screen.getByLabelText('Lứa thứ nhất so sánh'), { target: { value: '1' } });
  const second = screen.getByLabelText('Lứa thứ hai so sánh');
  expect(second.querySelector('option[value="1"]')).toBeDisabled();
  expect(second.querySelector('option[value="16"]')).not.toBeDisabled();
  fireEvent.change(second, { target: { value: '14' } });
  expect(bars()).toHaveLength(2);
  expect(screen.getByText(/Chênh lệch FCR: 1,30/)).toBeInTheDocument();
  expect(screen.getByText('L1 · Chuồng 1')).toBeInTheDocument();
  expect(screen.getByText('L14 · Chuồng 1')).toBeInTheDocument();
});

it('clears invalid filter scopes when a new reporting period removes their data', () => {
  const view = render(<FcrComparisonChart cycles={cycles} />);
  fireEvent.change(screen.getByLabelText('Khu nuôi so sánh'), { target: { value: 'Khu B' } });
  view.rerender(<FcrComparisonChart cycles={cycles.slice(0, 2)} />);
  expect(screen.getByLabelText('Khu nuôi so sánh')).toHaveValue('');
  expect(bars()).toHaveLength(2);
});

it('shows an empty state without rendering an invalid SVG for unavailable FCR', () => {
  render(<FcrComparisonChart cycles={[cycles[15]]} />);
  expect(screen.getByText('Chưa có dữ liệu FCR phù hợp.')).toBeInTheDocument();
  expect(screen.queryByRole('img')).not.toBeInTheDocument();
});

it('shares area, barn and arbitrary two-cycle selection across FCR and harvest charts', () => {
  const harvestCycles = cycles.slice(0, 15).map((row, index) => ({ ...row, totalRevenue: 1000000 + index, totalWeightKg: 100 + index }));
  render(<FcrComparisonChart cycles={cycles} harvestCycles={harvestCycles} />);
  const harvestBars = () => screen.getByRole('img', { name: 'Biểu đồ doanh thu thu hoạch' }).querySelectorAll('g[tabindex]');
  expect(harvestBars()).toHaveLength(15);
  expect(screen.getByText('Doanh thu & Sản lượng Thu hoạch')).toBeInTheDocument();
  fireEvent.change(screen.getByLabelText('Khu nuôi so sánh'), { target: { value: 'Khu B' } });
  expect(bars()).toHaveLength(2);
  expect(harvestBars()).toHaveLength(2);
  fireEvent.change(screen.getByLabelText('Chế độ so sánh lứa nuôi'), { target: { value: 'compare' } });
  fireEvent.change(screen.getByLabelText('Lứa thứ nhất so sánh'), { target: { value: '14' } });
  fireEvent.change(screen.getByLabelText('Lứa thứ hai so sánh'), { target: { value: '1' } });
  expect(bars()).toHaveLength(2);
  expect(harvestBars()).toHaveLength(2);
  expect(bars()[0].textContent).toContain('L14');
  expect(harvestBars()[0].textContent).toContain('L14');
});

it('keeps a harvested cycle selectable when FCR is unavailable', () => {
  const harvested = [{ ...cycles[15], totalRevenue: 2000000, totalWeightKg: 200 }];
  render(<FcrComparisonChart cycles={[]} harvestCycles={harvested} />);
  expect(screen.getByText('Chưa có dữ liệu FCR phù hợp.')).toBeInTheDocument();
  expect(screen.getByRole('img', { name: 'Biểu đồ doanh thu thu hoạch' })).toBeInTheDocument();
});
