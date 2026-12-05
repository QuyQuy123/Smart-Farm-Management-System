import { useEffect, useLayoutEffect, useRef, useState } from 'react';
import styles from './PurchasesView.module.css';

export function InvoiceImagePreview({ imageUrl, zoom, rotation, onZoom }) {
  const viewport = useRef(null);
  const drag = useRef(null);
  const current = useRef({ zoom, x: 0, y: 0 });
  const onZoomRef = useRef(onZoom);
  const [position, setPosition] = useState({ x: 0, y: 0 });
  useLayoutEffect(() => {
    current.current = { zoom, ...position };
    onZoomRef.current = onZoom;
  }, [zoom, position, onZoom]);

  useEffect(() => {
    const element = viewport.current;
    const wheel = event => {
      event.preventDefault();
      const rect = element.getBoundingClientRect();
      const previous = current.current;
      const delta = event.deltaY * (event.deltaMode === 1 ? 16 : event.deltaMode === 2 ? rect.height : 1);
      const scale = Math.min(8, Math.max(0.3, previous.zoom * Math.exp(-delta * 0.0015)));
      const x = event.clientX - rect.left, y = event.clientY - rect.top;
      const next = { x: x - (x - previous.x) * scale / previous.zoom, y: y - (y - previous.y) * scale / previous.zoom };
      drag.current = null;
      current.current = { zoom: scale, ...next };
      setPosition(next);
      onZoomRef.current(scale);
    };
    element.addEventListener('wheel', wheel, { passive: false });
    return () => element.removeEventListener('wheel', wheel);
  }, []);

  const reset = () => { setPosition({ x: 0, y: 0 }); onZoom(1); };
  return <>
    <div ref={viewport} className={styles.invoiceViewport} role="region" aria-label="Xem hóa đơn bằng chuột" tabIndex={0}
      onDoubleClick={reset}
      onPointerDown={event => {
        if (event.button !== 0) return;
        event.preventDefault(); event.currentTarget.focus();
        drag.current = { id: event.pointerId, x: event.clientX, y: event.clientY, position };
        event.currentTarget.setPointerCapture?.(event.pointerId);
      }}
      onPointerMove={event => {
        const start = drag.current;
        if (!start || start.id !== event.pointerId) return;
        setPosition({ x: start.position.x + event.clientX - start.x, y: start.position.y + event.clientY - start.y });
      }}
      onPointerUp={event => {
        drag.current = null;
        if (event.currentTarget.hasPointerCapture?.(event.pointerId)) event.currentTarget.releasePointerCapture(event.pointerId);
      }}
      onPointerCancel={() => { drag.current = null; }} onLostPointerCapture={() => { drag.current = null; }}
      onKeyDown={event => {
        if (event.key === 'Home') { event.preventDefault(); reset(); }
        else if (['ArrowLeft', 'ArrowRight', 'ArrowUp', 'ArrowDown'].includes(event.key)) {
          event.preventDefault();
          setPosition(p => ({ x: p.x + (event.key === 'ArrowLeft' ? 30 : event.key === 'ArrowRight' ? -30 : 0), y: p.y + (event.key === 'ArrowUp' ? 30 : event.key === 'ArrowDown' ? -30 : 0) }));
        }
      }}>
      <div className={styles.invoiceImageTransform} style={{ transform: `translate(${position.x}px, ${position.y}px) scale(${zoom})` }}>
        <img src={imageUrl} alt="Chứng từ gốc hóa đơn A4" draggable={false}
          style={{ transform: `rotate(${rotation}deg)` }} />
      </div>
    </div>
    <div className={styles.invoicePreviewHint}><span>Lăn chuột để phóng to · Giữ chuột để kéo ảnh</span>
      <button type="button" onClick={reset}>Đặt lại</button></div>
  </>;
}
