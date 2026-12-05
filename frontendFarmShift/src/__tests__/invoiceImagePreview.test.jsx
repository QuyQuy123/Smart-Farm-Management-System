import React, { useState } from 'react';
import { expect, it } from 'vitest';
import { render, screen, fireEvent } from '@testing-library/react';
import { InvoiceImagePreview } from '../features/farmshift/InvoiceImagePreview';

it('zooms at the pointer and resets the invoice view', () => {
  function Preview() {
    const [zoom, setZoom] = useState(1);
    return <InvoiceImagePreview imageUrl="blob:invoice" zoom={zoom} rotation={0} onZoom={setZoom} />;
  }
  render(<Preview />);
  const viewport = screen.getByRole('region', { name: 'Xem hóa đơn bằng chuột' });
  const transform = screen.getByAltText('Chứng từ gốc hóa đơn A4').parentElement;
  fireEvent.wheel(viewport, { deltaY: -100, clientX: 100, clientY: 80 });
  expect(transform.style.transform).not.toContain('scale(1)');
  expect(transform.style.transform).not.toContain('translate(0px, 0px)');
  fireEvent.click(screen.getByRole('button', { name: 'Đặt lại' }));
  expect(transform.style.transform).toBe('translate(0px, 0px) scale(1)');
  fireEvent.keyDown(viewport, { key: 'ArrowLeft' });
  expect(transform.style.transform).toContain('translate(30px, 0px)');
  fireEvent.keyDown(viewport, { key: 'Home' });
  expect(transform.style.transform).toBe('translate(0px, 0px) scale(1)');
});
