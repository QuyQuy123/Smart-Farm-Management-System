import { usePermissions } from '../../hooks/usePermissions';
import { SalesDetailLines } from './SalesDetailLines';
import { emptySalesLine, salesGroups, salesLineGender, editableSalesFlocks, remainingForSalesLine } from '../../utils/salesLines';
import { buildOcrSalesLines, matchOcrCycle, resolveSaleGender } from '../../utils/salesOcr';
import { WeightSlipDetails } from './WeightSlipDetails';
import { toUserMessage } from '../../utils/userMessages';
// src/features/farmshift/SalesView.jsx
// Quản lý bán hàng và danh sách khách hàng.
import React, { useEffect, useMemo, useRef, useState } from 'react';
import { useAuth } from '../../context/AuthContext';
import { readLocalSales } from '../../services/localSalesStorage';
import { useSearchParams } from 'react-router-dom';
import { listSalesCustomers, listSalesOrders, createSalesOrder, updateSalesOrder, paySalesOrders } from '../../services/salesCustomerService';
import { listBarns } from '../../services/farmAreaService';
import { listCycles, getCycle } from '../../services/cycleService';
import styles from './SalesView.module.css';
import { extractWeightSlip, confirmWeightSlip } from '../../services/weightSlipService';
import { WeightSlipPreview } from './WeightSlipPreview';
import { WeightSlipCapture } from './WeightSlipCapture';
import { SalesInvoiceTemplate } from './SalesInvoiceTemplate';
import { Plus, Search, FileSpreadsheet, X, Printer, Pencil, ScanText, Loader2, Check } from 'lucide-react';
import { FarmShiftLayout } from '../../layouts/FarmShiftLayout';
import { useRealtimeRefresh } from '../../hooks/useRealtimeRefresh';
import { useViewport } from '../../hooks/useViewport';
import { ResponsiveDataTable } from '../../components/common/ResponsiveDataTable';
import { CurrencyInput } from '../../components/CurrencyInput/CurrencyInput';
import { DateInput } from '../../components/DateInput/DateInput';
import { getSystemMessage } from '../../constants/systemMessages';
import { sortBarnsForOperation } from '../../utils/selectFormatters';

const broadcastFarmAreasChanged = () => {
  window.dispatchEvent(new Event('farm-areas-changed'));
  try {
    localStorage.setItem('farm-areas-changed', `${Date.now()}-${Math.random()}`);
  } catch (_err) {
    // Ignore storage quota or private-mode errors
  }
};

export const SalesView = () => {
  const { can } = usePermissions();
  const [searchParams, setSearchParams] = useSearchParams();
  const requestedTab = ['orders', 'customers', 'create'].includes(searchParams.get('tab')) ? searchParams.get('tab') : 'create';
  const activeTab = requestedTab === 'create' && !can('sales.create') ? 'orders' : requestedTab;
  const { user } = useAuth();
  const { isMobile } = useViewport();
  const storageKey = `farmshift-sales-v1:${user?.email || 'demo'}`;
  const [sales, setSales] = useState(() => readLocalSales(storageKey));
  const requestId = useRef(null);
  const [saving, setSaving] = useState(false);
  const [saveSuccess, setSaveSuccess] = useState(false);
  const [saveSuccessPhase, setSaveSuccessPhase] = useState('loading');
  const [ordersError, setOrdersError] = useState('');
  const [ordersReady, setOrdersReady] = useState(false);
  const [orderRevision, setOrderRevision] = useState(0);
  const [payment, setPayment] = useState(null);
  const [paying, setPaying] = useState(false);
  const [paymentError, setPaymentError] = useState('');
  const [saveError, setSaveError] = useState('');
  const [selectedSale, setSelectedSale] = useState(null);
  const invoiceRef = useRef(null);
  const [invoiceReady, setInvoiceReady] = useState(false);
  const [searchTerm, setSearchTerm] = useState(() => searchParams.get('search') || searchParams.get('customer') || '');
  const [orderPage, setOrderPage] = useState(0);
  const setActiveTab = tab => {
    if (tab === 'orders') {
      setSearchTerm('');
      setOrderPage(0);
    }
    setSearchParams({ tab });
  };
  const customerFilter = searchParams.get('customer') || '';
  const customerPhoneFilter = searchParams.get('customerPhone') || '';
  const showCustomerOrders = customer => {
    setSearchTerm('');
    setOrderPage(0);
    setSearchParams({
      tab: 'orders',
      customer: customer.name,
      ...(customer.phone?.trim() ? { customerPhone: customer.phone.trim() } : {}),
    });
  };
  const clearCustomerFilter = () => {
    setSearchTerm('');
    setSearchParams({ tab: 'orders' });
  };
  const [editingSale, setEditingSale] = useState(null);
  const [showAddModal, setShowAddModal] = useState(false);
  const [customers, setCustomers] = useState([]);
  const groupedCustomers = useMemo(() => {
    const byPhone = new Map();
    const withoutPhone = [];
    for (const customer of customers) {
      const phone = customer.phone?.trim();
      if (!phone) {
        withoutPhone.push(customer);
        continue;
      }
      const previous = byPhone.get(phone);
      if (!previous) {
        byPhone.set(phone, customer);
        continue;
      }
      // Contact IDs are assigned on insert and increase with each new record.
      const latest = customer.id > previous.id ? customer : previous;
      byPhone.set(phone, {
        ...latest,
        totalBought: Number(previous.totalBought ?? 0) + Number(customer.totalBought ?? 0),
        debt: Number(previous.debt ?? 0) + Number(customer.debt ?? 0),
      });
    }
    return [...byPhone.values(), ...withoutPhone].sort((a, b) => a.name.localeCompare(b.name, 'vi'));
  }, [customers]);
  const [customerPage, setCustomerPage] = useState(0);
  const customerPageCount = Math.max(1, Math.ceil(groupedCustomers.length / 10));
  const currentCustomerPage = Math.min(customerPage, customerPageCount - 1);
  const [customersLoading, setCustomersLoading] = useState(true);
  const [customersError, setCustomersError] = useState('');
  const [ordersRevision, setOrdersRevision] = useState(0);
  const [customerRevision, setCustomerRevision] = useState(0);
  const [flockRevision, setFlockRevision] = useState(0);

  useRealtimeRefresh(
    ['/sales', '/sales-orders', '/customer-contacts', '/customers', '/cycles', '/flocks', '/barns'],
    () => {
      setOrdersRevision(r => r + 1);
      setCustomerRevision(r => r + 1);
      setFlockRevision(r => r + 1);
    }
  );

  useEffect(() => {
    let cancelled = false;
    listSalesOrders().then(rows => {
      if (cancelled) return;
      const local = readLocalSales(storageKey);
      setSales([...rows, ...local.filter(row => !rows.some(saved => saved.id === row.id)).map(row => ({ ...row, localOnly: true }))]);
      setOrdersError('');
      setOrdersReady(true);
    }).catch(() => { if (!cancelled) setOrdersError('Không thể tải đơn bán từ máy chủ. Vui lòng tải lại trang.'); });
    return () => { cancelled = true; };
  }, [storageKey, ordersRevision]);
  useEffect(() => {
    let cancelled = false;
    listSalesCustomers().then(data => {
      if (!cancelled) setCustomers(data);
    }).catch(() => {
      if (!cancelled) setCustomersError('Không thể tải danh sách khách hàng. Vui lòng thử lại.');
    }).finally(() => { if (!cancelled) setCustomersLoading(false); });
    return () => { cancelled = true; };
  }, [customerRevision]);
  const formatMoney = value => value == null ? '—' : `${Number(value).toLocaleString('vi-VN')} đ`;

  // New Sale state
  const [newSale, setNewSale] = useState({
    customer: '',
    phone: '',
    address: '',
    taxCode: '',
    paymentMethod: 'Tiền mặt',
    paymentStatus: 'PAID',
    paidAmount: '',
    date: new Date().toISOString().split('T')[0],
    flock: '',
    flockId: '', gender: '',
    maleQuantity: '', femaleQuantity: '',
    quantity: '',
    totalWeight: '',
    unitPrice: '',
    note: ''
  });

  const [extraLines, setExtraLines] = useState([]);
  const detailLines = [newSale, ...extraLines];
  const changeDetailLine = (index, patch) => {
    setSaveError('');
    if (index === 0) setNewSale(previous => ({ ...previous, ...patch }));
    else setExtraLines(previous => previous.map((line, i) => i === index - 1 ? { ...line, ...patch } : line));
  };
  const removeDetailLine = index => {
    if (index === 0) {
      setNewSale(previous => ({ ...previous, ...extraLines[0] }));
      setExtraLines(previous => previous.slice(1));
    } else setExtraLines(previous => previous.filter((_, i) => i !== index - 1));
    setSaveError('');
  };
  const saleTotals = detailLines.reduce((total, line) => ({ quantity: total.quantity + Number(line.quantity || 0),
    weight: total.weight + Number(line.totalWeight || 0), amount: total.amount + Math.round(Number(line.totalWeight || 0) * Number(line.unitPrice || 0) * 100) / 100 }), { quantity: 0, weight: 0, amount: 0 });
  const [showCapture, setShowCapture] = useState(false);
  const [ocrFile, setOcrFile] = useState(null), [ocrPreview, setOcrPreview] = useState('');
  const [ocrBusy, setOcrBusy] = useState(false), [ocrError, setOcrError] = useState(''), [ocrDraft, setOcrDraft] = useState(null);
  const isSaleDialog = showAddModal || Boolean(ocrFile);
  useEffect(() => {
    if (!saveSuccess) return undefined;
    setSaveSuccessPhase('loading');
    const tickTimer = window.setTimeout(() => setSaveSuccessPhase('done'), 700);
    const closeTimer = window.setTimeout(() => setSaveSuccess(false), 3000);
    return () => {
      window.clearTimeout(tickTimer);
      window.clearTimeout(closeTimer);
    };
  }, [saveSuccess]);
  const ocrReviewClass = field => ocrDraft?.reviewFields?.includes(field) ? styles.ocrNeedsReview : '';
  const ocrRequest = useRef(null);
  useEffect(() => {
    if (!ocrFile) { setOcrPreview(''); return; }
    const url = URL.createObjectURL(ocrFile); setOcrPreview(url);
    return () => URL.revokeObjectURL(url);
  }, [ocrFile]);
  useEffect(() => () => ocrRequest.current?.abort(), []);
  const clearOcr = () => {
    ocrRequest.current?.abort(); setShowCapture(false); setOcrFile(null); setOcrDraft(null); setOcrBusy(false); setOcrError('');
  };
  async function readWeightSlip(file) {
    ocrRequest.current?.abort();
    const controller = new AbortController(); ocrRequest.current = controller;
    setShowCapture(false); setOcrFile(file); setOcrDraft(null); setOcrBusy(true); setOcrError(''); setSaveError('');
    try {
      const draft = await extractWeightSlip(file, controller.signal);
      if (controller.signal.aborted) return;
      const matched = matchOcrCycle(draft, cycleOptions);
      const selectedFlockId = matched ? matched.id : '';
      let detail = null;
      if (matched) {
        try { detail = await getCycle(matched.id); } catch { /* Source loading can be retried without discarding the extracted draft. */ }
      }
      if (controller.signal.aborted) return;
      const lines = buildOcrSalesLines(draft, detail?.flocks || []);
      setOcrDraft(draft);
      setExtraLines(lines.slice(1));
      if (detail) setFlockLookup({ cycleId: matched.id, revision: flockRevision, detail });
      const integerMoney = value => typeof value === 'number' && Number.isFinite(value) && value > 0 ? String(Math.round(value)) : '';
      const ocrStatus = ['PAID', 'DEBT', 'PARTIAL'].includes(draft.status) ? draft.status : 'DEBT';
      const ocrMethod = ocrStatus === 'DEBT' ? '' : (draft.paymentMethod || 'Tiền mặt');
      setNewSale(previous => ({ ...previous, customer: draft.customer || '', phone: String(draft.phone || '').replace(/[^0-9]/g, ''),
        address: draft.address || '', taxCode: draft.taxCode || '', date: draft.date || '',
        ...lines[0],
        paymentMethod: ocrMethod, paymentStatus: ocrStatus,
        paidAmount: integerMoney(draft.paidAmount), flock: selectedFlockId, note: previous.note || '' }));
    } catch (error) {
      if (!controller.signal.aborted) setOcrError(toUserMessage(error.response?.data?.message || error.message, 'Không bóc tách được phiếu cân. Vui lòng thử lại.'));
    } finally { if (!controller.signal.aborted) setOcrBusy(false); }
  }
  const [cycleOptions, setCycleOptions] = useState([]);
  const [cyclesLoading, setCyclesLoading] = useState(false);
  const [cyclesError, setCyclesError] = useState('');
  const [flockLookup, setFlockLookup] = useState(null);
  const selectedCycleId = newSale.flock === '__existing__' ? editingSale?.cycleId : newSale.flock;
  const flockLookupReady = flockLookup?.cycleId === selectedCycleId && flockLookup?.revision === flockRevision;
  const flockDetails = flockLookupReady ? flockLookup?.detail : null;
  const flocksLoading = Boolean(selectedCycleId) && !flockLookupReady;
  const flocksError = flockLookupReady ? flockLookup?.error || '' : '';
  useEffect(() => {
    if (!selectedCycleId || flockLookupReady) return;
    let cancelled = false;
    getCycle(selectedCycleId).then(detail => {
      if (!cancelled) setFlockLookup({ cycleId: selectedCycleId, revision: flockRevision, detail });
    }).catch(() => {
      if (!cancelled) setFlockLookup({ cycleId: selectedCycleId, revision: flockRevision,
        error: 'Không thể tải danh sách đàn. Vui lòng thử lại.' });
    });
    return () => { cancelled = true; };
  }, [selectedCycleId, flockRevision, flockLookupReady]);
  const editingSameCycle = String(selectedCycleId) === String(editingSale?.cycleId);
  const previousLines = editingSameCycle ? (editingSale.items?.length ? editingSale.items : [editingSale]) : [];
  const availableFlocks = (flockDetails?.flocks || []).filter(flock => editingSameCycle || flock.status === 'ACTIVE' && flock.quantity > 0);
  const editableFlocks = editableSalesFlocks(availableFlocks, previousLines);

  const openSaleModal = async (sale = null) => {
    if (!can(sale ? 'sales.edit' : 'sales.create')) return;
    clearOcr();
    setFlockLookup(null);
    setEditingSale(sale);
    const savedLines = sale?.items?.length ? sale.items : null;
    const toFormLine = line => ({ ...line, flockId: line.flockId ? String(line.flockId) : '', quantity: String(line.quantity),
      totalWeight: String(line.totalWeight), unitPrice: String(line.unitPrice),
      maleQuantity: line.maleQuantity == null ? '' : String(line.maleQuantity), femaleQuantity: line.femaleQuantity == null ? '' : String(line.femaleQuantity) });
    setExtraLines(savedLines ? savedLines.slice(1).map(toFormLine) : []);
    setCycleOptions(sale ? [{ id: '__existing__', label: sale.flock }] : []);
    setSaveError('');
    requestId.current = null;
    if (sale) {
      const buyer = customers.find(customer => customer.name === sale.customer && customer.phone === sale.phone);
      setNewSale({ customer: sale.customer, phone: sale.phone || '', address: sale.address || '',
        taxCode: buyer?.taxCode || '', paymentMethod: sale.paymentMethod ?? buyer?.paymentMethod ?? 'Tiền mặt',
        maleQuantity: sale.maleQuantity == null ? '' : String(sale.maleQuantity),
        femaleQuantity: sale.femaleQuantity == null ? '' : String(sale.femaleQuantity),
        date: sale.date, flock: '__existing__', gender: savedLines?.[0]?.gender || '', flockId: sale.flockId ? String(sale.flockId) : '', quantity: String(sale.quantity), totalWeight: String(sale.totalWeight),
        unitPrice: String(sale.unitPrice), note: sale.note || '',
        paymentStatus: sale.totalAmount <= sale.paidAmount ? 'PAID' : sale.paidAmount > 0 ? 'PARTIAL' : 'DEBT',
        paidAmount: String(sale.paidAmount),
        ...(savedLines ? toFormLine(savedLines[0]) : {}),
      });
    } else {
      setNewSale({ customer: '', phone: '', address: '', taxCode: '', paymentMethod: 'Tiền mặt',
        paymentStatus: 'PAID', paidAmount: '', date: new Date().toISOString().split('T')[0],
        flock: '', flockId: '', gender: '', maleQuantity: '', femaleQuantity: '', quantity: '', totalWeight: '', unitPrice: '', note: '' });
    }
    setShowAddModal(Boolean(sale));
    setCyclesLoading(true);
    setCyclesError('');
    try {
      const barns = sortBarnsForOperation(await listBarns());
      const options = await Promise.all(barns.map(async barn => {
        const cycles = await listCycles(barn.id);
        return (cycles || []).map(cycle => {
          const headcount = cycle.currentBirds ?? cycle.currentQuantity ?? barn.current ?? barn.currentQuantity ?? null;
          const ageDays = cycle.ageDays ?? cycle.currentAgeDays ?? barn.ageDays ?? null;
          const metaParts = [];
          if (headcount !== null && headcount !== undefined) metaParts.push(`Còn ${Number(headcount).toLocaleString('vi-VN')} con`);
          if (ageDays !== null && ageDays !== undefined) metaParts.push(`${ageDays} ngày`);
          const meta = metaParts.length ? ` (${metaParts.join(' · ')})` : '';
          return {
            id: String(cycle.id), areaName: barn.areaName, barnName: barn.name, cycleCode: cycle.code,
            headcount: headcount !== null && headcount !== undefined ? Number(headcount) : null,
            label: `${barn.areaName} - ${barn.name} - ${cycle.code || `Lứa ${cycle.cycleNumber}`}${meta}`,
          };
        });
      }));
      const flatOptions = options.flat().filter(option => option.headcount === null || option.headcount > 0).sort((a, b) => {
        const aEmpty = a.headcount !== null && a.headcount <= 0 ? 1 : 0;
        const bEmpty = b.headcount !== null && b.headcount <= 0 ? 1 : 0;
        return aEmpty - bEmpty;
      });
      setCycleOptions(sale ? [{ id: '__existing__', label: sale.flock }, ...flatOptions] : flatOptions);
    } catch {
      setCycleOptions([]);
      setCyclesError('Không thể tải khu nuôi - chuồng - lứa. Vui lòng thử lại.');
    } finally {
      setCyclesLoading(false);
    }
  };

  useEffect(() => {
    if (activeTab === 'create' && can('sales.create')) openSaleModal();
    else clearOcr();
  }, [activeTab]);

  const closeSaleForm = () => {
    clearOcr();
    setShowAddModal(false);
    if (activeTab === 'create') setActiveTab('orders');
  };

  const handleCreateSale = async (e) => {
    e.preventDefault();
    if (saving || ocrBusy || flocksLoading || flocksError || (ocrFile && (!ocrDraft || ocrError))) return;
    const items = [];
    for (let index = 0; index < detailLines.length; index++) {
      const line = detailLines[index];
      const quantity = Number(line.quantity), totalWeight = Number(line.totalWeight), unitPrice = Number(line.unitPrice);
      if (!Number.isSafeInteger(quantity) || quantity <= 0 || !Number.isFinite(totalWeight) || totalWeight <= 0 || !Number.isFinite(unitPrice) || unitPrice <= 0) {
        setSaveError(`Dòng ${index + 1}: vui lòng nhập số con nguyên dương, khối lượng và đơn giá lớn hơn 0.`); return;
      }
      const flock = availableFlocks.find(flock => String(flock.id) === line.flockId);
      if (line.flockId && !flock) { setSaveError(`Dòng ${index + 1}: vui lòng chọn lại đàn xuất bán.`); return; }
      if (editableFlocks.length && quantity > remainingForSalesLine(editableFlocks, detailLines, index)) {
        setSaveError(`Dòng ${index + 1}: tổng số con xuất vượt tồn của nhóm đã chọn.`); return;
      }
      const groups = salesGroups(editableFlocks);
      const selectedGender = salesLineGender(line) || (!ocrDraft && !editingSale?.weightSlipUrl && groups.length === 1 ? groups[0].gender : null);
      if (!line.flockId && !selectedGender && groups.length > 1) {
        setSaveError(`Dòng ${index + 1}: vui lòng chọn Trống, Mái hoặc Xô.`); return;
      }
      const gender = resolveSaleGender({ quantity, maleQuantity: line.maleQuantity, femaleQuantity: line.femaleQuantity,
        hasGenderColumns: Boolean(selectedGender || ocrDraft || editingSale?.weightSlipUrl || editingSale?.maleQuantity != null || editingSale?.items?.some(item => item.maleQuantity != null)),
        flock: flock || (selectedGender ? { gender: selectedGender } : null) });
      if (gender.error) { setSaveError(`Dòng ${index + 1}: ${gender.error}`); return; }
      items.push({ flockId: line.flockId ? Number(line.flockId) : null, gender: line.flockId ? null : selectedGender, quantity, totalWeight, unitPrice, ...gender });
    }
    const qty = saleTotals.quantity, weight = saleTotals.weight, totalAmount = saleTotals.amount;
    const price = Math.round(totalAmount / weight * 100) / 100;
    const completeGender = items.every(line => line.maleQuantity != null && line.femaleQuantity != null);
    const gender = { maleQuantity: completeGender ? items.reduce((sum, line) => sum + line.maleQuantity, 0) : null,
      femaleQuantity: completeGender ? items.reduce((sum, line) => sum + line.femaleQuantity, 0) : null };
    const paidAmount = newSale.paymentStatus === 'PAID' ? totalAmount : newSale.paymentStatus === 'DEBT' ? 0 : Number(newSale.paidAmount);
    if (newSale.paymentStatus === 'PARTIAL' && (!Number.isFinite(paidAmount) || paidAmount <= 0 || paidAmount >= totalAmount)) {
      setSaveError('Số tiền đã trả phải lớn hơn 0 và nhỏ hơn tổng doanh thu.');
      return;
    }
    const flockOption = newSale.flock === '__existing__' && editingSale
      ? null
      : cycleOptions.find(option => option.id === newSale.flock);
    const flock = flockOption ? flockOption.label : (editingSale ? editingSale.flock : '');
    if (!flock) { setSaveError('Vui lòng chọn khu nuôi - chuồng - lứa.'); return; }
    const cycleId = flockOption && flockOption.id !== '__existing__' && !flockOption.id.startsWith('ocr_')
      ? Number(flockOption.id)
      : (editingSale?.cycleId || null);
    if (!cycleId && items.length > 1) { setSaveError('Vui lòng chọn lứa nuôi trước khi lưu nhiều dòng xuất bán.'); return; }
    const stock = flockDetails?.metrics?.currentQuantity;
    const previousQuantity = editingSale && cycleId === editingSale.cycleId ? editingSale.quantity : 0;
    if (stock != null && qty > stock + previousQuantity) { setSaveError(getSystemMessage('MSG27')); return; }
    if (!editingSale) {
      for (const flock of availableFlocks) {
        const requested = items.filter(line => line.flockId === flock.id).reduce((sum, line) => sum + line.quantity, 0);
        if (requested > flock.quantity) { setSaveError(`Tổng số con xuất của đàn ${flock.name} vượt tồn (${flock.quantity.toLocaleString('vi-VN')} con).`); return; }
      }
    }
    requestId.current ||= crypto.randomUUID();
    setSaving(true);
    setSaveError('');
    try {
      const body = {
        id: editingSale?.id || requestId.current, date: newSale.date, customer: newSale.customer.trim(),
        phone: newSale.phone.trim(), address: newSale.address.trim(), taxCode: newSale.taxCode.trim(), paymentMethod: newSale.paymentMethod, flock,
        cycleId,
        flockId: items.length === 1 ? items[0].flockId : null,
        ...(cycleId ? { items } : {}),
        maleQuantity: gender.maleQuantity, femaleQuantity: gender.femaleQuantity,
        quantity: qty, totalWeight: weight, unitPrice: price,
        status: newSale.paymentStatus, paidAmount, note: newSale.note,
      };
      const manualCreate = !editingSale && !ocrFile;
      const created = editingSale ? await updateSalesOrder(editingSale.id, body) : ocrFile ? await confirmWeightSlip(body, ocrFile) : await createSalesOrder(body);
      clearOcr();
      setExtraLines([]);
      requestId.current = null;
      setSales(previous => editingSale ? previous.map(sale => sale.id === created.id ? created : sale) : [created, ...previous]);
      setCustomerRevision(value => value + 1);
      setShowAddModal(false);
      if (!editingSale && !manualCreate) setActiveTab('orders');
      setNewSale(previous => ({ ...previous, customer: '', phone: '', address: '', taxCode: '', paymentMethod: 'Tiền mặt', date: new Date().toISOString().split('T')[0], flock: '', flockId: '', gender: '', maleQuantity: '', femaleQuantity: '', quantity: '', totalWeight: '', unitPrice: '', note: '', paymentStatus: 'PAID', paidAmount: '' }));
      if (manualCreate) setSaveSuccess(true);
      broadcastFarmAreasChanged();
    } catch (error) {
      setSaveError(error.response?.data?.message || 'Không thể lưu đơn bán. Vui lòng thử lại.');
    } finally { setSaving(false); }
  };

  const normalizeSearch = value => String(value ?? '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/đ/g, 'd').replace(/Đ/g, 'D').toLowerCase();
  const searchWords = normalizeSearch(searchTerm).trim().split(/\s+/).filter(Boolean);
  const filteredSales = sales.filter(s => {
    if (customerPhoneFilter) return s.phone?.trim() === customerPhoneFilter;
    if (customerFilter) return normalizeSearch(s.customer).trim() === normalizeSearch(customerFilter).trim();
    const searchable = normalizeSearch([s.code, s.customer, s.flock].join(' '));
    return searchWords.every(word => searchable.includes(word));
  });
  const customerTotals = customerPhoneFilter && ordersReady ? filteredSales.reduce((totals, sale) => {
    if (sale.localOnly) return totals;
    const total = Number(sale.totalAmount ?? 0);
    const paid = Number(sale.paidAmount ?? 0);
    totals.total += Math.round(total * 100);
    totals.paid += Math.round(paid * 100);
    totals.debt += Math.max(0, Math.round(total * 100) - Math.round(paid * 100));
    return totals;
  }, { total: 0, paid: 0, debt: 0 }) : null;

  const submitPayment = async event => {
    event.preventDefault();
    if (paying || !payment) return;
    const amount = Number(payment.amount.replace(',', '.'));
    if (!Number.isFinite(amount) || amount <= 0 || amount > payment.debt) {
      setPaymentError('Số tiền phải lớn hơn 0 và không vượt quá công nợ.');
      return;
    }
    setPaying(true);
    setPaymentError('');
    try {
      const updated = await paySalesOrders({
        phone: payment.phone, amount, expectedDebt: payment.debt, paymentMethod: payment.method,
      });
      const byId = new Map(updated.map(order => [order.id, order]));
      setSales(previous => previous.map(order => byId.get(order.id) ?? order));
      setCustomerRevision(value => value + 1);
      setPayment(null);
    } catch (error) {
      setPaymentError(error.response?.data?.message || 'Không thể xác nhận kết quả thanh toán. Hãy kiểm tra lại số dư trước khi thử lại.');
      setOrdersReady(false);
      setOrderRevision(value => value + 1);
      setCustomerRevision(value => value + 1);
    } finally {
      setPaying(false);
    }
  };
  const orderPageSize = 15;
  const orderPageCount = Math.max(1, Math.ceil(filteredSales.length / orderPageSize));
  const currentOrderPage = Math.min(orderPage, orderPageCount - 1);
  const pagedSales = filteredSales.slice(currentOrderPage * orderPageSize, (currentOrderPage + 1) * orderPageSize);

  return (
    <FarmShiftLayout
      pageTitle="Quản lý bán hàng"
      breadcrumbTitle={activeTab === 'customers' ? 'Khách hàng' : activeTab === 'create' ? 'Tạo đơn bán hàng' : 'Danh sách đơn bán'}
      breadcrumbs={[{ label: 'Quản lý bán hàng' }]}
      actions={
        <div style={{ display: 'flex', gap: '8px' }}>
          <button className="farmshift-btn farmshift-btn-excel">
            <FileSpreadsheet size={15} /> Xuất Excel
          </button>
        </div>
      }
    >
      {saveSuccess && (
        <div className={styles.saveSuccessOverlay} role="status" aria-live="polite">
          <div className={styles.saveSuccessPopup}>
            {saveSuccessPhase === 'loading' ? <span className={styles.saveSuccessSpinner} aria-label="Đang hoàn tất" /> : <span className={styles.saveSuccessCheck}><Check size={28} strokeWidth={3} /></span>}
            <strong>Đã lưu đơn bán thành công</strong>
          </div>
        </div>
      )}
      {/* ── Tabs Navigation ──────────────────────────────── */}
      <div className="farmshift-tabs">
        <button type="button" className={`farmshift-tab-btn ${activeTab === 'create' ? 'active' : ''}`} disabled={saving || !can('sales.create')} onClick={() => setActiveTab('create')}>
          <Plus size={16} /> Tạo đơn bán hàng
        </button>
        <button
          className={`farmshift-tab-btn ${activeTab === 'orders' ? 'active' : ''}`}
          onClick={() => setActiveTab('orders')}
        >
          Danh sách đơn bán
        </button>
        <button
          className={`farmshift-tab-btn ${activeTab === 'customers' ? 'active' : ''}`}
          onClick={() => setActiveTab('customers')}
        >
          Khách hàng
        </button>
      </div>

      {/* ── Tab 1: Đơn bán hàng ──────────────────────────── */}
      {activeTab === 'orders' && (
        <>
          {customerFilter && <div className={styles.customerFilter}>
            <span>Hóa đơn của khách hàng: <strong>{customerFilter}</strong></span>
            <button type="button" className="farmshift-btn farmshift-btn-secondary" onClick={clearCustomerFilter}>Bỏ lọc</button>
          </div>}
          {ordersError && <p role="alert" className={styles.error}>{ordersError}</p>}
          <div className={`farmshift-toolbar ${styles.orderToolbar}`}>
            <div className="farmshift-search-box">
              <Search size={16} color="var(--color-muted)" />
              <input
                type="text"
                placeholder="Tìm theo khách hàng, khu nuôi,....."
                aria-label="Tìm đơn bán theo khách hàng, khu nuôi, chuồng nuôi, lứa hoặc mã hóa đơn"
                value={customerFilter || searchTerm}
                onChange={(e) => {
                  setSearchTerm(e.target.value);
                  setOrderPage(0);
                  if (customerFilter) setSearchParams({ tab: 'orders' }, { replace: true });
                }}
              />
            </div>
            {customerTotals && <div className={styles.paymentSummary}>
              <span>Tổng tiền <strong>{formatMoney(customerTotals.total / 100)}</strong></span>
              <span>Đã thanh toán <strong>{formatMoney(customerTotals.paid / 100)}</strong></span>
              <span>Còn nợ <strong>{formatMoney(customerTotals.debt / 100)}</strong></span>
              <button type="button" className="farmshift-btn farmshift-btn-mint" disabled={!can('sales.pay') || customerTotals.debt <= 0}
                onClick={() => {
                  setPaymentError('');
                  setPayment({ phone: customerPhoneFilter, debt: customerTotals.debt / 100, method: 'Tiền mặt', amount: '' });
                }}>Thanh toán</button>
            </div>}
          </div>

          <div className="farmshift-card">
            {isMobile ? (
              <div style={{ padding: '12px' }}>
                <ResponsiveDataTable
                  data={pagedSales}
                  rowKey={s => s.id}
                  mode="card-on-mobile"
                  summaryItems={[
                    { label: 'Số đơn bán', value: `${filteredSales.length}` },
                    { label: 'Tổng doanh thu', value: `${Math.round(filteredSales.reduce((acc, s) => acc + Number(s.totalAmount || 0), 0)).toLocaleString('vi-VN')} đ`, tone: 'teal' },
                  ]}
                  pagination={orderPageCount > 1 ? {
                    page: currentOrderPage + 1,
                    totalPages: orderPageCount,
                    totalItems: filteredSales.length,
                    onPageChange: (p) => setOrderPage(p - 1),
                  } : null}
                  emptyState={(customerFilter || searchTerm) ? 'Không tìm thấy đơn bán phù hợp' : 'Chưa có đơn bán hàng'}
                  renderMobileCard={s => (
                    <div style={{ background: '#fff', border: '1px solid #e3ebe8', borderRadius: 14, padding: 14, display: 'flex', flexDirection: 'column', gap: 10 }}>
                      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 8 }}>
                        <button type="button" className={styles.invoiceLink} onClick={() => { setInvoiceReady(false); setSelectedSale(s); }} aria-label={`Xem hóa đơn ${s.code}`}>
                          {s.code}
                        </button>
                        <span style={{ fontSize: 12.5, fontWeight: 600, padding: '3px 8px', borderRadius: 999, background: s.totalAmount - s.paidAmount > 0 ? '#fff4e0' : '#e3f6ec', color: s.totalAmount - s.paidAmount > 0 ? '#a35f00' : '#16794a' }}>
                          {s.totalAmount - s.paidAmount > 0 ? `Còn nợ ${formatMoney(s.totalAmount - s.paidAmount)}` : 'Đã thanh toán'}
                        </span>
                      </div>
                      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(2, minmax(0, 1fr))', gap: 8, padding: 10, background: '#f8fafc', borderRadius: 10 }}>
                        <div>
                          <div style={{ fontSize: 11.5, color: '#64748b' }}>Khách hàng</div>
                          <strong style={{ fontSize: 13.5, color: '#181d26' }}>{s.customer}</strong>
                        </div>
                        <div>
                          <div style={{ fontSize: 11.5, color: '#64748b' }}>Doanh thu</div>
                          <strong style={{ fontSize: 13.5, color: '#181d26' }}>{Math.round(Number(s.totalAmount || 0)).toLocaleString('vi-VN')} đ</strong>
                        </div>
                        <div>
                          <div style={{ fontSize: 11.5, color: '#64748b' }}>Số lượng &amp; Cân nặng</div>
                          <strong style={{ fontSize: 13, color: '#334155' }}>{s.quantity.toLocaleString()} con · {s.totalWeight.toLocaleString('vi-VN')} kg</strong>
                        </div>
                        <div>
                          <div style={{ fontSize: 11.5, color: '#64748b' }}>Ngày xuất · Chuồng</div>
                          <strong style={{ fontSize: 13, color: '#334155' }}>{s.date} · {s.flock}</strong>
                        </div>
                      </div>
                      <div style={{ display: 'flex', justifyContent: 'flex-end', alignItems: 'center', gap: 10, borderTop: '1px solid #eef2f4', paddingTop: 8 }}>
                        {s.weightSlipUrl && <a href={s.weightSlipUrl} target="_blank" rel="noreferrer" className={styles.invoiceLink} aria-label={`Xem phiếu cân ${s.code}`}>Phiếu cân</a>}
                        <button type="button" className={styles.editButton} disabled={!can('sales.edit')} onClick={() => openSaleModal(s)} title="Chỉnh sửa hóa đơn" aria-label={`Sửa hóa đơn ${s.code}`} style={{ minWidth: 44, minHeight: 44 }}><Pencil size={16} /></button>
                      </div>
                    </div>
                  )}
                />
              </div>
            ) : (
            <div className={`farmshift-table-container ${styles.ordersContainer}`} style={{ border: 'none' }}>
              <table className={`farmshift-table ${styles.ordersTable}`}>
                <thead>
                  <tr>
                    <th>Mã hóa đơn</th>
                    <th>Ngày xuất</th>
                    <th>Khách hàng</th>
                    <th>Khu nuôi/Chuồng/lứa</th>
                    <th>Số lượng xuất</th>
                    <th>Tổng trọng lượng</th>
                    <th>Đơn giá</th>
                    <th>Tổng doanh thu</th>
                    <th>Trạng thái</th>
                    <th>Thao tác</th>
                  </tr>
                </thead>
                <tbody>
                  {filteredSales.length === 0 && (
                    <tr>
                      <td colSpan={10} style={{ textAlign: 'center', padding: '48px 20px', color: 'var(--color-muted)' }}>
                        <strong style={{ display: 'block', color: 'var(--color-ink)', marginBottom: '8px' }}>
                          {(customerFilter || searchTerm) ? 'Không tìm thấy đơn bán phù hợp' : 'Chưa có đơn bán hàng'}
                        </strong>
                        {(customerFilter || searchTerm) ? 'Thử tìm theo khách hàng, khu nuôi, chuồng nuôi hoặc lứa khác.' : 'Các đơn bán sau khi được tạo sẽ hiển thị tại đây.'}
                      </td>
                    </tr>
                  )}
                  {pagedSales.map(s => (
                    <tr key={s.id}>
                      <td>
                        <button type="button" className={styles.invoiceLink} onClick={() => { setInvoiceReady(false); setSelectedSale(s); }} aria-label={`Xem hóa đơn ${s.code}`}>
                          {s.code}
                        </button>
                      </td>
                      <td>{s.date}</td>
                      <td><strong>{s.customer}</strong></td>
                      <td>{s.flock}</td>
                      <td><strong>{s.quantity.toLocaleString()}</strong> con</td>
                      <td><strong>{s.totalWeight.toLocaleString('vi-VN')}</strong> kg</td>
                      <td>{s.unitPrice.toLocaleString('vi-VN')} đ/kg</td>
                      <td>
                        <strong style={{ fontSize: '14.5px', color: 'var(--color-ink)' }}>
                          {Math.round(Number(s.totalAmount || 0)).toLocaleString('vi-VN')} đ
                        </strong>
                      </td>
                      <td>
                        <span>
                          {s.totalAmount - s.paidAmount > 0 ? `Còn nợ ${formatMoney(s.totalAmount - s.paidAmount)}` : 'Đã thanh toán'}
                        </span>
                      </td>
                      <td>{s.weightSlipUrl && <a href={s.weightSlipUrl} target="_blank" rel="noreferrer" className={styles.invoiceLink} aria-label={`Xem phiếu cân ${s.code}`}>Phiếu cân</a>}<button type="button" className={styles.editButton} disabled={!can('sales.edit')} onClick={() => openSaleModal(s)} title="Chỉnh sửa hóa đơn" aria-label={`Sửa hóa đơn ${s.code}`}><Pencil size={16} /></button></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            )}
            {!isMobile && filteredSales.length > 10 && (
              <nav aria-label="Phân trang đơn bán" className={styles.pagination}>
                <span>{`${currentOrderPage * orderPageSize + 1}–${Math.min((currentOrderPage + 1) * orderPageSize, filteredSales.length)} / ${filteredSales.length} đơn bán`}</span>
                <div>
                  <button type="button" className="farmshift-btn farmshift-btn-secondary" disabled={currentOrderPage === 0} onClick={() => setOrderPage(currentOrderPage - 1)}>Trước</button>
                  <span>Trang {currentOrderPage + 1} / {orderPageCount}</span>
                  <button type="button" className="farmshift-btn farmshift-btn-secondary" disabled={currentOrderPage + 1 >= orderPageCount} onClick={() => setOrderPage(currentOrderPage + 1)}>Sau</button>
                </div>
              </nav>
            )}
          </div>
        </>
      )}

      {/* ── Tab 3: Khách hàng thương lái ─────────────────── */}
      {activeTab === 'customers' && (
        <div className="farmshift-card">
          <div className="farmshift-card-header">
            <h3 className="farmshift-card-title">Khách hàng</h3>
          </div>
          <div className="farmshift-table-container" style={{ border: 'none' }}>
            <table className="farmshift-table">
              <thead>
                <tr>
                  <th>Họ và tên/ đơn vị</th>
                  <th>Số điện thoại</th>
                  <th>Địa chỉ</th>
                  <th>Tổng mua lũy kế</th>
                  <th>Công nợ</th>
                </tr>
              </thead>
              <tbody>
                {customersLoading ? <tr><td colSpan={5} role="status">Đang tải khách hàng...</td></tr>
                  : customersError ? <tr><td colSpan={5} role="alert">{customersError} <button className="farmshift-btn farmshift-btn-secondary" onClick={() => { setCustomersLoading(true); setCustomersError(''); setCustomerRevision(value => value + 1); }}>Thử lại</button></td></tr>
                  : groupedCustomers.length === 0 ? <tr><td colSpan={5}>Chưa có khách hàng.</td></tr>
                  : groupedCustomers.slice(currentCustomerPage * 10, (currentCustomerPage + 1) * 10).map(c => (
                  <tr key={c.id}>
                    <td><button type="button" className={styles.customerLink} onClick={() => showCustomerOrders(c)} aria-label={`Xem hóa đơn của ${c.name}`}>{c.name}</button></td>
                    <td>{c.phone || '—'}</td>
                    <td>{c.address || '—'}</td>
                    <td><strong>{formatMoney(c.totalBought)}</strong></td>
                    <td>
                      {formatMoney(c.debt)}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <nav aria-label="Phân trang khách hàng" className={styles.pagination}>
            <span>{groupedCustomers.length ? `${currentCustomerPage * 10 + 1}–${Math.min((currentCustomerPage + 1) * 10, groupedCustomers.length)} / ${groupedCustomers.length} khách hàng` : '0 khách hàng'}</span>
            <div>
              <button type="button" className="farmshift-btn farmshift-btn-secondary" disabled={customersLoading || currentCustomerPage === 0} onClick={() => setCustomerPage(currentCustomerPage - 1)}>Trước</button>
              <span>Trang {currentCustomerPage + 1} / {customerPageCount}</span>
              <button type="button" className="farmshift-btn farmshift-btn-secondary" disabled={customersLoading || currentCustomerPage + 1 >= customerPageCount} onClick={() => setCustomerPage(currentCustomerPage + 1)}>Sau</button>
            </div>
          </nav>
        </div>
      )}

      {selectedSale && (
        <div className="farmshift-modal-backdrop" onClick={event => { if (event.target === event.currentTarget) setSelectedSale(null); }}>
          <div className={`farmshift-modal ${styles.modal} ${styles.invoiceModal}`} role="dialog" aria-modal="true" aria-label="Hóa đơn bán hàng">
            <div className={`farmshift-modal-header ${styles.invoiceHeader}`}>
              <button type="button" className={styles.closeButton} aria-label="Đóng chi tiết hóa đơn" onClick={() => setSelectedSale(null)}><X size={18} /></button>
            </div>
            <div className={styles.invoiceBody}><SalesInvoiceTemplate ref={invoiceRef} key={selectedSale.id} orderId={selectedSale.id} onReady={setInvoiceReady} /></div>
            <div className="farmshift-modal-footer"><button type="button" className="farmshift-btn farmshift-btn-mint" disabled={!invoiceReady} onClick={() => invoiceRef.current?.print()}><Printer size={16} />Xuất hóa đơn</button></div>
          </div>
        </div>
      )}

      {/* Creation lives in its own tab; editing keeps the existing dialog. */}
      {(activeTab === 'create' || showAddModal) && (
        <div className={isSaleDialog ? 'farmshift-modal-backdrop' : styles.salePage} onClick={event => {
          const isSaleFormDirty = Boolean(
            ocrFile || newSale.customer || newSale.quantity || newSale.totalWeight || newSale.unitPrice || newSale.note
          );
          if (showAddModal && event.target === event.currentTarget && !saving && !isSaleFormDirty) closeSaleForm();
        }}>
          <div className={isSaleDialog ? `farmshift-modal ${styles.modal} ${styles.saleModal} ${ocrFile ? styles.ocrModal : ''}` : `farmshift-card ${styles.salePageCard}`} role={isSaleDialog ? 'dialog' : 'region'} aria-modal={isSaleDialog ? true : undefined} aria-labelledby="sale-modal-title">
            <div className="farmshift-modal-header">
              <h3 id="sale-modal-title" className="farmshift-modal-title">{editingSale ? `Chỉnh sửa hóa đơn ${editingSale.code}` : ocrFile ? 'Đối chiếu phiếu cân & Tạo đơn bán hàng' : 'Tạo đơn bán hàng'}</h3>
              {!editingSale && !ocrFile && (
                <button
                  type="button"
                  className="farmshift-btn farmshift-btn-mint"
                  disabled={saving || ocrBusy || cyclesLoading || !can('sales.ocr')} onClick={() => setShowCapture(true)}
                >
                  {ocrBusy ? (
                    <>
                      <Loader2 size={16} color="#ffffff" className="farmshift-spinner" />
                      <span>Đang trích xuất...</span>
                    </>
                  ) : (
                    <>
                      <ScanText size={16} />
                      <span>Bóc tách phiếu cân</span>
                    </>
                  )}
                </button>
              )}
              {isSaleDialog && <button
                disabled={saving}
                onClick={closeSaleForm}
                type="button"
                className={styles.closeButton}
                aria-label="Đóng"
              >
                <X size={18} />
              </button>}
            </div>
            <div className={[isSaleDialog && styles.saleDialogContent, ocrFile && styles.ocrReview].filter(Boolean).join(' ')}>
            {ocrFile && <aside className={styles.weightPreview} aria-label="Phiếu cân gốc">
              <h4 title={ocrFile.name}>Phiếu cân gốc · {ocrFile.name}</h4>
              <WeightSlipPreview file={ocrFile} imageUrl={ocrPreview} />
              <div className={styles.captureActions}><button type="button" className="farmshift-btn farmshift-btn-secondary" disabled={saving || ocrBusy || !can('sales.ocr')} onClick={() => setShowCapture(true)}>Chọn phiếu khác</button><button type="button" className="farmshift-btn farmshift-btn-secondary" disabled={saving} onClick={clearOcr}>Bỏ phiếu cân</button></div>
            </aside>}
            <form className={styles.saleForm} onSubmit={handleCreateSale} noValidate>
              <div className={`farmshift-modal-body ${styles.saleBody}`}>
                {ocrBusy && (
                  <div role="status" className={`${styles.ocrLoadingStatus} ${styles.fullField}`}>
                    <Loader2 size={18} color="#10b981" className="farmshift-spinner" />
                    <span>Đang trích xuất dữ liệu phiếu cân, vui lòng chờ...</span>
                  </div>
                )}
                {ocrError && <p role="alert" className={`${styles.error} ${styles.fullField}`}>{ocrError}</p>}
                {ocrDraft && <div role="status" className={`${styles.ocrNotice} ${styles.fullField}`}>{getSystemMessage('MSG30')}</div>}
                {ocrDraft && (ocrDraft.warnings?.length > 0 || ocrDraft.reviewFields?.length > 0) && (
                  <div role="status" aria-label="Đối chiếu dữ liệu OCR" className={`${styles.ocrReviewWarning} ${styles.fullField}`}>
                    <strong>* {getSystemMessage('MSG55')}</strong>
                    {ocrDraft.warnings?.length > 0 && <ul>{[...new Set(ocrDraft.warnings)].map(warning => <li key={warning}>{warning}</li>)}</ul>}
                  </div>
                )}
                {saveError && <p role="alert" className={styles.error}>{saveError}</p>}
                <div className={styles.fieldRow}>
                  <div className={`farmshift-form-group ${ocrReviewClass('customer')}`}>
                    <label className="farmshift-form-label">Người mua <span className={styles.required}>*</span></label>
                    <input
                      type="text"
                      className="farmshift-form-control"
                      required
                      value={newSale.customer}
                      onChange={event => setNewSale(previous => ({ ...previous, customer: event.target.value }))}
                    />
                  </div>
                  <div className={`farmshift-form-group ${ocrReviewClass('date')}`}>
                    <label className="farmshift-form-label" htmlFor="sale-date">Ngày xuất chuồng <span className={styles.required}>*</span></label>
                    <DateInput
                      id="sale-date"
                      calendarLabel="Chọn ngày xuất chuồng"
                      required
                      value={newSale.date}
                      onChange={date => setNewSale(previous => ({ ...previous, date }))}
                    />
                  </div>
                </div>

                <div className={`farmshift-form-group ${ocrReviewClass('phone')}`}>
                  <label className="farmshift-form-label" htmlFor="sale-phone">Số điện thoại <span className={styles.required}>*</span></label>
                  <input id="sale-phone" type="tel" inputMode="numeric" pattern="[0-9]{10,11}" maxLength={11} required className="farmshift-form-control" value={newSale.phone} onChange={event => {
                    const phone = event.target.value.replace(/[^0-9]/g, '');
                    const existing = customers.find(customer => customer.phone?.trim() === phone);
                    setNewSale(previous => ({
                      ...previous,
                      phone,
                      ...(existing ? {
                        customer: existing.name || '',
                        address: existing.address || '',
                      } : {}),
                    }));
                  }} />
                </div>
                <div className="farmshift-form-group">
                  <label className="farmshift-form-label" htmlFor="sale-address">Địa chỉ <span className={styles.required}>*</span></label>
                  <input id="sale-address" required maxLength={255} className="farmshift-form-control" value={newSale.address} onChange={event => setNewSale({ ...newSale, address: event.target.value })} />
                </div>


                <div className={`farmshift-form-group ${styles.wideField}`}>
                  <label className="farmshift-form-label">Khu nuôi - chuồng - lứa <span className={styles.required}>*</span></label>
                  <select
                    className="farmshift-form-control"
                    required
                    disabled={Boolean(editingSale) || cyclesLoading || !!cyclesError}
                    value={newSale.flock}
                    onChange={event => { setNewSale(previous => ({ ...previous, flock: event.target.value, flockId: '', ...(!ocrDraft ? { gender: '', maleQuantity: '', femaleQuantity: '', ocrGender: null } : {}) })); setExtraLines(previous => previous.map(line => ({ ...line, flockId: '', ...(!ocrDraft ? { gender: '', maleQuantity: '', femaleQuantity: '', ocrGender: null } : {}) }))); setSaveError(''); }}
                  >
                    <option value="">{cyclesLoading ? 'Đang tải...' : 'Chọn khu nuôi - chuồng - lứa'}</option>
                    {cycleOptions.map(option => <option key={option.id} value={option.id}>{option.label}</option>)}
                  </select>
                  {cyclesError && <p role="alert" className={styles.error}>{cyclesError} <button type="button" className="farmshift-btn farmshift-btn-secondary" onClick={() => openSaleModal(editingSale)}>Thử lại</button></p>}
                  {!cyclesLoading && !cyclesError && cycleOptions.length === 0 && <p className={styles.hint}>Chưa có lứa nuôi trong cơ sở dữ liệu.</p>}
                </div>

                {flocksLoading && <p className={`${styles.hint} ${styles.fullField}`}>Đang tải đàn...</p>}
                {flocksError && <p role="alert" className={`${styles.error} ${styles.fullField}`}>{flocksError} <button type="button" onClick={() => setFlockRevision(value => value + 1)}>Thử lại</button></p>}
                <SalesDetailLines lines={detailLines} flocks={editableFlocks} totalStock={flockDetails?.metrics?.currentQuantity ?? cycleOptions.find(option => option.id === newSale.flock)?.headcount}
                  lockSelection={Boolean(editingSale)}
                  stockKnown={Boolean(flockDetails?.flocks?.length) || (flockDetails?.metrics?.currentQuantity ?? cycleOptions.find(option => option.id === newSale.flock)?.headcount) != null}
                  disabled={saving || ocrBusy || flocksLoading || Boolean(flocksError)}
                  showGender={Boolean(ocrDraft || editingSale?.weightSlipUrl || editingSale?.maleQuantity != null || editingSale?.items?.some(line => line.maleQuantity != null) || detailLines.some(line => line.maleQuantity !== '' && line.maleQuantity != null))}
                  validationMessage={detailLines.some(line => {
                    const quantity = Number(line.quantity);
                    const totalWeight = Number(line.totalWeight);
                    const unitPrice = Number(String(line.unitPrice || '').replace(/\./g, '').replace(',', '.'));
                    return (line.quantity !== '' && (!Number.isSafeInteger(quantity) || quantity <= 0))
                      || (line.totalWeight !== '' && (!Number.isFinite(totalWeight) || totalWeight <= 0))
                      || (line.unitPrice !== '' && (!Number.isFinite(unitPrice) || unitPrice <= 0));
                  }) ? '* Số con xuất, tổng khối lượng và đơn giá phải lớn hơn 0.' : ''}
                  onChange={changeDetailLine} onAdd={() => setExtraLines(previous => [...previous, emptySalesLine()])} onRemove={removeDetailLine} reviewClass={ocrReviewClass} />
                {ocrDraft && <details className={`${styles.ocrOriginalRows} ${styles.fullField}`}>
                  <summary>Chi tiết lượt cân gốc ({ocrDraft.weighings?.length || 0} lượt)</summary>
                  <WeightSlipDetails draft={ocrDraft} />
                </details>}

                <div className="farmshift-form-group">
                  <label className="farmshift-form-label" htmlFor="sale-tax-code">Mã số thuế</label>
                  <input
                    id="sale-tax-code"
                    className="farmshift-form-control"
                    maxLength={50}
                    value={newSale.taxCode}
                    onChange={event => setNewSale({ ...newSale, taxCode: event.target.value })}
                  />
                </div>

                <div className={`${styles.customerInvoiceFields} ${styles.fullField}`}>
                  <div className="farmshift-form-group">
                    <label className="farmshift-form-label" htmlFor="sale-payment-status">
                      Trạng thái <span className={styles.required}>*</span>
                    </label>
                    <select
                      id="sale-payment-status"
                      className="farmshift-form-control"
                      required
                      value={newSale.paymentStatus}
                      onChange={event => {
                        const nextStatus = event.target.value;
                        setNewSale(previous => {
                          const nextMethod = nextStatus === 'DEBT' ? '' : (previous.paymentMethod || 'Tiền mặt');
                          return {
                            ...previous,
                            paymentStatus: nextStatus,
                            paymentMethod: nextMethod,
                            paidAmount: nextStatus === 'PAID' ? '' : previous.paidAmount
                          };
                        });
                      }}
                    >
                      <option value="PAID">Đã thanh toán</option>
                      <option value="DEBT">Nợ</option>
                      <option value="PARTIAL">Thanh toán 1 phần</option>
                    </select>
                  </div>

                  <div className="farmshift-form-group">
                    <label className="farmshift-form-label" htmlFor="sale-payment-method">
                      Hình thức thanh toán {newSale.paymentStatus !== 'DEBT' && <span className={styles.required}>*</span>}
                    </label>
                    <select
                      id="sale-payment-method"
                      className="farmshift-form-control"
                      disabled={newSale.paymentStatus === 'DEBT'}
                      required={newSale.paymentStatus !== 'DEBT'}
                      value={newSale.paymentStatus === 'DEBT' ? '' : newSale.paymentMethod}
                      onChange={event => {
                        const method = event.target.value;
                        setNewSale(previous => ({
                          ...previous,
                          paymentMethod: method
                        }));
                      }}
                    >
                      {newSale.paymentStatus === 'DEBT' ? (
                        <option value="">-- Để trống --</option>
                      ) : (
                        <>
                          <option value="Tiền mặt">Tiền mặt</option>
                          <option value="Chuyển khoản">Chuyển khoản</option>
                          <option value="Tiền mặt / Chuyển khoản">Tiền mặt / Chuyển khoản</option>
                          {newSale.paymentMethod && !['Tiền mặt','Chuyển khoản','Tiền mặt / Chuyển khoản'].includes(newSale.paymentMethod) && (
                            <option value={newSale.paymentMethod}>{newSale.paymentMethod}</option>
                          )}
                        </>
                      )}
                    </select>
                  </div>
                </div>
                {newSale.paymentStatus === 'PARTIAL' && <div className="farmshift-form-group">
                  <label className="farmshift-form-label" htmlFor="sale-paid-amount">Số tiền đã trả (đ) <span className={styles.required}>*</span></label>
                  <CurrencyInput id="sale-paid-amount" required pattern="[1-9][0-9.]*" title="Nhập số tiền đã trả lớn hơn 0" inputClassName="farmshift-form-control" value={newSale.paidAmount} onChange={event => setNewSale({ ...newSale, paidAmount: event.target.value })} />
                </div>}

                <div className={`farmshift-form-group ${newSale.paymentStatus === 'PARTIAL' ? styles.fullField : styles.wideField}`}>
                  <label className="farmshift-form-label">Ghi chú xuất bán</label>
                  <input
                    type="text"
                    className="farmshift-form-control"
                    value={newSale.note}
                    onChange={(e) => setNewSale({ ...newSale, note: e.target.value })}
                  />
                </div>
                <p className={styles.saleTotal}>
                  <span>{saleTotals.quantity.toLocaleString('vi-VN')} con · {saleTotals.weight.toLocaleString('vi-VN', { maximumFractionDigits: 3 })} kg · </span>
                  {saleTotals.quantity > 0 && saleTotals.weight > 0 && (
                    <>Bình quân: <strong>{(saleTotals.weight / saleTotals.quantity).toLocaleString('vi-VN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })} kg/con</strong> · </>
                  )}
                  Tổng tiền: <strong>{formatMoney(saleTotals.amount)}</strong>
                </p>
              </div>

              <div className="farmshift-modal-footer">
                <button
                  type="button"
                  className="farmshift-btn farmshift-btn-secondary"
                  disabled={saving}
                onClick={closeSaleForm}
                >
                  Hủy
                </button>
                <button type="submit" disabled={!can(editingSale ? 'sales.edit' : 'sales.create') || saving || ocrBusy || flocksLoading || !!flocksError || !!ocrError || (ocrFile && !ocrDraft)} className="farmshift-btn farmshift-btn-mint">
                  {saving ? 'Đang lưu...' : editingSale ? 'Lưu thay đổi' : ocrFile ? 'Xác nhận và lưu đơn bán' : 'Lưu đơn bán'}
                </button>
              </div>
            </form>
            </div>
          </div>
        </div>
      )}

      {payment && (
        <div className="farmshift-modal-backdrop" onClick={event => {
          if (event.target === event.currentTarget && !paying && !payment.amount) setPayment(null);
        }}>
          <form className={`farmshift-modal ${styles.modal} ${styles.paymentModal}`} role="dialog" aria-modal="true" aria-labelledby="sales-payment-title" onSubmit={submitPayment}>
            <div className="farmshift-modal-header">
              <h3 id="sales-payment-title" className="farmshift-modal-title">Thanh toán công nợ</h3>
            </div>
            <div className={`farmshift-modal-body ${styles.paymentBody}`}>
              <p>Còn nợ <strong>{formatMoney(payment.debt)}</strong></p>
              <div className="farmshift-form-group">
                <label className="farmshift-form-label" htmlFor="sales-payment-method">Hình thức thanh toán</label>
                <select id="sales-payment-method" className="farmshift-form-control" value={payment.method} disabled={paying}
                  onChange={event => setPayment(previous => ({ ...previous, method: event.target.value }))}>
                  <option>Tiền mặt</option>
                  <option>Chuyển khoản</option>
                </select>
              </div>
              <div className="farmshift-form-group">
                <label className="farmshift-form-label" htmlFor="sales-payment-amount">Số tiền thanh toán (đ)</label>
                <CurrencyInput
                  id="sales-payment-amount"
                  inputClassName="farmshift-form-control"
                  required
                  value={payment.amount}
                  disabled={paying}
                  onChange={event => setPayment(previous => ({ ...previous, amount: event.target.value }))}
                />
              </div>
              {paymentError && <p role="alert" className={styles.error}>{paymentError}</p>}
            </div>
            <div className="farmshift-modal-footer">
              <button type="button" className="farmshift-btn farmshift-btn-secondary" disabled={paying} onClick={() => setPayment(null)}>Đóng</button>
              <button type="submit" className="farmshift-btn farmshift-btn-mint" disabled={!can('sales.pay') || paying || !customerTotals || customerTotals.debt / 100 !== payment.debt}>
                {paying ? 'Đang thanh toán...' : 'Xác nhận thanh toán'}
              </button>
            </div>
          </form>
        </div>
      )}
      {showCapture && <WeightSlipCapture onFile={readWeightSlip} onClose={() => setShowCapture(false)} />}
    </FarmShiftLayout>
  );
};
