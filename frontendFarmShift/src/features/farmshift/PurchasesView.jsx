// src/features/farmshift/PurchasesView.jsx
// Quản lý Hóa đơn nhập hàng, Nhà cung cấp & Tags chuẩn FarmShift & DESIGN.md
import React, { useState, useEffect, useCallback, useRef, useMemo } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import {
  Plus, Search, FileSpreadsheet, Eye, ScanText,
  DollarSign, Upload, Tag, Printer,
  Trash2, Pencil, AlertTriangle, PackageCheck, Loader2,
  ZoomIn, ZoomOut, RotateCw, ExternalLink, FileText,
  Camera, RefreshCw, Smartphone, ArrowLeft, Image as ImageIcon
} from 'lucide-react';
import { FarmShiftLayout } from '../../layouts/FarmShiftLayout';
import { useNotification } from '../../context/NotificationContext';
import { useAuth } from '../../context/AuthContext';
import {
  listPurchases,
  createPurchase,
  importStock,
  payPurchase,
  cancelPurchase,
  ocrPurchase,
  listPurchaseTags,
  createPurchaseTag,
  updatePurchaseTag,
  deletePurchaseTag
} from '../../services/purchaseService';
import { listSuppliers, createSupplier, updateSupplier, deleteSupplier } from '../../services/supplierService';
import { getDebtSummary, getSupplierDebtHistory } from '../../services/debtService';
import { fileService } from '../../services/fileService';
import { listProductTypes } from '../../services/productTypeService';
import { listAllInventoryItems } from '../../services/inventoryItemService';
import { listMeasurementUnits } from '../../services/measurementUnitService';
import { useRealtimeRefresh } from '../../hooks/useRealtimeRefresh';
import styles from './PurchasesView.module.css';
import { PurchaseRowActions } from './PurchaseRowActions';
import { CurrencyInput } from '../../components/CurrencyInput/CurrencyInput';
import { QuantityInput } from '../../components/QuantityInput/QuantityInput';
import { getSystemMessage } from '../../constants/systemMessages';
import { PurchaseWarehouseSelect } from './PurchaseWarehouseSelect';
import { ConfirmStockImport } from './ConfirmStockImport';
import { PrintablePurchaseVoucher } from './PrintablePurchaseVoucher';
import { PurchaseInvoiceTemplate } from './PurchaseInvoiceTemplate';
import { dataCache, getPersistedTab, setPersistedTab } from '../../services/dataCache';
import { useViewport } from '../../hooks/useViewport';
import { ResponsiveDataTable } from '../../components/common/ResponsiveDataTable';
import { MobileFilterSheet } from '../../components/common/MobileFilterSheet';

export const PurchasesView = () => {
  const { showToast } = useNotification();
  const { user } = useAuth();
  const { isMobile } = useViewport();
  const isOwnerOrAccountant = user?.role === 'ROLE_FARM_OWNER' || user?.role === 'ROLE_ACCOUNTANT';

  const [activeTab, setActiveTabState] = useState(() => getPersistedTab('farmshift_tab_purchases', 'orders'));
  const setActiveTab = (tab) => {
    setActiveTabState(tab);
    setPersistedTab('farmshift_tab_purchases', tab);
  };

  const initialPurchases = dataCache.peek('/purchases');
  const initialSuppliers = dataCache.peek('/suppliers');
  const initialTags = dataCache.peek('/purchase-tags');
  const initialProductTypes = dataCache.peek('/product-types');
  const initialProductCategories = dataCache.peek('/inventory-items');
  const [purchases, setPurchases] = useState(() => (Array.isArray(initialPurchases) ? initialPurchases : []));
  const [suppliers, setSuppliers] = useState(() => (Array.isArray(initialSuppliers) ? initialSuppliers : []));
  const supplierNameCounts = useMemo(() => {
    const counts = new Map();
    for (const supplier of suppliers) {
      const key = supplier.name?.trim().toLowerCase();
      counts.set(key, (counts.get(key) || 0) + 1);
    }
    return counts;
  }, [suppliers]);
  const [tags, setTags] = useState(() => (Array.isArray(initialTags) ? initialTags : []));
  const [productTypes, setProductTypes] = useState(() => (Array.isArray(initialProductTypes) ? initialProductTypes : []));
  const [productCategories, setProductCategories] = useState(() => (Array.isArray(initialProductCategories) ? initialProductCategories : []));
  const productOptions = useMemo(() => {
    const unique = new Map();
    for (const product of productCategories) {
      if (!product.warehouseId) continue;
      const key = JSON.stringify([product.warehouseId, product.productId ?? product.name?.normalize('NFC').trim().toLocaleLowerCase('vi')]);
      if (!unique.has(key)) unique.set(key, product);
    }
    return [...unique.values()];
  }, [productCategories]);
  const [productLoading, setProductLoading] = useState(false);
  const [productError, setProductError] = useState('');
  const [productRevision, setProductRevision] = useState(0);
  const [units, setUnits] = useState([]);
  const [unitsLoading, setUnitsLoading] = useState(false);
  const [unitsError, setUnitsError] = useState('');
  const [creationTime, setCreationTime] = useState('');
  const [loading, setLoading] = useState(() => !(initialPurchases && initialSuppliers));
  const [searchTerm, setSearchTerm] = useState('');
  const [filterPayment, setFilterPayment] = useState('ALL');
  const [filterStock, setFilterStock] = useState('ALL');
  const [filterTag, setFilterTag] = useState('ALL');
  const [orderPage, setOrderPage] = useState(1);
  const [orderPageSize, setOrderPageSize] = useState(15);
  const [revision, setRevision] = useState(0);

  useEffect(() => {
    setOrderPage(1);
  }, [searchTerm, filterPayment, filterStock, filterTag]);

  // Modals state
  const [selectedOrder, setSelectedOrder] = useState(null);
  const [searchParams, setSearchParams] = useSearchParams();
  const linkedInvoiceId = searchParams.get('invoice');
  const [orderViewTab, setOrderViewTab] = useState('info'); // 'info' | 'voucher'
  const [showAddModal, setShowAddModal] = useState(false);
  const [savingPo, setSavingPo] = useState(false);
  const pendingPo = useRef(false);
  const [warehouseReady, setWarehouseReady] = useState({});
  const [showOcrModal, setShowOcrModal] = useState(false);
  const [ocrBanner, setOcrBanner] = useState(false);
  const [isOcrDraft, setIsOcrDraft] = useState(false);
  const [ocrLoading, setOcrLoading] = useState(false);
  const [ocrWarnings, setOcrWarnings] = useState([]);
  const [ocrPreviewUrl, setOcrPreviewUrl] = useState(null);
  const [ocrPreviewName, setOcrPreviewName] = useState('');
  const [ocrPreviewType, setOcrPreviewType] = useState('image/png');
  const [ocrZoom, setOcrZoom] = useState(1);
  const [ocrRotation, setOcrRotation] = useState(0);
  const [dragOver, setDragOver] = useState(false);
  const fileInputRef = useRef(null);
  const purchaseInvoiceRef = useRef(null);
  const cameraInputRef = useRef(null);
  const videoRef = useRef(null);
  const [ocrTab, setOcrTab] = useState('upload'); // 'upload' | 'camera'
  const [cameraStream, setCameraStream] = useState(null);
  const [facingMode, setFacingMode] = useState('environment'); // 'environment' | 'user'
  const [cameraError, setCameraError] = useState('');
  const [isCameraStarting, setIsCameraStarting] = useState(false);
  const [showPaymentModal, setShowPaymentModal] = useState(false);
  const [stockConfirmation, setStockConfirmation] = useState(null);
  const [paymentAmount, setPaymentAmount] = useState('');
  const [paymentNote, setPaymentNote] = useState('');
  const [attachedInvoiceFile, setAttachedInvoiceFile] = useState(null);
  const [debtSummary, setDebtSummary] = useState(null);
  const [debtLoading, setDebtLoading] = useState(false);
  const [supplierDetailModal, setSupplierDetailModal] = useState(null);

  // Supplier modal
  const [supplierModal, setSupplierModal] = useState(null); // { mode: 'create'|'edit'|'delete', item }
  const [supplierForm, setSupplierForm] = useState({
    name: '', representative: '', phone: '', productTypeId: '',
    email: '', address: '', taxCode: '', bankName: '', bankAccount: '',
    paymentPolicy: 'Trả theo đơn', note: '', tagIds: []
  });

  // Tag modal
  const [tagModal, setTagModal] = useState(null); // { mode: 'create'|'edit'|'delete', item }
  const [tagForm, setTagForm] = useState({ name: '', color: '#019788', description: '' });

  // Direct Frontend Validation Error States
  const [poErrors, setPoErrors] = useState({});
  const poErrorMessages = Object.entries(poErrors).flatMap(([field, value]) =>
    field === 'items' ? (value || []).flatMap((row, index) => Object.values(row || {}).filter(Boolean).map(message => `Dòng ${index + 1}: ${message}`))
      : value ? [value] : []).concat(!isOcrDraft && productError ? [productError] : [], !isOcrDraft && unitsError ? [unitsError] : []);

  const [supplierErrors, setSupplierErrors] = useState({});
  const [tagErrors, setTagErrors] = useState({});
  const [paymentError, setPaymentError] = useState('');

  // New purchase state
  const [newPo, setNewPo] = useState({
    supplierId: '',
    supplierName: '',
    supplierTaxCode: '',
    date: new Date().toISOString().split('T')[0],
    note: '',
    referenceCode: '',
    paymentStatus: 'Trả sau',
    paidAmount: '',
    stockStatus: 'Chưa nhập kho',
    tagIds: [],
    items: [
      { productCategoryId: '', name: '', qty: 1, unit: '', price: 0 }
    ]
  });

  // Re-fetch trigger
  const fetchData = useCallback(() => {
    setLoading(true);
    setRevision(r => r + 1);
  }, []);

  useRealtimeRefresh(
    ['/purchases', '/suppliers', '/purchase-tags', '/product-types', '/inventory-items', '/debts'],
    () => setRevision(r => r + 1)
  );

  useEffect(() => {
    let cancelled = false;
    (async () => {
      try {
        const [pos, sups, tgs, pts, cats] = await Promise.all([
          listPurchases(searchTerm, filterPayment).catch(() => []),
          listSuppliers().catch(() => []),
          listPurchaseTags().catch(() => []),
          listProductTypes().catch(() => []),
          listAllInventoryItems().catch(() => [])
        ]);
        if (!cancelled) {
          setPurchases(Array.isArray(pos) ? pos : []);
          setSuppliers(Array.isArray(sups) ? sups : []);
          setTags(Array.isArray(tgs) ? tgs : []);
          setProductTypes(Array.isArray(pts) ? pts : []);
          setProductCategories(Array.isArray(cats) ? cats : []);
          if (!searchTerm && filterPayment === 'ALL') {
            dataCache.set('/purchases', pos);
            dataCache.set('/suppliers', sups);
            dataCache.set('/purchase-tags', tgs);
            dataCache.set('/product-types', pts);
            dataCache.set('/inventory-items', cats);
          }
          setLoading(false);
        }
      } catch (err) {
        console.error('Lỗi tải dữ liệu Hóa đơn nhập hàng:', err);
        if (!cancelled) setLoading(false);
      }
    })();
    return () => { cancelled = true; };
  }, [searchTerm, filterPayment, revision]);

  useEffect(() => {
    if (activeTab !== 'debts' && activeTab !== 'suppliers') return;
    let cancelled = false;
    setDebtLoading(true);
    getDebtSummary()
      .then(data => {
        if (!cancelled && data && typeof data === 'object' && 'supplierPayables' in data) {
          setDebtSummary(data);
        }
      })
      .catch(() => {})
      .finally(() => { if (!cancelled) setDebtLoading(false); });
    return () => { cancelled = true; };
  }, [activeTab, revision]);

  const openSupplierDetailModal = async (sup) => {
    if (!sup) return;
    const localInvoices = purchases.filter(p => String(p.supplierId) === String(sup.id) || p.supplier === sup.name);
    let running = 0;
    const fallbackLedger = [...localInvoices]
      .filter(inv => inv.stockStatus !== 'Đã hủy')
      .sort((a, b) => String(a.date || '').localeCompare(String(b.date || '')))
      .flatMap(inv => {
        const entries = [];
        running += Number(inv.totalAmount || 0);
        entries.push({
          entryType: 'PURCHASE_INVOICE',
          date: inv.date,
          referenceCode: inv.code,
          description: `Nhập hàng ${inv.code}${inv.referenceCode ? ` (CT: ${inv.referenceCode})` : ''}`,
          debitAmount: Number(inv.totalAmount || 0),
          creditAmount: 0,
          runningBalance: running,
          invoiceId: inv.id,
          paymentStatus: inv.paymentStatus
        });
        if (Number(inv.paidAmount || 0) > 0) {
          running = Math.max(0, running - Number(inv.paidAmount || 0));
          entries.push({
            entryType: 'PAYMENT',
            date: inv.date,
            referenceCode: inv.code,
            description: `Thanh toán đơn ${inv.code}`,
            debitAmount: 0,
            creditAmount: Number(inv.paidAmount || 0),
            runningBalance: running,
            invoiceId: inv.id,
            paymentStatus: inv.paymentStatus
          });
        }
        return entries;
      });
    const fallbackHistory = {
      supplierId: sup.id,
      supplierName: sup.name,
      productTypeName: sup.productTypeName,
      representative: sup.representative,
      phone: sup.phone,
      email: sup.email,
      address: sup.address,
      taxCode: sup.taxCode,
      bankName: sup.bankName,
      bankAccount: sup.bankAccount,
      paymentPolicy: sup.paymentPolicy,
      note: sup.note,
      totalPurchased: Number(sup.totalPurchased ?? localInvoices.reduce((s, p) => s + Number(p.totalAmount || 0), 0)),
      totalPaid: localInvoices.reduce((s, p) => s + Number(p.paidAmount || 0), 0),
      currentDebt: Number(sup.debt ?? localInvoices.reduce((s, p) => s + Number(p.debtAmount || 0), 0)),
      invoices: localInvoices,
      ledger: fallbackLedger
    };
    setSupplierDetailModal({ supplier: sup, history: fallbackHistory, loading: true });
    try {
      const remote = await getSupplierDebtHistory(sup.id);
      if (remote && typeof remote === 'object' && 'supplierId' in remote) {
        setSupplierDetailModal({ supplier: sup, history: remote, loading: false });
        return;
      }
    } catch {}
    setSupplierDetailModal(prev => prev ? { ...prev, loading: false } : null);
  };

  // Mở thẳng một hóa đơn từ liên kết ?invoice=<id> (ví dụ hóa đơn con giống ở trang chuồng).
  useEffect(() => {
    if (!linkedInvoiceId || loading) return;
    const linked = purchases.find(p => String(p.id) === linkedInvoiceId);
    if (linked) setSelectedOrder(linked);
    setSearchParams({}, { replace: true });
  }, [linkedInvoiceId, loading, purchases, setSearchParams]);

  useEffect(() => {
    const handleAiAction = (event) => {
      const action = event.detail;
      if (!action) return;
      if (action.executed || action.uiCommand === 'REFRESH_DATA') {
        fetchData();
      }
      if (action.uiCommand === 'OPEN_CREATE_PURCHASE_MODAL') {
        setShowAddModal(true);
        if (action.prefillData) {
          setNewPo(prev => ({
            ...prev,
            supplierName: action.prefillData.supplierName || prev.supplierName,
            supplierId: action.prefillData.supplierId || prev.supplierId,
            date: action.prefillData.date || prev.date
          }));
        }
      }
    };
    window.addEventListener('farmshift:ai-action', handleAiAction);
    return () => window.removeEventListener('farmshift:ai-action', handleAiAction);
  }, [fetchData]);

  useEffect(() => {
    if (!showAddModal || isOcrDraft) return;
    let cancelled = false;
    setProductLoading(true); setProductError('');
    listAllInventoryItems().then(data => { if (!cancelled) setProductCategories(Array.isArray(data) ? data : []); })
      .catch(() => { if (!cancelled) { setProductCategories([]); setProductError('Không tải được hàng hóa từ database. Vui lòng thử lại.'); } })
      .finally(() => { if (!cancelled) setProductLoading(false); });
    return () => { cancelled = true; };
  }, [showAddModal, productRevision, isOcrDraft]);

  useEffect(() => {
    if (!showAddModal || isOcrDraft) return;
    let cancelled = false;
    setUnitsLoading(true); setUnitsError('');
    listMeasurementUnits().then(data => { if (!cancelled) setUnits(Array.isArray(data) ? data : []); })
      .catch(() => { if (!cancelled) { setUnits([]); setUnitsError('Không tải được đơn vị tính. Vui lòng thử lại.'); } })
      .finally(() => { if (!cancelled) setUnitsLoading(false); });
    return () => { cancelled = true; };
  }, [showAddModal, productRevision, isOcrDraft]);

  useEffect(() => {
    if (!showAddModal) return;
    const now = new Date();
    const date = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`;
    setCreationTime(now.toLocaleString('vi-VN', { hour12: false }));
    setNewPo(previous => ({ ...previous, date, paymentStatus: 'Trả sau', stockStatus: 'Chưa nhập kho', paidAmount: '' }));
  }, [showAddModal]);

  const stopCamera = useCallback(() => {
    if (cameraStream) {
      cameraStream.getTracks().forEach(track => track.stop());
      setCameraStream(null);
    }
    if (videoRef.current) {
      videoRef.current.srcObject = null;
    }
  }, [cameraStream]);

  const handleVideoRef = useCallback((node) => {
    videoRef.current = node;
    if (node && cameraStream) {
      node.srcObject = cameraStream;
      node.play().catch(() => {});
    }
  }, [cameraStream]);

  useEffect(() => {
    if (ocrTab === 'camera' && cameraStream && videoRef.current) {
      videoRef.current.srcObject = cameraStream;
      videoRef.current.play().catch(() => {});
    }
  }, [cameraStream, ocrTab]);

  const startCamera = async (facing = facingMode) => {
    setCameraError('');
    setIsCameraStarting(true);
    try {
      if (cameraStream) {
        cameraStream.getTracks().forEach(t => t.stop());
      }
      if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
        throw new Error('Thiết bị không hỗ trợ camera trực tiếp');
      }
      let stream;
      try {
        stream = await navigator.mediaDevices.getUserMedia({
          video: {
            facingMode: facing ? { ideal: facing } : undefined,
            width: { ideal: 1920, min: 640 },
            height: { ideal: 1080, min: 480 }
          },
          audio: false
        });
      } catch (errFallback) {
        console.warn('Fallback to basic video constraints:', errFallback);
        stream = await navigator.mediaDevices.getUserMedia({
          video: true,
          audio: false
        });
      }
      setCameraStream(stream);
      if (videoRef.current) {
        videoRef.current.srcObject = stream;
        videoRef.current.play().catch(() => {});
      }
    } catch (err) {
      console.warn('Camera error:', err);
      setCameraError('Không thể mở camera (thiết bị không hỗ trợ hoặc chưa cấp quyền). Bạn có thể bấm "App máy ảnh" hoặc tải ảnh từ thiết bị.');
    } finally {
      setIsCameraStarting(false);
    }
  };

  const handleRetakeOcr = () => {
    setShowAddModal(false);
    setOcrBanner(false);
    setIsOcrDraft(false);
    setOcrPreviewUrl(null);
    setOcrRotation(0);
    setOcrWarnings([]);
    setShowOcrModal(true);
    setOcrTab('upload');
  };

  const handleSwitchFacing = () => {
    const nextFacing = facingMode === 'environment' ? 'user' : 'environment';
    setFacingMode(nextFacing);
    startCamera(nextFacing);
  };

  const handleCapturePhoto = () => {
    if (!videoRef.current) return;
    const video = videoRef.current;
    const canvas = document.createElement('canvas');
    canvas.width = video.videoWidth || 1280;
    canvas.height = video.videoHeight || 720;
    const ctx = canvas.getContext('2d');
    ctx.drawImage(video, 0, 0, canvas.width, canvas.height);

    stopCamera();

    canvas.toBlob((blob) => {
      if (blob) {
        const file = new File([blob], `hoa-don-camera-${Date.now()}.jpg`, { type: 'image/jpeg' });
        handleTriggerOcr(file);
      }
    }, 'image/jpeg', 0.95);
  };

  const handleCloseOcrModal = useCallback(() => {
    if (ocrLoading) return;
    stopCamera();
    setShowOcrModal(false);
    setOcrTab('upload');
    setCameraError('');
  }, [ocrLoading, stopCamera]);

  useEffect(() => {
    return () => {
      stopCamera();
    };
  }, [stopCamera]);

  const isPaymentDirty = Boolean(
    showPaymentModal && (
      String(paymentAmount) !== String(selectedOrder?.debtAmount ?? '') ||
      Boolean(paymentNote?.trim())
    )
  );
  const isPoDirty = Boolean(
    newPo.supplierId ||
    newPo.referenceCode?.trim() ||
    newPo.note?.trim() ||
    newPo.items?.some(it => it.name?.trim() || Number(it.price) > 0)
  );
  const isSupplierDirty = Boolean(
    supplierModal && supplierModal.mode !== 'delete' && (
      supplierModal.mode === 'create'
        ? (
            supplierForm.name?.trim() ||
            supplierForm.representative?.trim() ||
            supplierForm.phone?.trim() ||
            supplierForm.email?.trim() ||
            supplierForm.address?.trim() ||
            supplierForm.taxCode?.trim() ||
            supplierForm.bankName?.trim() ||
            supplierForm.bankAccount?.trim() ||
            supplierForm.note?.trim() ||
            (supplierForm.tagIds?.length || 0) > 0
          )
        : (
            supplierForm.name !== (supplierModal.item?.name || '') ||
            supplierForm.representative !== (supplierModal.item?.representative || '') ||
            supplierForm.phone !== (supplierModal.item?.phone || '') ||
            supplierForm.email !== (supplierModal.item?.email || '') ||
            supplierForm.address !== (supplierModal.item?.address || '') ||
            supplierForm.taxCode !== (supplierModal.item?.taxCode || '') ||
            supplierForm.bankName !== (supplierModal.item?.bankName || '') ||
            supplierForm.bankAccount !== (supplierModal.item?.bankAccount || '') ||
            supplierForm.paymentPolicy !== (supplierModal.item?.paymentPolicy || 'Trả theo đơn') ||
            supplierForm.note !== (supplierModal.item?.note || '') ||
            JSON.stringify([...(supplierForm.tagIds || [])].sort()) !== JSON.stringify([...(supplierModal.item?.tagIds || [])].sort())
          )
    )
  );
  const isTagDirty = Boolean(
    tagModal && tagModal.mode !== 'delete' && (
      tagModal.mode === 'create'
        ? (
            tagForm.name?.trim() ||
            tagForm.description?.trim() ||
            (tagForm.color && tagForm.color !== '#019788')
          )
        : (
            tagForm.name !== (tagModal.item?.name || '') ||
            tagForm.color !== (tagModal.item?.color || '#019788') ||
            tagForm.description !== (tagModal.item?.description || '')
          )
    )
  );

  // Escape key closes open modals (blocks dirty form modals to prevent data loss)
  useEffect(() => {
    const handleKeyDown = (e) => {
      if (e.key === 'Escape') {
        if (showPaymentModal) {
          if (!isPaymentDirty) {
            setShowPaymentModal(false);
            setPaymentError('');
          }
        } else if (showOcrModal) {
          if (!ocrLoading) handleCloseOcrModal();
        } else if (showAddModal) {
          if (!isPoDirty && !pendingPo.current) {
            setShowAddModal(false);
            setPoErrors({});
            setOcrBanner(false); setIsOcrDraft(false);
            setOcrWarnings([]);
          }
        } else if (supplierModal) {
          if (!isSupplierDirty) {
            setSupplierModal(null);
            setSupplierErrors({});
          }
        } else if (tagModal) {
          if (!isTagDirty) {
            setTagModal(null);
            setTagErrors({});
          }
        } else if (selectedOrder) {
          setSelectedOrder(null);
        }
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [showPaymentModal, showOcrModal, showAddModal, supplierModal, tagModal, selectedOrder, ocrLoading, handleCloseOcrModal, isPaymentDirty, isPoDirty, isSupplierDirty, isTagDirty]);

  // Helper to clear PO item error for a specific row and field
  const clearItemError = (idx, field) => {
    setPoErrors(prev => {
      if (!prev.items || !prev.items[idx] || !prev.items[idx][field]) return prev;
      const nextItems = [...prev.items];
      nextItems[idx] = { ...nextItems[idx], [field]: '' };
      return { ...prev, items: nextItems };
    });
  };

  // 1. Validator for PO Creation
  const validatePoForm = () => {
    const errs = {};
    const hasSupplier = newPo.supplierId === '__NEW__' || (newPo.supplierId && newPo.supplierId !== '') || (newPo.supplierName && newPo.supplierName.trim());
    if (!hasSupplier) {
      errs.supplierId = 'Vui lòng chọn nhà cung cấp.';
    }
    if (!newPo.date) {
      errs.date = 'Vui lòng chọn ngày lập hóa đơn.';
    }

    if (!isOcrDraft && (productLoading || productError || unitsLoading || unitsError)) errs.itemsGeneral = 'Vui lòng tải danh sách hàng hóa trước khi lưu.';
    const itemsErrs = [];
    let hasItemErr = false;
    if (!newPo.items || newPo.items.length === 0) {
      errs.itemsGeneral = 'Hóa đơn phải có ít nhất một mặt hàng.';
    } else {
      newPo.items.forEach((it, idx) => {
        const itemErr = {};
        if (isOcrDraft ? (!it.name?.trim() || it.name.trim().length > 200) : !productCategories.some(product => String(product.id) === String(it.inventoryItemId) && product.warehouseId)) {
          itemErr.name = isOcrDraft ? 'Vui lòng nhập tên hàng hóa từ chứng từ, tối đa 200 ký tự.' : 'Vui lòng chọn hàng hóa thuộc kho trong danh sách.';
          hasItemErr = true;
        }
        if (newPo.stockStatus === 'Đã nhập kho' && (isOcrDraft ? !warehouseReady[idx] : !it.warehouseId)) {
          itemErr.warehouseId = `${getSystemMessage('MSG02')} Vui lòng chọn kho nhận hàng hợp lệ.`;
          hasItemErr = true;
        }
        const qtyNum = Number(it.qty);
        if (it.qty === '' || it.qty === null || it.qty === undefined || !Number.isFinite(qtyNum) || qtyNum <= 0) {
          itemErr.qty = 'Số lượng phải lớn hơn 0.';
          hasItemErr = true;
        }
        if (isOcrDraft ? (!it.unit?.trim() || it.unit.trim().length > 50) : !units.some(unit => unit.name === it.unit)) {
          itemErr.unit = isOcrDraft ? 'Vui lòng nhập đơn vị tính từ chứng từ, tối đa 50 ký tự.' : 'Vui lòng chọn đơn vị tính trong danh sách.';
          hasItemErr = true;
        }
        const priceNum = Number(it.price);
        if (it.price === '' || it.price === null || it.price === undefined || !/^\d+$/.test(String(it.price)) || !Number.isSafeInteger(priceNum) || priceNum <= 0) {
          itemErr.price = 'Đơn giá phải là số nguyên lớn hơn 0.';
          hasItemErr = true;
        }
        itemsErrs[idx] = itemErr;
      });
      if (hasItemErr) {
        errs.items = itemsErrs;
      }
    }

    const subtotal = (newPo.items || []).reduce((sum, item) => sum + (Number(item.qty || 0) * Number(item.price || 0)), 0);
    const discount = Number(newPo.discountAmount || 0);
    const otherCost = Number(newPo.otherCost || 0);

    if (newPo.discountAmount !== '' && newPo.discountAmount !== null && newPo.discountAmount !== undefined) {
      if (!Number.isSafeInteger(discount) || discount < 0) {
        errs.discountAmount = 'Chiết khấu phải là số nguyên không âm.';
      } else if (discount > subtotal) {
        errs.discountAmount = `Chiết khấu không được vượt quá tiền hàng (${subtotal.toLocaleString('vi-VN')} đ).`;
      }
    }

    if (newPo.otherCost !== '' && newPo.otherCost !== null && newPo.otherCost !== undefined) {
      if (!Number.isSafeInteger(otherCost) || otherCost < 0) {
        errs.otherCost = 'Chi phí khác phải là số nguyên không âm.';
      }
    }

    const totalAmt = Math.max(0, subtotal - discount + otherCost);

    if (newPo.paymentStatus === 'Thanh toán một phần') {
      const paid = Number(newPo.paidAmount);
      if (newPo.paidAmount === '' || newPo.paidAmount === null || newPo.paidAmount === undefined || !Number.isSafeInteger(paid) || paid <= 0) {
        errs.paidAmount = 'Vui lòng nhập số tiền trả trước lớn hơn 0.';
      } else if (paid > totalAmt) {
        errs.paidAmount = `Số tiền trả trước không được vượt quá tổng tiền hóa đơn (${totalAmt.toLocaleString('vi-VN')} đ).`;
      }
    }

    if (newPo.referenceCode && (!/^[\p{L}\p{N}\s._/()-]+$/u.test(newPo.referenceCode) || newPo.referenceCode.length > 100))
      errs.referenceCode = 'Số chứng từ chỉ gồm chữ, số và ký tự . _ / ( ) -, tối đa 100 ký tự.';
    // eslint-disable-next-line no-control-regex
    if (newPo.note?.trim() && (!/\p{L}/u.test(newPo.note) || /[\u0000-\u0008\u000b\u000c\u000e-\u001f]/u.test(newPo.note) || newPo.note.length > 1000))
      errs.note = 'Ghi chú phải có nội dung chữ, tối đa 1000 ký tự.';
    return errs;
  };

  const validatePoField = (field, index) => {
    const errors = validatePoForm();
    setPoErrors(previous => {
      if (index !== undefined) {
        const items = [...(previous.items || [])];
        items[index] = { ...items[index], [field]: errors.items?.[index]?.[field] || '' };
        return { ...previous, items };
      }
      return { ...previous, [field]: errors[field] || '' };
    });
  };

  // 2. Validator for Supplier
  const validateSupplierForm = () => {
    const errs = {};
    const name = (supplierForm.name || '').trim();
    if (!name) {
      errs.name = 'Vui lòng nhập đơn vị cung cấp.';
    } else if (name.length < 2) {
      errs.name = 'Tên nhà cung cấp phải có ít nhất 2 ký tự.';
    } else if (name.length > 200) {
      errs.name = 'Tên nhà cung cấp không vượt quá 200 ký tự.';
    }

    const rep = (supplierForm.representative || '').trim();
    if (!rep) {
      errs.representative = 'Vui lòng nhập người đại diện.';
    } else if (rep.length < 2) {
      errs.representative = 'Người đại diện phải có ít nhất 2 ký tự.';
    } else if (rep.length > 100) {
      errs.representative = 'Tên người đại diện không vượt quá 100 ký tự.';
    }

    const rawPhone = (supplierForm.phone || '').trim();
    if (!rawPhone) {
      errs.phone = 'Vui lòng nhập số điện thoại.';
    } else {
      const cleanPhone = rawPhone.replace(/[\s.-]/g, '').replace(/^\+84/, '0');
      const phoneRegex = /^0[0-9]{9,10}$/;
      if (!phoneRegex.test(cleanPhone)) {
        errs.phone = 'Số điện thoại không hợp lệ (cần 10 hoặc 11 chữ số, ví dụ: 0912345678 hoặc 02838221133).';
      }
    }

    const effectiveTypeId = supplierForm.productTypeId || productTypes[0]?.id || 1;
    if (!effectiveTypeId) {
      errs.productTypeId = 'Vui lòng chọn nhóm nhà cung cấp.';
    }

    if (supplierForm.email && supplierForm.email.trim()) {
      const emailRegex = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
      if (!emailRegex.test(supplierForm.email.trim())) {
        errs.email = 'Địa chỉ email không đúng định dạng.';
      }
    }

    if (supplierForm.taxCode && supplierForm.taxCode.trim()) {
      const cleanTax = supplierForm.taxCode.replace(/[\s-]/g, '');
      if (!/^[0-9]{10}$|^[0-9]{13}$/.test(cleanTax)) {
        errs.taxCode = 'Mã số thuế phải gồm 10 hoặc 13 chữ số.';
      }
    }

    return errs;
  };

  // 3. Validator for Tag
  const validateTagForm = () => {
    const errs = {};
    const name = (tagForm.name || '').trim();
    if (!name) {
      errs.name = 'Vui lòng nhập tên thẻ phân loại.';
    } else if (name.length < 2) {
      errs.name = 'Tên thẻ Tag phải có ít nhất 2 ký tự.';
    } else if (name.length > 100) {
      errs.name = 'Tên thẻ không được vượt quá 100 ký tự.';
    } else {
      const isDup = tags.some(t =>
        t.name?.trim().toLowerCase() === name.toLowerCase() &&
        (tagModal?.mode !== 'edit' || t.id !== tagModal?.item?.id)
      );
      if (isDup) {
        errs.name = 'Tên thẻ Tag này đã tồn tại trong danh sách.';
      }
    }

    const color = (tagForm.color || '').trim();
    if (!color) {
      errs.color = 'Vui lòng chọn màu sắc nhận diện.';
    } else if (!/^#([0-9a-fA-F]{3}|[0-9a-fA-F]{6})$/.test(color)) {
      errs.color = 'Mã màu phải là mã HEX hợp lệ (ví dụ: #019788).';
    }

    return errs;
  };

  // 4. Validator for Payment
  const validatePaymentForm = () => {
    if (!paymentAmount || String(paymentAmount).trim() === '' || isNaN(Number(paymentAmount))) {
      return 'Vui lòng nhập số tiền thanh toán.';
    }
    const amt = Number(paymentAmount);
    if (amt <= 0) {
      return 'Số tiền thanh toán phải lớn hơn 0.';
    }
    const maxDebt = Number(selectedOrder?.debtAmount || 0);
    if (amt > maxDebt) {
      return `Số tiền thanh toán không được vượt quá số nợ còn lại (${maxDebt.toLocaleString('vi-VN')} đ).`;
    }
    return '';
  };

  // Handlers for PO
  const handleAddItemRow = () => {
    setNewPo(prev => ({
      ...prev,
      items: [...prev.items, { productCategoryId: '', name: '', qty: 1, unit: '', price: 0 }]
    }));
    setPoErrors(prev => {
      if (!prev.items) return prev;
      return { ...prev, items: [...prev.items, {}] };
    });
  };

  const handleRemoveItemRow = (idx) => {
    if (newPo.items.length <= 1) return;
    setNewPo(prev => ({
      ...prev,
      items: prev.items.filter((_, i) => i !== idx)
    }));
    setPoErrors(prev => {
      if (!prev.items) return prev;
      return { ...prev, items: prev.items.filter((_, i) => i !== idx) };
    });
  };

  const handleCreatePo = async (e) => {
    e.preventDefault();
    if (pendingPo.current) return;
    const errors = validatePoForm();
    if (Object.keys(errors).length > 0) {
      setPoErrors(errors);
      return;
    }
    setPoErrors({});
    pendingPo.current = true; setSavingPo(true);
    try {
      let attachmentUrl = null;
      if (attachedInvoiceFile && typeof fileService?.uploadFile === 'function') {
        try {
          const uploaded = await fileService.uploadFile(attachedInvoiceFile, 'purchases');
          if (typeof uploaded === 'string' && uploaded.trim()) {
            attachmentUrl = uploaded.trim();
          }
        } catch {
          // Do not block purchase creation if optional image upload fails offline
        }
      }

      const subtotal = newPo.items.reduce((sum, item) => sum + (Number(item.qty || 0) * Number(item.price || 0)), 0);
      const discount = Number(newPo.discountAmount || 0);
      const otherCost = Number(newPo.otherCost || 0);
      const totalAmt = Math.max(0, subtotal - discount + otherCost);
      const paid = newPo.paymentStatus === 'Thanh toán hoàn tất'
        ? totalAmt
        : newPo.paymentStatus === 'Thanh toán một phần'
          ? Math.min(totalAmt, Math.max(0, Number(newPo.paidAmount || 0)))
          : 0;

      const finalStatus = newPo.paymentStatus === 'Thanh toán hoàn tất'
        ? 'Thanh toán hoàn tất'
        : newPo.paymentStatus === 'Trả sau'
          ? 'Trả sau'
          : (paid >= totalAmt && totalAmt > 0)
            ? 'Thanh toán hoàn tất'
            : (paid > 0)
              ? 'Thanh toán một phần'
              : 'Trả sau';

      const isNewSup = newPo.supplierId === '__NEW__' || (!newPo.supplierId && newPo.supplierName);
      const payload = {
        supplierId: isNewSup ? null : Number(newPo.supplierId),
        supplierName: newPo.supplierName || (suppliers.find(s => String(s.id) === String(newPo.supplierId))?.name || ''),
        date: newPo.date,
        referenceCode: newPo.referenceCode,
        note: newPo.note,
        paymentStatus: finalStatus,
        paidAmount: paid,
        stockStatus: newPo.stockStatus,
        discountAmount: discount,
        otherCost: otherCost,
        tagIds: newPo.tagIds,
        ...(attachmentUrl ? { attachmentUrl } : {}),
        items: newPo.items.map(it => ({
          productCategoryId: !isOcrDraft && it.productCategoryId ? Number(it.productCategoryId) : null,
          warehouseId: it.warehouseId ? Number(it.warehouseId) : null,
          name: it.name,
          qty: Number(it.qty),
          unit: it.unit,
          price: Number(it.price)
        }))
      };

      const created = await createPurchase(payload);
      showToast('Đã lưu các thay đổi thành công.', 'success');
      setShowAddModal(false);
      setAttachedInvoiceFile(null);
      setPoErrors({});
      setOcrBanner(false); setIsOcrDraft(false);
      setOcrWarnings([]);
      setNewPo({
        supplierId: '',
        supplierName: '',
        supplierTaxCode: '',
        date: new Date().toISOString().split('T')[0],
        note: '',
        referenceCode: '',
        paymentStatus: 'Trả sau',
        paidAmount: '',
        stockStatus: 'Chưa nhập kho',
        discountAmount: 0,
        otherCost: 0,
        tagIds: [],
        items: [
          { productCategoryId: '', name: '', qty: 1, unit: '', price: 0 }
        ]
      });
      fetchData();
      if (created) setSelectedOrder(created);
    } catch (err) {
      setPoErrors({ server: err.response?.data?.message || 'Không thể lưu thay đổi. Vui lòng thử lại.' });
    } finally { pendingPo.current = false; setSavingPo(false); }
  };

  const handleImportStock = async (poId, items) => {
    try {
      const updated = await importStock(poId, items);
      showToast('Đã xác nhận nhập kho và cập nhật số dư tồn kho.', 'success');
      setSelectedOrder(updated);
      fetchData();
      return true;
    } catch (err) {
      showToast(err.response?.data?.message || 'Lỗi xác nhận nhập kho.', 'error');
      return false;
    }
  };

  const handlePayOrder = async (e) => {
    e.preventDefault();
    if (!selectedOrder) return;
    const error = validatePaymentForm();
    if (error) {
      setPaymentError(error);
      showToast(error, 'warning');
      return;
    }
    try {
      const payload = {
        amount: Number(paymentAmount),
        note: paymentNote
      };
      const updated = await payPurchase(selectedOrder.id, payload);
      showToast('Đã ghi nhận thanh toán thành công.', 'success');
      setShowPaymentModal(false);
      setPaymentAmount('');
      setPaymentNote('');
      setPaymentError('');
      setSelectedOrder(updated);
      fetchData();
    } catch (err) {
      showToast(err.response?.data?.message || 'Không thể thanh toán.', 'error');
    }
  };

  const handleCancelPo = async (poId) => {
    if (!window.confirm('Bạn có chắc chắn muốn hủy đơn nhập hàng này?')) return;
    try {
      await cancelPurchase(poId);
      showToast('Đã hủy đơn nhập hàng thành công.', 'success');
      setSelectedOrder(null);
      fetchData();
    } catch (err) {
      showToast(err.response?.data?.message || 'Bản ghi đã quyết toán không thể bị xóa. Vui lòng sử dụng điều chỉnh hoặc đính chính được cấp quyền.', 'error');
    }
  };

  const handleTriggerOcr = async (fileOrNull = null) => {
    try {
      setOcrLoading(true);
      let previewUrl = null;
      let previewName = '';
      let previewType = 'image/png';

      if (fileOrNull && (fileOrNull instanceof File || fileOrNull instanceof Blob)) {
        setAttachedInvoiceFile(fileOrNull);
        previewName = fileOrNull.name || 'chung_tu_goc.png';
        previewType = fileOrNull.type || 'image/png';
        if (typeof URL !== 'undefined' && typeof URL.createObjectURL === 'function') {
          try {
            previewUrl = URL.createObjectURL(fileOrNull);
          } catch {
            previewUrl = '/samples/hoa_don_mau_cp.png';
          }
        } else {
          previewUrl = '/samples/hoa_don_mau_cp.png';
        }
      } else {
        setAttachedInvoiceFile(null);
        previewUrl = '/samples/hoa_don_mau_cp.png';
        previewName = 'hoa_don_mau_cp.png';
        previewType = 'image/png';
      }

      setOcrPreviewUrl(prev => {
        if (typeof prev === 'string' && prev.startsWith('blob:') && typeof URL?.revokeObjectURL === 'function') {
          try { URL.revokeObjectURL(prev); } catch { /* ignore */ }
        }
        return previewUrl;
      });
      setOcrPreviewName(previewName);
      setOcrPreviewType(previewType);
      setOcrZoom(1);
      setOcrRotation(0);

      const data = await ocrPurchase(fileOrNull);
      const matchingSuppliers = data.supplierName ? suppliers.filter(s => s.name?.trim().toLowerCase() === data.supplierName.trim().toLowerCase()) : [];
      const matchedSup = data.supplierId
        ? suppliers.find(s => s.id === data.supplierId)
        : (matchingSuppliers.length === 1 ? matchingSuppliers[0] : null);

      const defaultTags = matchedSup?.tagIds ? [...matchedSup.tagIds] : [];
      const isNewSup = !matchedSup && !!data.supplierName;

      setNewPo(prev => ({
        ...prev,
        supplierId: matchedSup ? String(matchedSup.id) : (isNewSup ? '__NEW__' : ''),
        supplierName: matchedSup ? matchedSup.name : (data.supplierName || ''),
        supplierTaxCode: data.supplierTaxCode || '',
        date: data.invoiceDate || new Date().toISOString().split('T')[0],
        referenceCode: data.referenceCode || '',
        note: (data.note && !data.note.toLowerCase().includes('trích xuất')) ? data.note : '',
        discountAmount: data.discountAmount || 0,
        otherCost: data.otherCost || 0,
        paymentStatus: data.paymentStatus || (data.paidAmount > 0 ? (data.paidAmount >= (data.totalAmount || 0) ? 'Thanh toán hoàn tất' : 'Thanh toán một phần') : 'Trả sau'),
        paidAmount: (data.paidAmount !== undefined && data.paidAmount !== null && data.paidAmount > 0) ? String(data.paidAmount) : '',
        tagIds: defaultTags,
        items: data.items && data.items.length > 0 ? data.items.map(it => ({
          productCategoryId: '',
          name: it.name || '',
          qty: it.qty ?? '',
          unit: it.unit || '',
          price: it.price || 0
        })) : [{ productCategoryId: '', name: '', qty: '', unit: '', price: 0 }]
      }));

      setOcrWarnings(data.warnings || []);
      setOcrBanner(true); setIsOcrDraft(true);
      setShowOcrModal(false);
      setShowAddModal(true);
      showToast('Dữ liệu trích xuất từ OCR chỉ là bản nháp. Vui lòng kiểm tra và xác nhận mọi trường trước khi lưu bản ghi chính thức.', 'info');
    } catch (err) {
      let errMsg = 'Lỗi bóc tách hóa đơn. Vui lòng thử lại.';
      if (err.code === 'ECONNABORTED' || err.message?.includes('timeout')) {
        errMsg = 'Quá thời gian kết nối AI Vision (quá 90s). Vui lòng thử lại hoặc dùng ảnh nhỏ hơn.';
      } else if (err.response?.data?.message) {
        errMsg = err.response.data.message;
      } else if (err.message) {
        errMsg = err.message;
      }
      showToast(errMsg, 'error');
    } finally {
      setOcrLoading(false);
    }
  };

  // In chứng từ Phiếu nhập kho chuẩn A4 (Mẫu 01-VT)
  const handlePrintVoucher = () => {
    if (orderViewTab === 'info') { purchaseInvoiceRef.current?.print(); return; }
    document.body.classList.add('farmshift-printing');
    const cleanup = () => {
      document.body.classList.remove('farmshift-printing');
      window.removeEventListener('afterprint', cleanup);
    };
    window.addEventListener('afterprint', cleanup);

    setTimeout(() => {
      window.print();
      setTimeout(cleanup, 2500);
    }, 60);
  };

  const safeExternalUrl = (raw) => {
    if (typeof raw !== 'string') return '#';
    const trimmed = raw.trim();
    return (trimmed.startsWith('/') && !trimmed.startsWith('//'))
      || trimmed.startsWith('https://')
      || trimmed.startsWith('http://')
      ? trimmed
      : '#';
  };

  const escapeCsvCell = (value) => {
    const str = String(value ?? '');
    const formulaSafe = /^[=+\-@\t\r]/.test(str) ? `'${str}` : str;
    return `"${formulaSafe.replace(/"/g, '""')}"`;
  };

  // Export to Excel / CSV
  const handleExportExcel = () => {
    if (!purchases.length) {
      showToast('Không có dữ liệu hóa đơn nhập để xuất.', 'warning');
      return;
    }
    const headers = ['Mã đơn', 'Ngày nhập', 'Nhà cung cấp', 'Tổng tiền (VND)', 'Đã thanh toán (VND)', 'Công nợ (VND)', 'Thanh toán', 'Kho hàng', 'Ghi chú'];
    const rows = purchases.map(p => [
      escapeCsvCell(p.code),
      escapeCsvCell(p.date),
      escapeCsvCell(p.supplier),
      p.totalAmount,
      p.paidAmount,
      p.debtAmount,
      escapeCsvCell(p.paymentStatus),
      escapeCsvCell(p.stockStatus),
      escapeCsvCell(p.note || '')
    ]);
    const csvContent = '\uFEFF' + [headers.join(','), ...rows.map(r => r.join(','))].join('\n');
    const blob = new Blob([csvContent], { type: 'text/csv;charset=utf-8;' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.setAttribute('href', url);
    link.setAttribute('download', `Hoa_don_nhap_hang_${new Date().toISOString().split('T')[0]}.csv`);
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    setTimeout(() => URL.revokeObjectURL(url), 1000);
    showToast('Xuất báo cáo thành công.', 'success');
  };

  // Tag CRUD Handlers
  const handleSaveTag = async (e) => {
    e.preventDefault();
    if (tagModal.mode !== 'delete') {
      const errors = validateTagForm();
      if (Object.keys(errors).length > 0) {
        setTagErrors(errors);
        showToast('Vui lòng kiểm tra lại thông tin thẻ Tag.', 'warning');
        return;
      }
    }
    try {
      if (tagModal.mode === 'create') {
        await createPurchaseTag(tagForm);
        showToast('Đã thêm thẻ phân loại thành công.', 'success');
      } else if (tagModal.mode === 'edit') {
        await updatePurchaseTag(tagModal.item.id, tagForm);
        showToast('Đã cập nhật thẻ phân loại.', 'success');
      } else if (tagModal.mode === 'delete') {
        await deletePurchaseTag(tagModal.item.id);
        showToast('Đã xóa thẻ phân loại.', 'success');
      }
      setTagModal(null);
      setTagErrors({});
      fetchData();
    } catch (err) {
      showToast(err.response?.data?.message || 'Lỗi thao tác thẻ phân loại.', 'error');
    }
  };

  // Open quick supplier modal directly from PO modal
  const handleOpenQuickSupplier = (initialName = '', initialTaxCode = '') => {
    const targetName = initialName || newPo.supplierName || '';
    const targetTax = initialTaxCode || newPo.supplierTaxCode || '';
    setSupplierForm({
      name: targetName,
      representative: 'Đại diện công ty',
      phone: '0988111222',
      productTypeId: productTypes[0]?.id || 1,
      email: '',
      address: '',
      taxCode: targetTax,
      bankName: '',
      bankAccount: '',
      paymentPolicy: 'Trả theo đơn',
      note: targetName ? `Thêm nhanh từ hóa đơn chứng từ ${newPo.referenceCode || ''}` : '',
      tagIds: []
    });
    setSupplierErrors({});
    setSupplierModal({ mode: 'create', returnToPo: true });
  };

  // Supplier CRUD Handlers
  const handleSaveSupplier = async (e) => {
    e.preventDefault();
    if (supplierModal.mode !== 'delete') {
      const errors = validateSupplierForm();
      if (Object.keys(errors).length > 0) {
        setSupplierErrors(errors);
        showToast('Vui lòng kiểm tra lại thông tin nhà cung cấp.', 'warning');
        return;
      }
    }
    try {
      const selectedTypeId = Number(supplierForm.productTypeId || productTypes[0]?.id || 1);
      const payload = {
        ...supplierForm,
        productTypeId: selectedTypeId
      };
      if (supplierModal.mode === 'create') {
        const created = await createSupplier(payload);
        showToast('Đã thêm nhà cung cấp thành công.', 'success');
        if (supplierModal.returnToPo && created) {
          setSuppliers(prev => {
            const exists = prev.some(s => s.id === created.id);
            return exists ? prev : [created, ...prev];
          });
          setNewPo(prev => ({
            ...prev,
            supplierId: String(created.id),
            supplierName: created.name,
            tagIds: created.tagIds && created.tagIds.length ? [...created.tagIds] : prev.tagIds
          }));
          if (poErrors.supplierId) {
            setPoErrors(prev => ({ ...prev, supplierId: '' }));
          }
        }
      } else if (supplierModal.mode === 'edit') {
        await updateSupplier(supplierModal.item.id, payload);
        showToast('Đã cập nhật nhà cung cấp.', 'success');
      } else if (supplierModal.mode === 'delete') {
        await deleteSupplier(supplierModal.item.id);
        showToast('Đã xóa nhà cung cấp.', 'success');
      }
      setSupplierModal(null);
      setSupplierErrors({});
      fetchData();
    } catch (err) {
      showToast(err.response?.data?.message || 'Lỗi thao tác nhà cung cấp.', 'error');
    }
  };

  return (
    <FarmShiftLayout
      pageTitle="Hóa đơn nhập hàng"
      breadcrumbTitle={{ orders: 'Hóa đơn nhập hàng', suppliers: 'Nhà cung cấp', debts: 'Công nợ', tags: 'Thẻ tag' }[activeTab]}
      breadcrumbs={[{ label: 'Hóa đơn nhập hàng' }]}
      actions={
        <div className={styles.headerActions}>
          <button
            className="farmshift-btn farmshift-btn-secondary"
            style={{ color: 'var(--color-primary)' }}
            onClick={() => setShowOcrModal(true)}
          >
            <ScanText size={16} /> Bóc tách hóa đơn
          </button>
          <button
            className="farmshift-btn farmshift-btn-excel"
            onClick={handleExportExcel}
          >
            <FileSpreadsheet size={15} /> Xuất Excel
          </button>
          {isOwnerOrAccountant && (
            <button
              className={`farmshift-btn farmshift-btn-mint ${styles.primaryActionBtn}`}
              onClick={() => {
                setOcrBanner(false); setIsOcrDraft(false);
                setOcrPreviewUrl(null);
                setOcrPreviewName('');
                setAttachedInvoiceFile(null);
                setShowAddModal(true);
              }}
            >
              <Plus size={16} /> Tạo đơn nhập hàng
            </button>
          )}
        </div>
      }
    >
      {/* ── Tabs Navigation ──────────────────────────────── */}
      <div className="farmshift-tabs">
        <button
          className={`farmshift-tab-btn ${activeTab === 'orders' ? 'active' : ''}`}
          onClick={() => setActiveTab('orders')}
        >
          Hóa đơn nhập hàng
        </button>
        <button
          className={`farmshift-tab-btn ${activeTab === 'suppliers' ? 'active' : ''}`}
          onClick={() => setActiveTab('suppliers')}
        >
          Nhà cung cấp
        </button>
        <button
          className={`farmshift-tab-btn ${activeTab === 'debts' ? 'active' : ''}`}
          onClick={() => setActiveTab('debts')}
        >
          Công nợ
        </button>
        <button
          className={`farmshift-tab-btn ${activeTab === 'tags' ? 'active' : ''}`}
          onClick={() => setActiveTab('tags')}
        >
          Thẻ tag
        </button>
      </div>

      {/* ── Tab 1: Danh sách hóa đơn nhập hàng ──────────── */}
      {activeTab === 'orders' && (
        <>
          {/* Quick Metrics Cards (Đối chiếu chuẩn FarmShift_MienBinh_Full.html) */}
          <div className={styles.metricsGrid}>
            <div className={`farmshift-card ${styles.metricCard}`}>
              <div className={styles.metricLabel}>Tổng giá trị nhập</div>
              <strong className={styles.metricValue}>
                {purchases.reduce((sum, p) => sum + Number(p.totalAmount || 0), 0).toLocaleString('vi-VN')} đ
              </strong>
            </div>
            <div className={`farmshift-card ${styles.metricCard}`}>
              <div className={styles.metricLabel}>Tiền đã trả</div>
              <strong className={styles.metricValue}>
                {purchases.reduce((sum, p) => sum + Number(p.paidAmount || 0), 0).toLocaleString('vi-VN')} đ
              </strong>
            </div>
            <div className={`farmshift-card ${styles.metricCard}`}>
              <div className={styles.metricLabel}>Tiền chưa trả (Công nợ)</div>
              <strong className={styles.metricValue}>
                {purchases.reduce((sum, p) => sum + Number(p.debtAmount || 0), 0).toLocaleString('vi-VN')} đ
              </strong>
            </div>
            <div className={`farmshift-card ${styles.metricCard}`}>
              <div className={styles.metricLabel}>Tổng số hóa đơn</div>
              <strong className={styles.metricValue}>
                {purchases.length} hóa đơn
              </strong>
            </div>
          </div>

          <div className={`farmshift-toolbar ${styles.ordersToolbar}`}>
            <div className={`farmshift-search-box ${styles.ordersSearchBox}`}>
              <Search size={16} color="var(--color-muted)" />
              <input
                type="text"
                placeholder="Tìm kiếm"
                value={searchTerm}
                onChange={(e) => setSearchTerm(e.target.value)}
              />
            </div>

            <div className={`farmshift-filter-group ${styles.ordersFilterGroup}`}>
              <MobileFilterSheet
                title="Lọc hóa đơn nhập hàng"
                activeCount={(filterPayment !== 'ALL' ? 1 : 0) + (filterStock !== 'ALL' ? 1 : 0) + (filterTag !== 'ALL' ? 1 : 0)}
                onReset={() => { setFilterPayment('ALL'); setFilterStock('ALL'); setFilterTag('ALL'); }}
              >
                <select
                  className="farmshift-select"
                  value={filterPayment}
                  onChange={(e) => setFilterPayment(e.target.value)}
                >
                  <option value="ALL">Tất cả thanh toán</option>
                  <option value="hoàn tất">Đã thanh toán hoàn tất</option>
                  <option value="Trả sau">Trả sau / Công nợ</option>
                  <option value="phần">Thanh toán một phần</option>
                </select>

                <select
                  className="farmshift-select"
                  value={filterStock}
                  onChange={(e) => setFilterStock(e.target.value)}
                >
                  <option value="ALL">Tất cả kho hàng</option>
                  <option value="Đã nhập kho">Đã nhập kho</option>
                  <option value="Chưa nhập kho">Chưa nhập kho</option>
                  <option value="Đã nhập chuồng">Đã nhập chuồng (con giống)</option>
                </select>

                <select
                  className="farmshift-select"
                  value={filterTag}
                  onChange={(e) => setFilterTag(e.target.value)}
                >
                  <option value="ALL">Tất cả thẻ tag ({tags.length})</option>
                  {tags.map(t => (
                    <option key={t.id} value={t.name}>{t.name}</option>
                  ))}
                </select>
              </MobileFilterSheet>
            </div>
          </div>

          <div className="farmshift-card">
            {isMobile ? (() => {
              const filteredPurchases = purchases.filter(p => (filterStock === 'ALL' || p.stockStatus === filterStock) && (filterTag === 'ALL' || (p.tags && p.tags.includes(filterTag))));
              const orderPages = Math.max(1, Math.ceil(filteredPurchases.length / orderPageSize));
              const safeOrderPage = Math.min(Math.max(1, orderPage), orderPages);
              const pagedPurchases = filteredPurchases.slice((safeOrderPage - 1) * orderPageSize, safeOrderPage * orderPageSize);
              const totalFilteredVal = filteredPurchases.reduce((acc, item) => acc + Number(item.totalAmount || 0), 0);
              const hasActiveOrderFilter = Boolean(
                searchTerm.trim() || filterPayment !== 'ALL' || filterStock !== 'ALL' || filterTag !== 'ALL'
              );
              return (
                <div style={{ padding: '12px' }}>
                  <ResponsiveDataTable
                    data={pagedPurchases}
                    rowKey={p => p.id}
                    mode="card-on-mobile"
                    loading={loading}
                    emptyState="Không tìm thấy hóa đơn nhập hàng nào phù hợp."
                    summaryItems={!loading && hasActiveOrderFilter ? [
                      { label: 'Số hóa đơn', value: `${filteredPurchases.length}` },
                      { label: 'Tổng giá trị', value: `${Math.round(totalFilteredVal).toLocaleString('vi-VN')} đ`, tone: 'teal' },
                    ] : []}
                    pagination={orderPages > 1 ? {
                      page: safeOrderPage,
                      totalPages: orderPages,
                      totalItems: filteredPurchases.length,
                      onPageChange: setOrderPage,
                    } : null}
                    renderMobileCard={p => (
                      <div style={{ background: '#fff', border: '1px solid #e3ebe8', borderRadius: 14, padding: 14, display: 'flex', flexDirection: 'column', gap: 10 }}>
                        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 8 }}>
                          <button type="button" className={styles.invoiceCode} onClick={() => setSelectedOrder(p)} aria-label={`Xem hóa đơn ${p.code}`}>
                            {p.code}
                          </button>
                          <span style={{ fontSize: 12.5, fontWeight: 600, padding: '3px 8px', borderRadius: 999, background: '#eef7f5', color: '#00695c' }}>
                            {p.paymentStatus}
                          </span>
                        </div>
                        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(2, minmax(0, 1fr))', gap: 8, padding: 10, background: '#f8fafc', borderRadius: 10 }}>
                          <div>
                            <div style={{ fontSize: 11.5, color: '#64748b' }}>Nhà cung cấp</div>
                            <strong style={{ fontSize: 13.5, color: '#181d26' }}>{p.supplier}</strong>
                          </div>
                          <div>
                            <div style={{ fontSize: 11.5, color: '#64748b' }}>Tổng tiền</div>
                            <strong style={{ fontSize: 13.5, color: '#181d26' }}>{Math.round(Number(p.totalAmount || 0)).toLocaleString('vi-VN')} đ</strong>
                          </div>
                          <div>
                            <div style={{ fontSize: 11.5, color: '#64748b' }}>Kho hàng</div>
                            <strong style={{ fontSize: 13, color: '#334155' }}>{p.stockStatus}</strong>
                          </div>
                          <div>
                            <div style={{ fontSize: 11.5, color: '#64748b' }}>Ngày nhập</div>
                            <strong style={{ fontSize: 13, color: '#334155' }}>{p.stockStatus === 'Đã nhập kho' && p.importedDate ? p.importedDate.split('-').reverse().join('/') : '—'}</strong>
                          </div>
                        </div>
                        {p.note && <div style={{ fontSize: 13, color: '#64748b' }}>{p.note}</div>}
                        <div style={{ display: 'flex', justifyContent: 'flex-end', borderTop: '1px solid #eef2f4', paddingTop: 8 }}>
                          <PurchaseRowActions invoice={p} canEdit={isOwnerOrAccountant} suppliers={suppliers} tags={tags} onView={setSelectedOrder} onReload={fetchData} />
                        </div>
                      </div>
                    )}
                  />
                </div>
              );
            })() : (
            <div className="farmshift-table-container" style={{ border: 'none' }}>
              <table className="farmshift-table">
                <thead>
                  <tr>
                    <th>Mã hóa đơn</th>
                    <th>Nhà cung cấp</th>
                    <th>Thanh toán</th>
                    <th>Kho hàng</th>
                    <th>Tổng tiền</th>
                    <th>Ghi chú</th>
                    <th>Ngày nhập hàng</th>
                    <th aria-label="Thao tác"></th>
                  </tr>
                </thead>
                <tbody>
                  {(() => {
                    const filteredPurchases = purchases.filter(p => (filterStock === 'ALL' || p.stockStatus === filterStock) && (filterTag === 'ALL' || (p.tags && p.tags.includes(filterTag))));
                    const orderPages = Math.max(1, Math.ceil(filteredPurchases.length / orderPageSize));
                    const safeOrderPage = Math.min(Math.max(1, orderPage), orderPages);
                    const pagedPurchases = filteredPurchases.slice((safeOrderPage - 1) * orderPageSize, safeOrderPage * orderPageSize);

                    if (loading) {
                      return (
                        <tr>
                          <td colSpan={8} style={{ textAlign: 'center', padding: '30px', color: 'var(--color-muted)' }}>
                            Đang tải danh sách hóa đơn...
                          </td>
                        </tr>
                      );
                    }
                    if (filteredPurchases.length === 0) {
                      return (
                        <tr>
                          <td colSpan={8} style={{ textAlign: 'center', padding: '30px', color: 'var(--color-muted)' }}>
                            Không tìm thấy hóa đơn nhập hàng nào phù hợp.
                          </td>
                        </tr>
                      );
                    }
                    return pagedPurchases.map(p => (
                        <tr key={p.id}>
                          <td>
                            <button type="button" className={styles.invoiceCode} onClick={() => setSelectedOrder(p)} aria-label={`Xem hóa đơn ${p.code}`}>
                              {p.code}
                            </button>
                          </td>
                          <td>
                            <strong>{p.supplier}</strong>
                          </td>
                          <td>{p.paymentStatus}</td>
                          <td>{p.stockStatus}</td>
                          <td>
                            <strong style={{ fontSize: '14.5px', color: 'var(--color-ink)' }}>
                              {Math.round(Number(p.totalAmount || 0)).toLocaleString('vi-VN')} đ
                            </strong>
                          </td>
                          <td style={{ color: 'var(--color-muted)', fontSize: '13px', maxWidth: '220px', whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }}>
                            {p.note || '—'}
                          </td>
                          <td>{p.stockStatus === 'Đã nhập kho' && p.importedDate ? p.importedDate.split('-').reverse().join('/') : '—'}</td>
                          <td><PurchaseRowActions invoice={p} canEdit={isOwnerOrAccountant} suppliers={suppliers} tags={tags} onView={setSelectedOrder} onReload={fetchData} /></td>
                        </tr>
                      ));
                  })()}
                </tbody>
              </table>
            </div>
            )}
            {!isMobile && (() => {
              const filteredPurchases = purchases.filter(p => (filterStock === 'ALL' || p.stockStatus === filterStock) && (filterTag === 'ALL' || (p.tags && p.tags.includes(filterTag))));
              if (loading || filteredPurchases.length <= 10) return null;
              const orderPages = Math.max(1, Math.ceil(filteredPurchases.length / orderPageSize));
              const safeOrderPage = Math.min(Math.max(1, orderPage), orderPages);
              const fromIdx = (safeOrderPage - 1) * orderPageSize + 1;
              const toIdx = Math.min(filteredPurchases.length, safeOrderPage * orderPageSize);
              return (
                <div className={styles.pagination}>
                  <span>Hiển thị <strong>{fromIdx}–{toIdx}</strong> / <strong>{filteredPurchases.length}</strong> hóa đơn</span>
                  <div className={styles.paginationControls}>
                    <select
                      className="farmshift-select"
                      style={{ padding: '4px 8px', fontSize: '13px' }}
                      aria-label="Số hóa đơn mỗi trang"
                      value={orderPageSize}
                      onChange={(e) => { setOrderPageSize(Number(e.target.value)); setOrderPage(1); }}
                    >
                      {[15, 30, 50].map(opt => <option key={opt} value={opt}>{opt} / trang</option>)}
                    </select>
                    <button type="button" className="farmshift-btn farmshift-btn-secondary" style={{ padding: '5px 10px', fontSize: '13px' }} disabled={safeOrderPage <= 1} onClick={() => setOrderPage(safeOrderPage - 1)}>Trước</button>
                    <span>Trang <strong>{safeOrderPage}</strong> / {orderPages}</span>
                    <button type="button" className="farmshift-btn farmshift-btn-secondary" style={{ padding: '5px 10px', fontSize: '13px' }} disabled={safeOrderPage >= orderPages} onClick={() => setOrderPage(safeOrderPage + 1)}>Sau</button>
                  </div>
                </div>
              );
            })()}
          </div>
        </>
      )}

      {/* ── Tab 2: Danh sách Nhà cung cấp ─────────────────── */}
      {activeTab === 'suppliers' && (
        <div className="farmshift-card">
          <div className="farmshift-card-header" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <h3 className="farmshift-card-title">Danh sách Nhà cung cấp vật tư & con giống</h3>
            {isOwnerOrAccountant && (
              <button
                className="farmshift-btn farmshift-btn-mint"
                onClick={() => {
                  setSupplierForm({
                    name: '', representative: '', phone: '',
                    productTypeId: productTypes[0]?.id ? String(productTypes[0].id) : '1',
                    email: '', address: '', taxCode: '', bankName: '', bankAccount: '',
                    paymentPolicy: 'Trả theo đơn', note: '', tagIds: []
                  });
                  setSupplierModal({ mode: 'create' });
                }}
              >
                <Plus size={15} /> Thêm nhà cung cấp
              </button>
            )}
          </div>
          <div className="farmshift-table-container" style={{ border: 'none' }}>
            <table className="farmshift-table">
              <thead>
                <tr>
                  <th>Tên nhà cung cấp</th>
                  <th>Số điện thoại</th>
                  <th>Địa chỉ</th>
                  <th>Tổng nhập lũy kế</th>
                  <th>Công nợ hiện tại</th>
                  <th>Ghi chú</th>
                  <th style={{ textAlign: 'center' }}>Thao tác</th>
                </tr>
              </thead>
              <tbody>
                {suppliers.length === 0 ? (
                  <tr>
                    <td colSpan={7} style={{ textAlign: 'center', padding: '30px', color: 'var(--color-muted)' }}>
                      Chưa có nhà cung cấp nào.
                    </td>
                  </tr>
                ) : (
                  suppliers.map(sup => (
                    <tr key={sup.id}>
                      <td>
                        <strong style={{ color: 'var(--color-ink)' }}>{sup.name}</strong>
                        {sup.productTypeName && (
                          <div style={{ fontSize: '11px', color: 'var(--color-muted)', marginTop: '2px' }}>
                            {sup.productTypeName}
                          </div>
                        )}
                        {sup.tagNames && sup.tagNames.length > 0 && (
                          <div style={{ display: 'flex', gap: '4px', marginTop: '4px', flexWrap: 'wrap' }}>
                            {sup.tagNames.map((t, idx) => (
                              <span key={idx} style={{ fontSize: '11px', padding: '1px 6px', borderRadius: '12px', backgroundColor: '#e1ebff', color: '#387be8', fontWeight: 500 }}>
                                {t}
                              </span>
                            ))}
                          </div>
                        )}
                      </td>
                      <td>{sup.phone}</td>
                      <td>{sup.address || '—'}</td>
                      <td><strong>{Number(sup.totalPurchased || 0).toLocaleString('vi-VN')} đ</strong></td>
                      <td>
                        <span>
                          {Number(sup.debt || 0) > 0 ? `Nợ: ${Number(sup.debt).toLocaleString('vi-VN')} đ` : 'Hết nợ'}
                        </span>
                      </td>
                      <td style={{ color: 'var(--color-muted)' }}>{sup.note || '—'}</td>
                      <td style={{ textAlign: 'center' }}>
                        <div style={{ display: 'flex', gap: '6px', justifyContent: 'center' }}>
                          <button
                            className="farmshift-btn farmshift-btn-secondary"
                            style={{ padding: '4px 8px' }}
                            title="Xem chi tiết & Công nợ"
                            aria-label={`Xem chi tiết ${sup.name}`}
                            onClick={() => openSupplierDetailModal(sup)}
                          >
                            <Eye size={13} />
                          </button>
                          {isOwnerOrAccountant && (
                            <>
                              <button
                                className="farmshift-btn farmshift-btn-secondary"
                                style={{ padding: '4px 8px' }}
                                title="Sửa"
                                onClick={() => {
                                  setSupplierForm({
                                    name: sup.name,
                                    representative: sup.representative || '',
                                    phone: sup.phone,
                                    productTypeId: sup.productTypeId ? String(sup.productTypeId) : (productTypes[0]?.id ? String(productTypes[0].id) : '1'),
                                    email: sup.email || '',
                                    address: sup.address || '',
                                    taxCode: sup.taxCode || '',
                                    bankName: sup.bankName || '',
                                    bankAccount: sup.bankAccount || '',
                                    paymentPolicy: sup.paymentPolicy || 'Trả theo đơn',
                                    note: sup.note || '',
                                    tagIds: sup.tagIds || []
                                  });
                                  setSupplierErrors({});
                                  setSupplierModal({ mode: 'edit', item: sup });
                                }}
                              >
                                <Pencil size={13} />
                              </button>
                              <button
                                className="farmshift-btn farmshift-btn-secondary"
                                style={{ padding: '4px 8px', color: 'var(--color-danger)' }}
                                title="Xóa"
                                onClick={() => setSupplierModal({ mode: 'delete', item: sup })}
                              >
                                <Trash2 size={13} />
                              </button>
                            </>
                          )}
                        </div>
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {/* ── Tab: Tổng hợp Công nợ (FIN-17) ──────────────────── */}
      {activeTab === 'debts' && (() => {
        const computedPayables = Array.isArray(debtSummary?.supplierPayables)
          ? debtSummary.supplierPayables
          : suppliers.map(s => ({
              supplierId: s.id,
              supplierName: s.name,
              productTypeName: s.productTypeName,
              phone: s.phone,
              paymentPolicy: s.paymentPolicy || 'Trả theo đơn',
              totalPurchased: Number(s.totalPurchased || 0),
              totalPaid: Math.max(0, Number(s.totalPurchased || 0) - Number(s.debt || 0)),
              remainingDebt: Number(s.debt || 0),
              openInvoiceCount: purchases.filter(p => (p.supplierId === s.id || p.supplier === s.name) && Number(p.debtAmount || 0) > 0).length
            })).filter(r => r.remainingDebt > 0 || r.totalPurchased > 0);
        const computedReceivables = Array.isArray(debtSummary?.customerReceivables) ? debtSummary.customerReceivables : [];
        const totalPayable = debtSummary?.totalSupplierPayable ?? computedPayables.reduce((s, r) => s + Number(r.remainingDebt || 0), 0);
        const totalReceivable = Number(debtSummary?.totalCustomerReceivable ?? computedReceivables.reduce((s, r) => s + Number(r.remainingDebt || 0), 0));
        const netDebt = Number(debtSummary?.netDebtPosition ?? (totalReceivable - totalPayable));

        return (
          <div style={{ display: 'flex', flexDirection: 'column', gap: '18px' }}>
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: '14px' }}>
              <div className="farmshift-card" style={{ padding: '16px 18px', margin: 0 }}>
                <div style={{ fontSize: '12.5px', color: 'var(--color-muted)' }}>TỔNG NỢ PHẢI TRẢ NHÀ CUNG CẤP</div>
                <strong style={{ fontSize: '20px', color: '#c63030', display: 'block', marginTop: '6px' }}>
                  {Number(totalPayable).toLocaleString('vi-VN')} đ
                </strong>
                <div style={{ fontSize: '12px', color: 'var(--color-muted)', marginTop: '4px' }}>
                  {debtSummary?.unpaidSupplierCount ?? computedPayables.filter(r => Number(r.remainingDebt || 0) > 0).length} nhà cung cấp còn dư nợ
                </div>
              </div>
              <div className="farmshift-card" style={{ padding: '16px 18px', margin: 0 }}>
                <div style={{ fontSize: '12.5px', color: 'var(--color-muted)' }}>TỔNG NỢ PHẢI THU KHÁCH HÀNG</div>
                <strong style={{ fontSize: '20px', color: '#0b7a5c', display: 'block', marginTop: '6px' }}>
                  {Number(totalReceivable).toLocaleString('vi-VN')} đ
                </strong>
                <div style={{ fontSize: '12px', color: 'var(--color-muted)', marginTop: '4px' }}>
                  {debtSummary?.unpaidCustomerCount ?? computedReceivables.filter(r => Number(r.remainingDebt || 0) > 0).length} khách hàng chưa tất toán
                </div>
              </div>
              <div className="farmshift-card" style={{ padding: '16px 18px', margin: 0 }}>
                <div style={{ fontSize: '12.5px', color: 'var(--color-muted)' }}>CHÊNH LỆCH CÔNG NỢ RÒNG</div>
                <strong style={{ fontSize: '20px', color: netDebt >= 0 ? '#0b7a5c' : '#c63030', display: 'block', marginTop: '6px' }}>
                  {netDebt >= 0 ? '+' : ''}{Number(netDebt).toLocaleString('vi-VN')} đ
                </strong>
                <div style={{ fontSize: '12px', color: 'var(--color-muted)', marginTop: '4px' }}>
                  Phải thu khách hàng trừ phải trả NCC
                </div>
              </div>
            </div>

            <div className="farmshift-card" style={{ margin: 0 }}>
              <div className="farmshift-card-header" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <h3 className="farmshift-card-title">Công nợ phải trả nhà cung cấp</h3>
                {debtLoading && <span style={{ fontSize: '12.5px', color: 'var(--color-muted)' }}>Đang đồng bộ...</span>}
              </div>
              <div className="farmshift-table-container" style={{ border: 'none' }}>
                <table className="farmshift-table">
                  <thead>
                    <tr>
                      <th>Nhà cung cấp</th>
                      <th>Số điện thoại</th>
                      <th>Chính sách TT</th>
                      <th>Tổng mua lũy kế</th>
                      <th>Đã thanh toán</th>
                      <th>Nợ còn lại</th>
                      <th>Đơn chưa tất toán</th>
                      <th style={{ textAlign: 'center' }}>Sổ nợ</th>
                    </tr>
                  </thead>
                  <tbody>
                    {!computedPayables.length ? (
                      <tr><td colSpan={8} style={{ textAlign: 'center', padding: '24px', color: 'var(--color-muted)' }}>Chưa phát sinh công nợ nhà cung cấp.</td></tr>
                    ) : computedPayables.map(row => (
                      <tr key={row.supplierId || row.supplierName}>
                        <td>
                          <strong>{row.supplierName}</strong>
                          {row.productTypeName && <div style={{ fontSize: '11.5px', color: 'var(--color-muted)' }}>{row.productTypeName}</div>}
                        </td>
                        <td>{row.phone || '—'}</td>
                        <td>{row.paymentPolicy || 'Trả theo đơn'}</td>
                        <td>{Number(row.totalPurchased || 0).toLocaleString('vi-VN')} đ</td>
                        <td style={{ color: '#0b7a5c' }}>{Number(row.totalPaid || 0).toLocaleString('vi-VN')} đ</td>
                        <td>
                          <strong style={{ color: Number(row.remainingDebt || 0) > 0 ? '#c63030' : '#0b7a5c' }}>
                            {Number(row.remainingDebt || 0).toLocaleString('vi-VN')} đ
                          </strong>
                        </td>
                        <td>{row.openInvoiceCount || 0} đơn</td>
                        <td style={{ textAlign: 'center' }}>
                          <button
                            type="button"
                            className="farmshift-btn farmshift-btn-secondary"
                            style={{ padding: '4px 10px', fontSize: '12.5px' }}
                            onClick={() => {
                              const sup = suppliers.find(s => String(s.id) === String(row.supplierId)) || {
                                id: row.supplierId,
                                name: row.supplierName,
                                phone: row.phone,
                                productTypeName: row.productTypeName,
                                totalPurchased: row.totalPurchased,
                                debt: row.remainingDebt
                              };
                              openSupplierDetailModal(sup);
                            }}
                          >
                            <Eye size={13} /> Xem sổ nợ
                          </button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>

            <div className="farmshift-card" style={{ margin: 0 }}>
              <div className="farmshift-card-header">
                <h3 className="farmshift-card-title">Công nợ phải thu khách hàng</h3>
              </div>
              <div className="farmshift-table-container" style={{ border: 'none' }}>
                <table className="farmshift-table">
                  <thead>
                    <tr>
                      <th>Khách hàng</th>
                      <th>Số điện thoại</th>
                      <th>Tổng giá trị đơn</th>
                      <th>Đã thu</th>
                      <th>Còn phải thu</th>
                      <th>Đơn còn nợ</th>
                    </tr>
                  </thead>
                  <tbody>
                    {!computedReceivables.length ? (
                      <tr><td colSpan={6} style={{ textAlign: 'center', padding: '24px', color: 'var(--color-muted)' }}>Chưa phát sinh công nợ phải thu khách hàng.</td></tr>
                    ) : computedReceivables.map(row => (
                      <tr key={row.customerId || row.customerName}>
                        <td><strong>{row.customerName}</strong></td>
                        <td>{row.phone || '—'}</td>
                        <td>{Number(row.totalBought || 0).toLocaleString('vi-VN')} đ</td>
                        <td style={{ color: '#0b7a5c' }}>{Number(row.totalPaid || 0).toLocaleString('vi-VN')} đ</td>
                        <td><strong style={{ color: '#0b7a5c' }}>{Number(row.remainingDebt || 0).toLocaleString('vi-VN')} đ</strong></td>
                        <td>{row.openOrderCount || 0} đơn</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          </div>
        );
      })()}

      {/* ── Tab 3: Danh sách Thẻ Tags ────────────────────── */}
      {activeTab === 'tags' && (
        <div className="farmshift-card">
          <div className="farmshift-card-header" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <h3 className="farmshift-card-title">Thẻ Tags phân loại hóa đơn chứng từ & nhà cung cấp</h3>
            {isOwnerOrAccountant && (
              <button
                className="farmshift-btn farmshift-btn-mint"
                onClick={() => {
                  setTagForm({ name: '', color: '#019788', description: '' });
                  setTagModal({ mode: 'create' });
                }}
              >
                <Plus size={15} /> Thêm thẻ Tag
              </button>
            )}
          </div>
          <div className="farmshift-table-container" style={{ border: 'none' }}>
            <table className="farmshift-table">
              <thead>
                <tr>
                  <th>Tên thẻ Tag</th>
                  <th>Màu sắc nhận diện</th>
                  <th>Mô tả</th>
                  <th>Số chứng từ gắn thẻ</th>
                  {isOwnerOrAccountant && <th style={{ textAlign: 'center' }}>Thao tác</th>}
                </tr>
              </thead>
              <tbody>
                {tags.length === 0 ? (
                  <tr>
                    <td colSpan={5} style={{ textAlign: 'center', padding: '30px', color: 'var(--color-muted)' }}>
                      Chưa có thẻ phân loại nào.
                    </td>
                  </tr>
                ) : (
                  tags.map(t => (
                    <tr key={t.id}>
                      <td>
                        <span
                          style={{
                            display: 'inline-flex',
                            alignItems: 'center',
                            gap: '6px',
                            padding: '4px 12px',
                            borderRadius: 'var(--rounded-pill)',
                            backgroundColor: `${t.color}20`,
                            color: t.color,
                            fontWeight: 600,
                            fontSize: '13px'
                          }}
                        >
                          <Tag size={13} /> {t.name}
                        </span>
                      </td>
                      <td>
                        <span style={{ display: 'inline-flex', alignItems: 'center', gap: '8px' }}>
                          <span style={{ width: '14px', height: '14px', borderRadius: '50%', backgroundColor: t.color, display: 'inline-block' }} />
                          <code style={{ fontSize: '12px' }}>{t.color}</code>
                        </span>
                      </td>
                      <td style={{ color: 'var(--color-muted)' }}>{t.description || '—'}</td>
                      <td><strong>{t.usageCount || 0}</strong> chứng từ / NCC</td>
                      {isOwnerOrAccountant && (
                        <td style={{ textAlign: 'center' }}>
                          <div style={{ display: 'flex', gap: '6px', justifyContent: 'center' }}>
                            <button
                              className="farmshift-btn farmshift-btn-secondary"
                              style={{ padding: '4px 8px' }}
                              title="Sửa"
                              onClick={() => {
                                setTagForm({ name: t.name, color: t.color, description: t.description || '' });
                                setTagModal({ mode: 'edit', item: t });
                              }}
                            >
                              <Pencil size={13} />
                            </button>
                            <button
                              className="farmshift-btn farmshift-btn-secondary"
                              style={{ padding: '4px 8px', color: 'var(--color-danger)' }}
                              title="Xóa"
                              onClick={() => setTagModal({ mode: 'delete', item: t })}
                            >
                              <Trash2 size={13} />
                            </button>
                          </div>
                        </td>
                      )}
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {/* ── Modal: Chi tiết đơn nhập hàng ────────────────── */}
      {selectedOrder && (
        <div
          className="farmshift-modal-backdrop"
          onClick={(e) => {
            if (e.target === e.currentTarget) setSelectedOrder(null);
          }}
        >
          <div className={`farmshift-modal ${styles.detailModal}`} onClick={(e) => e.stopPropagation()}>
            <div className="farmshift-modal-header" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
              <div className={styles.detailHeading}>
                <h3 className="farmshift-modal-title" style={{ margin: 0 }}>
                  Chi tiết hóa đơn {selectedOrder.code}
                </h3>
                <div className={styles.detailTopActions}>
                {!selectedOrder.flockId && selectedOrder.stockStatus !== 'Đã nhập kho' && selectedOrder.stockStatus !== 'Đã hủy' && (
                  <button
                    className="farmshift-btn farmshift-btn-mint"
                    onClick={() => setStockConfirmation(selectedOrder)}
                  >
                    <PackageCheck size={15} /> Xác nhận nhập kho
                  </button>
                )}
                {Number(selectedOrder.debtAmount || 0) > 0 && selectedOrder.stockStatus !== 'Đã hủy' && (
                  <button
                    className="farmshift-btn farmshift-btn-mint"

                    onClick={() => {
                      setPaymentAmount(String(selectedOrder.debtAmount));
                      setShowPaymentModal(true);
                    }}
                  >
                    <DollarSign size={15} /> Thanh toán nợ
                  </button>
                )}
                </div>
              </div>
              <button
                type="button"
                className={styles.detailCloseButton}
                aria-label="Đóng chi tiết đơn nhập"
                onClick={() => {
                  setSelectedOrder(null);
                  setOrderViewTab('info');
                }}
              >
                ✕
              </button>
            </div>
            <div className={`farmshift-modal-body ${styles.purchaseInvoiceBody}`}>
              {orderViewTab === 'voucher' ? (
                <div style={{ padding: '8px 0' }}>
                  <PrintablePurchaseVoucher order={selectedOrder} onScreenPreview={true} />
                </div>
              ) : (
                <>
                  {selectedOrder.flockId && (
                    <p className={styles.flockLink}>
                      Hóa đơn con giống của đàn <strong>{selectedOrder.flockCode} · {selectedOrder.flockName}</strong>, lứa {selectedOrder.cycleNumber} {selectedOrder.barnName}.{' '}
                      <Link to={`/barns/${selectedOrder.barnId}`}>Xem chuồng</Link>
                    </p>
                  )}
                  <PurchaseInvoiceTemplate ref={purchaseInvoiceRef} order={selectedOrder} supplier={suppliers.find(supplier => supplier.id === selectedOrder.supplierId)} />
                  {selectedOrder.attachmentUrl && (
                    <div style={{ marginTop: '14px', padding: '12px 14px', borderRadius: '10px', backgroundColor: '#f6f9f8', border: '1px solid var(--color-hairline)' }}>
                      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '8px' }}>
                        <span style={{ fontWeight: 600, fontSize: '13px', display: 'inline-flex', alignItems: 'center', gap: '6px', color: 'var(--color-ink)' }}>
                          <ImageIcon size={15} color="var(--color-primary)" /> Ảnh hóa đơn / chứng từ đính kèm
                        </span>
                        <a
                          href={safeExternalUrl(selectedOrder.attachmentUrl)}
                          target="_blank"
                          rel="noopener noreferrer"
                          className="farmshift-btn farmshift-btn-secondary"
                          style={{ padding: '3px 9px', fontSize: '12px', textDecoration: 'none', display: 'inline-flex', alignItems: 'center', gap: '4px' }}
                        >
                          <ExternalLink size={12} /> Mở ảnh gốc
                        </a>
                      </div>
                      <img
                        src={selectedOrder.attachmentUrl}
                        alt={`Ảnh chứng từ ${selectedOrder.code}`}
                        style={{ maxWidth: '100%', maxHeight: '280px', objectFit: 'contain', borderRadius: '6px', border: '1px solid var(--color-hairline)', background: '#fff' }}
                      />
                    </div>
                  )}
                </>
              )}
            </div>
            <div className="farmshift-modal-footer" style={{ display: 'flex', justifyContent: 'flex-end' }}>
              <div className={styles.detailBottomActions}>
                <button
                  type="button"
                  className="farmshift-btn farmshift-btn-secondary"
                  onClick={handlePrintVoucher}
                >
                  <Printer size={15} /> In phiếu
                </button>
                {!selectedOrder.flockId && selectedOrder.stockStatus !== 'Đã nhập kho' && selectedOrder.stockStatus !== 'Đã hủy' && Number(selectedOrder.paidAmount || 0) === 0 && (
                  <button
                    className="farmshift-btn farmshift-btn-secondary"
                    style={{ color: 'var(--color-danger)' }}
                    onClick={() => handleCancelPo(selectedOrder.id)}
                  >
                    <Trash2 size={15} /> Hủy đơn
                  </button>
                )}

                <button
                  type="button"
                  className="farmshift-btn farmshift-btn-secondary"
                  onClick={() => {
                    setSelectedOrder(null);
                    setOrderViewTab('info');
                  }}
                >
                  Đóng
                </button>
              </div>
            </div>
          </div>
        </div>
      )}

      {stockConfirmation && <ConfirmStockImport invoice={stockConfirmation} onClose={() => setStockConfirmation(null)} onConfirm={items => handleImportStock(stockConfirmation.id, items)} />}

      {/* ── Modal: Thanh toán công nợ ────────────────────── */}
      {showPaymentModal && selectedOrder && (
        <div
          className="farmshift-modal-backdrop"
          onClick={(e) => {
            if (e.target === e.currentTarget && !isPaymentDirty) {
              setShowPaymentModal(false);
              setPaymentError('');
            }
          }}
        >
          <div className="farmshift-modal" style={{ maxWidth: '480px' }} onClick={(e) => e.stopPropagation()}>
            <div className="farmshift-modal-header">
              <h3 className="farmshift-modal-title">Ghi nhận thanh toán đơn {selectedOrder.code}</h3>
              <button
                onClick={() => {
                  setShowPaymentModal(false);
                  setPaymentError('');
                }}
                style={{ background: 'none', border: 'none', cursor: 'pointer' }}
              >
                ✕
              </button>
            </div>
            <form noValidate onSubmit={handlePayOrder}>
              <div className="farmshift-modal-body">
                <div style={{ marginBottom: '14px', fontSize: '13px' }}>
                  Số tiền còn nợ: <strong style={{ color: 'var(--color-danger)' }}>{Number(selectedOrder.debtAmount).toLocaleString('vi-VN')} đ</strong>
                </div>
                <div className="farmshift-form-group">
                  <label htmlFor="pay-amount" className="farmshift-form-label">Số tiền thanh toán lần này (VNĐ) *</label>
                  <CurrencyInput
                    id="pay-amount"
                    inputClassName={`farmshift-form-control ${paymentError ? 'has-error' : ''}`}
                    value={paymentAmount}
                    onChange={(e) => {
                      setPaymentAmount(e.target.value);
                      if (paymentError) setPaymentError('');
                    }}
                    required
                  />
                  {paymentError && (
                    <div className="farmshift-field-error">
                      <AlertTriangle size={12} /> {paymentError}
                    </div>
                  )}
                </div>
                <div className="farmshift-form-group" style={{ marginTop: '10px' }}>
                  <label htmlFor="pay-note" className="farmshift-form-label">Ghi chú thanh toán</label>
                  <input
                    id="pay-note"
                    type="text"
                    placeholder="Chuyển khoản Vietcombank đợt 2..."
                    className="farmshift-form-control"
                    value={paymentNote}
                    onChange={(e) => setPaymentNote(e.target.value)}
                  />
                </div>
              </div>
              <div className="farmshift-modal-footer">
                <button
                  type="button"
                  className="farmshift-btn farmshift-btn-secondary"
                  onClick={() => {
                    setShowPaymentModal(false);
                    setPaymentError('');
                  }}
                >
                  Hủy
                </button>
                <button type="submit" className="farmshift-btn farmshift-btn-mint">Xác nhận thanh toán</button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* ── Modal: Tạo đơn nhập hàng mới ─────────────────── */}
      {showAddModal && (
        <div
          className="farmshift-modal-backdrop"
          onClick={(e) => {
            if (e.target === e.currentTarget && !isPoDirty && !savingPo) {
              setShowAddModal(false);
              setOcrBanner(false); setIsOcrDraft(false);
            }
          }}
        >
          <div
            className={`farmshift-modal ${ocrPreviewUrl ? 'farmshift-split-modal' : ''}`}
            style={ocrPreviewUrl ? {} : { maxWidth: '820px' }}
            onClick={(e) => e.stopPropagation()}
          >
            <div className="farmshift-modal-header" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
              <div style={{ display: 'flex', alignItems: 'center', gap: '12px', flexWrap: 'wrap' }}>
                {ocrPreviewUrl && (
                  <button
                    type="button"
                    className="farmshift-btn farmshift-btn-secondary"
                    disabled={savingPo} onClick={handleRetakeOcr}
                    style={{
                      display: 'inline-flex',
                      alignItems: 'center',
                      gap: '6px',
                      fontSize: '12.5px',
                      padding: '4px 10px',
                      fontWeight: 600
                    }}
                    title="Quay lại chọn hoặc chụp ảnh khác"
                  >
                    <ArrowLeft size={14} /> Chụp / Chọn ảnh khác
                  </button>
                )}
                <h3 className="farmshift-modal-title">
                  {ocrPreviewUrl ? 'Đối chiếu chứng từ & Tạo đơn nhập hàng' : 'Tạo mới đơn nhập hàng'}
                </h3>
              </div>
              <div>
                <button
                  type="button"
                  disabled={savingPo} onClick={() => {
                    setShowAddModal(false);
                    setOcrBanner(false); setIsOcrDraft(false);
                    setOcrPreviewUrl(null);
                    setOcrRotation(0);
                  }}
                  style={{ background: 'none', border: 'none', cursor: 'pointer', color: 'var(--color-muted)', fontSize: '16px', lineHeight: 1 }}
                >
                  ✕
                </button>
              </div>
            </div>

            <form
              noValidate
              onSubmit={handleCreatePo}
              style={{
                display: 'flex',
                flexDirection: 'column',
                flex: 1,
                minHeight: 0,
                overflow: 'hidden'
              }}
            >
              {poErrorMessages.length > 0 && <div role="alert" className={styles.formErrors}>
                <strong>Vui lòng kiểm tra thông tin:</strong>
                <ul>{poErrorMessages.map((message, index) => <li key={index}>{message}</li>)}</ul>
                {!isOcrDraft && (productError || unitsError) && <button type="button" className="farmshift-btn farmshift-btn-secondary" onClick={() => setProductRevision(value => value + 1)}>Thử lại</button>}
              </div>}
              <div
                className={`farmshift-modal-body ${ocrPreviewUrl ? 'farmshift-split-body' : ''}`}
                style={ocrPreviewUrl ? {} : { maxHeight: 'calc(90vh - 130px)', overflowY: 'auto' }}
              >
                {/* ── CỘT TRÁI (LEFT PANE): XEM ẢNH CHỨNG TỪ GỐC KHI CÓ OCR ── */}
                {ocrPreviewUrl && (
                  <div className="farmshift-split-left-pane">
                    <div className="farmshift-split-left-toolbar">
                      <div
                        style={{
                          display: 'flex',
                          alignItems: 'center',
                          gap: '6px',
                          fontWeight: 600,
                          color: 'var(--color-ink)',
                          maxWidth: '220px',
                          overflow: 'hidden',
                          textOverflow: 'ellipsis',
                          whiteSpace: 'nowrap'
                        }}
                      >
                        <FileText size={14} color="var(--color-primary)" />
                        <span title={ocrPreviewName || 'Chứng từ gốc A4'}>
                          {ocrPreviewName || 'hoa_don_mau_cp.png'}
                        </span>
                      </div>

                      <div style={{ display: 'flex', alignItems: 'center', gap: '4px' }}>
                        <button
                          type="button"
                          className="farmshift-btn farmshift-btn-secondary"
                          style={{ padding: '3px 8px', fontSize: '11px', height: '26px', display: 'inline-flex', alignItems: 'center', gap: '4px' }}
                          disabled={savingPo} onClick={handleRetakeOcr}
                          title="Tải ảnh khác hoặc chụp lại chứng từ"
                        >
                          <RefreshCw size={12} /> Đổi ảnh
                        </button>
                        <button
                          type="button"
                          className="farmshift-btn farmshift-btn-secondary"
                          style={{ padding: '3px 7px', fontSize: '11px', height: '26px' }}
                          onClick={() => setOcrZoom(z => Math.max(0.5, +(z - 0.15).toFixed(2)))}
                          title="Thu nhỏ"
                        >
                          <ZoomOut size={13} />
                        </button>
                        <span
                          style={{
                            fontSize: '11.5px',
                            fontFamily: 'monospace',
                            minWidth: '40px',
                            textAlign: 'center',
                            color: 'var(--color-muted)'
                          }}
                        >
                          {Math.round(ocrZoom * 100)}%
                        </span>
                        <button
                          type="button"
                          className="farmshift-btn farmshift-btn-secondary"
                          style={{ padding: '3px 7px', fontSize: '11px', height: '26px' }}
                          onClick={() => setOcrZoom(z => Math.min(2.5, +(z + 0.15).toFixed(2)))}
                          title="Phóng to"
                        >
                          <ZoomIn size={13} />
                        </button>
                        <button
                          type="button"
                          className="farmshift-btn farmshift-btn-secondary"
                          style={{ padding: '3px 7px', fontSize: '11px', height: '26px' }}
                          onClick={() => setOcrRotation(r => (r + 90) % 360)}
                          title="Xoay ảnh 90° (nhấp để xoay ảnh ngay ngắn)"
                        >
                          <RotateCw size={13} />
                        </button>
                        <a
                          href={ocrPreviewUrl}
                          target="_blank"
                          rel="noopener noreferrer"
                          className="farmshift-btn farmshift-btn-secondary"
                          style={{
                            padding: '3px 7px',
                            fontSize: '11px',
                            height: '26px',
                            display: 'inline-flex',
                            alignItems: 'center',
                            textDecoration: 'none'
                          }}
                          title="Mở ảnh gốc trong tab mới"
                        >
                          <ExternalLink size={12} />
                        </a>
                      </div>
                    </div>

                    <div className="farmshift-split-left-canvas">
                      {ocrPreviewType === 'application/pdf' ? (
                        <iframe
                          src={ocrPreviewUrl}
                          title="Tài liệu PDF gốc"
                          style={{ width: '100%', height: '100%', border: 'none', backgroundColor: '#fff', borderRadius: '4px' }}
                        />
                      ) : (
                        <img
                          src={ocrPreviewUrl}
                          alt="Chứng từ gốc hóa đơn A4"
                          className="farmshift-split-left-image"
                          style={{
                            transform: `scale(${ocrZoom}) rotate(${ocrRotation}deg)`,
                            transformOrigin: 'center center',
                            transition: 'transform 0.2s ease',
                            maxWidth: ocrRotation % 180 !== 0 ? '70%' : '100%'
                          }}
                        />
                      )}
                    </div>
                  </div>
                )}

                {/* ── CỘT PHẢI (RIGHT PANE): FORM NHẬP LIỆU THÔNG TIN ĐƠN ── */}
                <div className={ocrPreviewUrl ? 'farmshift-split-right-pane' : ''}>
                  {/* AI OCR Banner if loaded from OCR */}
                  {ocrBanner && (
                    <div
                      style={{
                        backgroundColor: '#fffbe6',
                        border: '1px solid #ffe58f',
                        padding: '12px 16px',
                        borderRadius: 'var(--rounded-md)',
                        marginBottom: '16px',
                        fontSize: '13px',
                        color: '#ad6800'
                      }}
                    >
                      <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
                        <AlertTriangle size={18} style={{ flexShrink: 0 }} />
                        <span>Dữ liệu trích xuất từ OCR chỉ là bản nháp. Vui lòng kiểm tra và xác nhận mọi trường trước khi lưu bản ghi chính thức.</span>
                      </div>
                      {ocrWarnings && ocrWarnings.length > 0 && (
                        <ul style={{ margin: '8px 0 0 28px', padding: 0, fontSize: '12.5px', color: '#873800' }}>
                          {ocrWarnings.map((w, idx) => (
                            <li key={idx} style={{ marginTop: '2px' }}>{w}</li>
                          ))}
                        </ul>
                      )}
                    </div>
                  )}

                  <div style={{ display: 'grid', gridTemplateColumns: '1.5fr 1fr 1fr', gap: '14px', marginBottom: '14px' }}>
                    <div className="farmshift-form-group">
                      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '4px' }}>
                        <label htmlFor="po-supplier-select" className="farmshift-form-label" style={{ margin: 0 }}>
                          Nhà cung cấp <span className={styles.requiredMark}>*</span>
                        </label>
                        <button
                          type="button"
                          onClick={() => handleOpenQuickSupplier(newPo.supplierName, newPo.supplierTaxCode)}
                          style={{
                            background: 'none',
                            border: 'none',
                            color: 'var(--color-primary)',
                            fontSize: '11.5px',
                            fontWeight: 600,
                            cursor: 'pointer',
                            display: 'inline-flex',
                            alignItems: 'center',
                            gap: '3px',
                            padding: '0 2px'
                          }}
                          title="Thêm nhanh nhà cung cấp mới vào danh mục"
                        >
                          <Plus size={13} /> Thêm mới
                        </button>
                      </div>

                      <select
                        id="po-supplier-select"
                        onBlur={() => validatePoField('supplierId')}
                        className={`farmshift-form-control ${poErrors.supplierId ? 'has-error' : ''}`}
                        value={newPo.supplierId || ''}
                        onChange={(e) => {
                          const supId = e.target.value;
                          if (supId === '__NEW__') {
                            setNewPo({
                              ...newPo,
                              supplierId: '__NEW__'
                            });
                          } else {
                            const found = suppliers.find(s => String(s.id) === String(supId));
                            setNewPo({
                              ...newPo,
                              supplierId: supId,
                              supplierName: found ? found.name : ''
                            });
                          }
                          if (poErrors.supplierId) {
                            setPoErrors(prev => ({ ...prev, supplierId: '' }));
                          }
                        }}
                        required
                      >
                        <option value="">-- Chọn Nhà cung cấp --</option>
                        {/* Hiển thị option NCC mới trích xuất từ OCR nếu chưa có trong DB */}
                        {newPo.supplierName && !suppliers.some(s => s.name?.toLowerCase() === newPo.supplierName?.toLowerCase()) && (
                          <option value="__NEW__" style={{ fontWeight: 600, color: 'var(--color-primary)' }}>
                            ✨ [Mới từ chứng từ] {newPo.supplierName} (Tự động tạo mới)
                          </option>
                        )}
                        {/* Đảm bảo option cho NCC vừa tạo không bị mất nếu danh sách đang tải lại */}
                        {newPo.supplierId && newPo.supplierId !== '__NEW__' && !suppliers.some(s => String(s.id) === String(newPo.supplierId)) && (
                          <option value={newPo.supplierId}>
                            {newPo.supplierName || `Nhà cung cấp #${newPo.supplierId}`}
                          </option>
                        )}
                        {suppliers.map(s => (
                          <option key={s.id} value={s.id}>{s.name}{supplierNameCounts.get(s.name?.trim().toLowerCase()) > 1 ? ` (${s.productTypeName || 'Nhóm chưa xác định'})` : ''}</option>
                        ))}
                      </select>
                    </div>
                    <div className="farmshift-form-group">
                      <label htmlFor="po-date-input" className="farmshift-form-label">Ngày tạo đơn</label>
                      <input id="po-date-input" type="text" className="farmshift-form-control" value={creationTime} readOnly />
                    </div>
                    <div className="farmshift-form-group">
                      <label htmlFor="po-ref-code" className="farmshift-form-label">Số chứng từ / Mã tham chiếu</label>
                      <input
                        id="po-ref-code"
                        onBlur={() => validatePoField('referenceCode')}
                        type="text"
                        placeholder="HD-CP-0915"
                        className={`farmshift-form-control ${poErrors.referenceCode ? 'has-error' : ''}`}
                        maxLength={100}
                        value={newPo.referenceCode}
                        onChange={(e) => setNewPo({ ...newPo, referenceCode: e.target.value })}
                      />
                    </div>
                  </div>

                  <div style={{ fontSize: '13.5px', fontWeight: 600, marginBottom: '8px', display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                    <span>Chi tiết các mặt hàng nhập:</span>
                    <button
                      type="button"
                      className="farmshift-btn farmshift-btn-secondary"
                      style={{ fontSize: '12px', padding: '4px 10px' }}
                      onClick={handleAddItemRow}
                    >
                      + Thêm dòng hàng
                    </button>
                  </div>

                  {!isOcrDraft && !unitsLoading && !unitsError && !units.length && <p>Chưa có đơn vị tính. Vui lòng thêm tại Thiết lập danh mục → Đơn vị tính.</p>}
                  {!isOcrDraft && !productLoading && !productError && !productCategories.some(product => product.warehouseId) && <p>Chưa có hàng hóa thuộc kho. Vui lòng thêm hàng hóa trong Kho hàng hóa trước.</p>}

                  <div style={{ display: 'grid', gridTemplateColumns: '2.4fr 0.9fr 0.9fr 1.3fr 1.3fr 30px', gap: '8px', marginBottom: '4px', fontSize: '11.5px', fontWeight: 600, color: 'var(--color-muted)', padding: '0 2px' }}>
                    <span>Tên hàng hóa <span className={styles.requiredMark}>*</span></span>
                    <span>Số lượng <span className={styles.requiredMark}>*</span></span>
                    <span>Đơn vị <span className={styles.requiredMark}>*</span></span>
                    <span>Đơn giá (VNĐ) <span className={styles.requiredMark}>*</span></span>
                    <span style={{ textAlign: 'right' }}>Thành tiền</span>
                    <span></span>
                  </div>

                  {newPo.items.map((row, idx) => {
                    const itemErr = poErrors.items?.[idx] || {};
                    return (
                      <div key={idx} style={{ display: 'grid', gridTemplateColumns: '2.4fr 0.9fr 0.9fr 1.3fr 1.3fr 30px', gap: '8px', marginBottom: '10px', alignItems: 'flex-start' }}>
                        <div>
                          {isOcrDraft ? <input
                            type="text" aria-label={`Tên hàng hóa ${idx + 1}`} placeholder="Tên hàng hóa từ chứng từ" maxLength={200}
                            className={`farmshift-form-control ${itemErr.name ? 'has-error' : ''}`} value={row.name || ''}
                            onChange={event => { setNewPo(previous => ({ ...previous, items: previous.items.map((item, index) => index === idx ? { ...item, name: event.target.value, productCategoryId: '' } : item) })); clearItemError(idx, 'name'); }}
                            onBlur={() => validatePoField('name', idx)} required
                          /> : (
                          <select
                            aria-label={`Tên hàng hóa ${idx + 1}`}
                            onBlur={() => validatePoField('name', idx)}
                            disabled={productLoading || !!productError}
                            className={`farmshift-form-control ${itemErr.name ? 'has-error' : ''}`}
                            value={row.inventoryItemId || ''}
                            onChange={event => {
                              const product = productCategories.find(product => String(product.id) === event.target.value);
                              setNewPo(prev => ({ ...prev, items: prev.items.map((item, index) => index === idx ? { ...item, inventoryItemId: product ? String(product.id) : '', productCategoryId: product?.productId || '', warehouseId: product?.warehouseId || null, name: product?.name || '', unit: product?.unitName || item.unit } : item) }));
                              clearItemError(idx, 'name');
                            }}
                            required
                          >
                            <option value="">{productLoading ? 'Đang tải hàng hóa...' : 'Chọn hàng hóa (Kho)'}</option>
                            {productOptions.map(product => <option key={product.id} value={product.id}>{product.name} ({product.warehouseName})</option>)}
                          </select>
                          )}
                        </div>
                        <div>
                          <QuantityInput
                            allowDecimal
                            placeholder="Số lượng"
                            onBlur={() => validatePoField('qty', idx)}
                            inputClassName={`farmshift-form-control ${itemErr.qty ? 'has-error' : ''}`}
                            value={row.qty}
                            onChange={(e) => {
                              const updated = [...newPo.items];
                              updated[idx].qty = e.target.value;
                              setNewPo({ ...newPo, items: updated });
                              clearItemError(idx, 'qty');
                            }}
                            required
                          />
                        </div>
                        <div>
                          {isOcrDraft ? <input
                            type="text" aria-label={`Đơn vị ${idx + 1}`} placeholder="Đơn vị" maxLength={50}
                            className={`farmshift-form-control ${itemErr.unit ? 'has-error' : ''}`} value={row.unit || ''}
                            onChange={event => { setNewPo(previous => ({ ...previous, items: previous.items.map((item, index) => index === idx ? { ...item, unit: event.target.value } : item) })); clearItemError(idx, 'unit'); }}
                            onBlur={() => validatePoField('unit', idx)} required
                          /> : (
                          <select
                            aria-label={`Đơn vị ${idx + 1}`}
                            onBlur={() => validatePoField('unit', idx)}
                            className={`farmshift-form-control ${itemErr.unit ? 'has-error' : ''}`}
                            value={units.some(unit => unit.name === row.unit) ? row.unit : ''}
                            disabled={unitsLoading || !!unitsError}
                            onChange={event => {
                              setNewPo(prev => ({ ...prev, items: prev.items.map((item, index) => index === idx ? { ...item, unit: event.target.value } : item) }));
                              clearItemError(idx, 'unit');
                            }}
                            required
                          >
                            <option value="">{unitsLoading ? 'Đang tải...' : 'Chọn'}</option>
                            {units.map(unit => <option key={unit.id} value={unit.name}>{unit.name}</option>)}
                          </select>
                          )}
                        </div>
                        <div>
                          <input
                            type="text"
                            inputMode="numeric"
                            aria-label={`Đơn giá (VNĐ) ${idx + 1}`}
                            onBlur={() => validatePoField('price', idx)}
                            placeholder="0"
                            className={`farmshift-form-control ${itemErr.price ? 'has-error' : ''}`}
                            value={/^\d*$/.test(String(row.price)) ? (Number(row.price) ? Number(row.price).toLocaleString('vi-VN') : '') : String(row.price ?? '')}
                            onChange={(e) => {
                              const raw = e.target.value;
                              const digits = /^[\d.]*$/.test(raw) ? raw.replace(/\D/g, '').replace(/^0+(?=\d)/, '') : raw;
                              if (/^\d+$/.test(digits) && !Number.isSafeInteger(Number(digits))) return;
                              const input = e.target;
                              const digitOffset = input.value.slice(0, input.selectionStart ?? input.value.length).replace(/\D/g, '').length;
                              const updated = [...newPo.items];
                              updated[idx].price = /^\d*$/.test(digits) ? (digits ? Number(digits) : 0) : digits;
                              setNewPo({ ...newPo, items: updated });
                              clearItemError(idx, 'price');
                              requestAnimationFrame(() => {
                                if (document.activeElement !== input) return;
                                let position = 0, count = 0;
                                while (position < input.value.length && count < digitOffset) {
                                  if (/\d/.test(input.value[position])) count++;
                                  position++;
                                }
                                input.setSelectionRange(position, position);
                              });
                            }}
                          />
                        </div>
                        <div>
                          <div
                            style={{
                              height: '38px',
                              padding: '0 10px',
                              borderRadius: 'var(--rounded-md)',
                              backgroundColor: 'var(--color-surface-soft)',
                              border: '1px solid var(--color-hairline)',
                              display: 'flex',
                              alignItems: 'center',
                              justifyContent: 'flex-end',
                              fontWeight: 600,
                              color: 'var(--color-ink)',
                              fontSize: '13px'
                            }}
                            title="Thành tiền = Số lượng × Đơn giá"
                          >
                            {((Number(row.qty) || 0) * (Number(row.price) || 0)).toLocaleString('vi-VN')} đ
                          </div>
                        </div>
                        <div style={{ paddingTop: '8px', textAlign: 'center' }}>
                          {newPo.items.length > 1 && (
                            <button
                              type="button"
                              onClick={() => handleRemoveItemRow(idx)}
                              style={{ border: 'none', background: 'none', color: 'var(--color-danger)', cursor: 'pointer', padding: 0 }}
                              title="Xóa dòng"
                            >
                              ✕
                            </button>
                          )}
                        </div>
                      </div>
                    );
                  })}

                  <section className={styles.destinationSection} aria-label="Kho nhận hàng">
                    <strong>Kho nhận hàng theo từng dòng</strong>
                    {newPo.items.map((row, index) => isOcrDraft ? <div key={index}>
                      <p>{row.name || `Dòng hàng ${index + 1}`}</p>
                      <PurchaseWarehouseSelect label={`Kho nhận dòng ${index + 1}`} value={row.warehouseId}
                        required={newPo.stockStatus === 'Đã nhập kho'} disabled={savingPo}
                        onReady={value => setWarehouseReady(previous => previous[index] === value ? previous : { ...previous, [index]: value })}
                        onChange={value => { setNewPo(previous => ({ ...previous, items: previous.items.map((item, i) => i === index ? { ...item, warehouseId: value } : item) })); clearItemError(index, 'warehouseId'); }} />
                      {poErrors.items?.[index]?.warehouseId && <p role="alert">{poErrors.items[index].warehouseId}</p>}
                    </div> : <p key={index}>{row.name || `Dòng hàng ${index + 1}`} → <strong>{productCategories.find(product => String(product.id) === String(row.inventoryItemId))?.warehouseName || 'Chưa chọn kho nhận hàng'}</strong></p>)}
                  </section>

                  {!isOcrDraft && !ocrPreviewUrl && (
                    <div className="farmshift-form-group" style={{ marginBottom: '14px' }}>
                      <label htmlFor="po-attachment-file" className="farmshift-form-label" style={{ display: 'flex', alignItems: 'center', gap: '6px' }}>
                        <ImageIcon size={14} color="var(--color-primary)" /> Đính kèm ảnh hóa đơn / phiếu cân (tùy chọn)
                      </label>
                      <input
                        id="po-attachment-file"
                        type="file"
                        accept="image/*,.pdf"
                        className="farmshift-form-control"
                        onChange={(e) => {
                          const file = e.target.files?.[0] || null;
                          setAttachedInvoiceFile(file);
                        }}
                      />
                      {attachedInvoiceFile && (
                        <div style={{ fontSize: '12px', color: 'var(--color-primary)', marginTop: '4px' }}>
                          Đã chọn chứng từ đính kèm: <strong>{attachedInvoiceFile.name}</strong>
                        </div>
                      )}
                    </div>
                  )}



                  <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '14px', marginBottom: '16px' }}>
                    <div className="farmshift-form-group">
                      <label htmlFor="po-payment-status" className="farmshift-form-label">Trạng thái thanh toán <span className={styles.requiredMark}>*</span></label>
                      <select
                        id="po-payment-status"
                        className="farmshift-form-control"
                        value={newPo.paymentStatus}
                        onChange={(e) => {
                          const newStatus = e.target.value;
                          const subtotal = newPo.items.reduce((sum, item) => sum + (Number(item.qty || 0) * Number(item.price || 0)), 0);
                          const discount = Number(newPo.discountAmount || 0);
                          const otherCost = Number(newPo.otherCost || 0);
                          const totalAmt = Math.max(0, subtotal - discount + otherCost);
                          setNewPo({
                            ...newPo,
                            paymentStatus: newStatus,
                            paidAmount: newStatus === 'Thanh toán một phần' && !newPo.paidAmount ? String(Math.round(totalAmt / 2)) : (newStatus === 'Thanh toán một phần' ? newPo.paidAmount : '')
                          });
                          if (poErrors.paidAmount) {
                            setPoErrors(prev => ({ ...prev, paidAmount: '' }));
                          }
                        }}
                      >
                        <option value="Thanh toán hoàn tất">Thanh toán hoàn tất</option>
                        <option value="Thanh toán một phần">Thanh toán một phần</option>
                        <option value="Trả sau">Trả sau (Công nợ)</option>
                      </select>
                    </div>
                    <div className="farmshift-form-group">
                      <label htmlFor="po-stock-status" className="farmshift-form-label">Trạng thái kho hàng <span className={styles.requiredMark}>*</span></label>
                      <select
                        id="po-stock-status"
                        className="farmshift-form-control"
                        value={newPo.stockStatus}
                        onChange={(e) => setNewPo({ ...newPo, stockStatus: e.target.value })}
                      >
                        <option value="Đã nhập kho">Đã nhập kho</option>
                        <option value="Chưa nhập kho">Chưa nhập kho</option>
                      </select>
                    </div>
                  </div>

                  {newPo.paymentStatus === 'Thanh toán một phần' && (
                    <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '14px', marginBottom: '16px', padding: '12px 14px', backgroundColor: 'var(--color-surface-soft)', borderRadius: 'var(--rounded-md)', border: '1px solid var(--color-hairline)' }}>
                      <div className="farmshift-form-group">
                        <label htmlFor="po-partial-paid" className="farmshift-form-label">Số tiền trả trước (VNĐ) <span className={styles.requiredMark}>*</span></label>
                        <CurrencyInput
                          id="po-partial-paid"
                          onBlur={() => validatePoField('paidAmount')}
                          placeholder="Nhập số tiền trả trước..."
                          inputClassName={`farmshift-form-control ${poErrors.paidAmount ? 'has-error' : ''}`}
                          value={newPo.paidAmount || ''}
                          onChange={(e) => {
                            setNewPo({ ...newPo, paidAmount: e.target.value });
                            if (poErrors.paidAmount) {
                              setPoErrors(prev => ({ ...prev, paidAmount: '' }));
                            }
                          }}
                          required
                        />
                      </div>
                      <div className="farmshift-form-group" style={{ display: 'flex', flexDirection: 'column', justifyContent: 'center' }}>
                        <span style={{ fontSize: '12px', color: 'var(--color-muted)' }}>Tính vào công nợ NCC:</span>
                        <strong style={{ fontSize: '16px', color: '#ef4565', marginTop: '4px' }}>
                          {Math.max(
                            0,
                            (newPo.items.reduce((sum, item) => sum + (Number(item.qty || 0) * Number(item.price || 0)), 0) - Number(newPo.discountAmount || 0) + Number(newPo.otherCost || 0))
                            - Number(newPo.paidAmount || 0)
                          ).toLocaleString('vi-VN')} đ
                        </strong>
                      </div>
                    </div>
                  )}

                  <div className="farmshift-form-group" style={{ marginTop: '14px' }}>
                    <label htmlFor="po-note-input" className="farmshift-form-label">Ghi chú đơn nhập</label>
                    <input
                      id="po-note-input"
                        onBlur={() => validatePoField('note')}
                      type="text"
                      placeholder={
                        ocrPreviewName
                          ? `Gợi ý: Nhập kho theo chứng từ ${ocrPreviewName}${newPo.referenceCode ? ` (Số ${newPo.referenceCode})` : ''}...`
                          : 'Nhập ghi chú cho đơn nhập hàng (tùy chọn)...'
                      }
                      className={`farmshift-form-control ${poErrors.note ? 'has-error' : ''}`}
                        maxLength={1000}
                      value={newPo.note}
                      onChange={(e) => setNewPo({ ...newPo, note: e.target.value })}
                    />
                  </div>

                  <div className="farmshift-form-group" style={{ marginTop: '14px' }}>
                    <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: '6px' }}>
                      <label className="farmshift-form-label" style={{ margin: 0, display: 'flex', alignItems: 'center', gap: '6px' }}>
                        <Tag size={14} color="var(--color-primary)" /> Gắn thẻ Tag phân loại đơn nhập:
                      </label>
                      {(() => {
                        const curSup = suppliers.find(s => String(s.id) === String(newPo.supplierId));
                        if (curSup?.tagIds?.length > 0) {
                          return (
                            <button
                              type="button"
                              className="farmshift-btn farmshift-btn-secondary"
                              style={{ fontSize: '11px', padding: '2px 8px', height: '24px' }}
                              onClick={() => {
                                const set = new Set([...(newPo.tagIds || []), ...curSup.tagIds]);
                                setNewPo({ ...newPo, tagIds: Array.from(set) });
                              }}
                              title="Áp dụng các thẻ tag của Nhà cung cấp này vào đơn nhập"
                            >
                              + Lấy thẻ tag từ NCC ({curSup.tagIds.length})
                            </button>
                          );
                        }
                        return null;
                      })()}
                    </div>

                    <div style={{ display: 'flex', gap: '6px', flexWrap: 'wrap' }}>
                      {tags.length === 0 ? (
                        <div style={{ fontSize: '12px', color: 'var(--color-muted)' }}>
                          Chưa có thẻ tag nào. Tạo thêm thẻ tại tab <strong>Thẻ Tags phân loại</strong>.
                        </div>
                      ) : (
                        tags.map(t => {
                          const isSelected = (newPo.tagIds || []).includes(t.id);
                          return (
                            <button
                              key={t.id}
                              type="button"
                              onClick={() => {
                                const current = newPo.tagIds || [];
                                const updated = isSelected ? current.filter(id => id !== t.id) : [...current, t.id];
                                setNewPo({ ...newPo, tagIds: updated });
                              }}
                              style={{
                                display: 'inline-flex',
                                alignItems: 'center',
                                gap: '6px',
                                fontSize: '12px',
                                padding: '4px 10px',
                                borderRadius: '16px',
                                border: `1.5px solid ${isSelected ? t.color || 'var(--color-primary)' : 'var(--color-hairline)'}`,
                                backgroundColor: isSelected ? `${t.color || '#019788'}18` : 'var(--color-surface-soft)',
                                color: isSelected ? (t.color || 'var(--color-primary)') : 'var(--color-ink)',
                                fontWeight: isSelected ? 600 : 400,
                                cursor: 'pointer',
                                transition: 'all 0.15s ease'
                              }}
                            >
                              <span style={{ width: '8px', height: '8px', borderRadius: '50%', backgroundColor: t.color || '#019788' }} />
                              {t.name}
                              {isSelected && <span style={{ fontSize: '11px', marginLeft: '2px' }}>✓</span>}
                            </button>
                          );
                        })
                      )}
                    </div>
                  </div>

                  <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '14px', marginTop: '14px' }}>
                    <div className="farmshift-form-group">
                      <label htmlFor="po-discount-amount" className="farmshift-form-label">Chiết khấu giảm giá (VNĐ)</label>
                      <CurrencyInput
                        id="po-discount-amount"
                        onBlur={() => validatePoField('discountAmount')}
                        placeholder="0"
                        inputClassName={`farmshift-form-control ${poErrors.discountAmount ? 'has-error' : ''}`}
                        value={newPo.discountAmount || ''}
                        onChange={(e) => {
                          setNewPo({ ...newPo, discountAmount: e.target.value });
                          if (poErrors.discountAmount) {
                            setPoErrors(prev => ({ ...prev, discountAmount: '' }));
                          }
                        }}
                      />
                    </div>
                    <div className="farmshift-form-group">
                      <label htmlFor="po-other-cost" className="farmshift-form-label">Chi phí khác / Vận chuyển (VNĐ)</label>
                      <CurrencyInput
                        id="po-other-cost"
                        onBlur={() => validatePoField('otherCost')}
                        placeholder="0"
                        inputClassName={`farmshift-form-control ${poErrors.otherCost ? 'has-error' : ''}`}
                        value={newPo.otherCost || ''}
                        onChange={(e) => {
                          setNewPo({ ...newPo, otherCost: e.target.value });
                          if (poErrors.otherCost) {
                            setPoErrors(prev => ({ ...prev, otherCost: '' }));
                          }
                        }}
                      />
                    </div>
                  </div>

                  <div style={{ marginTop: '16px', padding: '12px 16px', backgroundColor: 'var(--color-surface-soft)', borderRadius: 'var(--rounded-md)', display: 'flex', justifyContent: 'flex-end', alignItems: 'center' }}>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
                      <span style={{ fontSize: '13.5px', fontWeight: 600, color: 'var(--color-ink)' }}>Tổng tiền:</span>
                      <strong style={{ fontSize: '18px', color: 'var(--color-primary)' }}>
                        {Math.max(
                          0,
                          newPo.items.reduce((sum, item) => sum + (Number(item.qty || 0) * Number(item.price || 0)), 0)
                          - Number(newPo.discountAmount || 0)
                          + Number(newPo.otherCost || 0)
                        ).toLocaleString('vi-VN')} đ
                      </strong>
                    </div>
                  </div>
                </div>
              </div>

              <div
                className="farmshift-modal-footer"
                style={{
                  display: 'flex',
                  justifyContent: 'space-between',
                  alignItems: 'center',
                  padding: '16px 24px',
                  borderTop: '1px solid var(--color-hairline)',
                  backgroundColor: 'var(--color-surface)'
                }}
              >
                {ocrPreviewUrl ? (
                  <button
                    type="button"
                    className="farmshift-btn farmshift-btn-secondary"
                    disabled={savingPo} onClick={handleRetakeOcr}
                    style={{ display: 'inline-flex', alignItems: 'center', gap: '6px', fontSize: '13px' }}
                  >
                    <ArrowLeft size={15} /> Chụp lại / Đổi ảnh khác
                  </button>
                ) : <div />}
                <div style={{ display: 'flex', gap: '10px' }}>
                  <button
                    type="button"
                    className="farmshift-btn farmshift-btn-secondary"
                    disabled={savingPo} onClick={() => {
                      setShowAddModal(false);
                      setOcrBanner(false); setIsOcrDraft(false);
                      setOcrPreviewUrl(null);
                      setOcrRotation(0);
                    }}
                  >
                    Hủy
                  </button>
                  <button type="submit" className="farmshift-btn farmshift-btn-mint" disabled={savingPo} aria-busy={savingPo}>
                    {savingPo ? 'Đang lưu...' : 'Lưu hóa đơn nhập'}
                  </button>
                </div>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* ── Modal: AI OCR Bóc tách phiếu nhập ───────────────────────────── */}
      {showOcrModal && (
        <div
          className="farmshift-modal-backdrop"
          onClick={(e) => {
            if (e.target === e.currentTarget && !ocrLoading) handleCloseOcrModal();
          }}
        >
          <div className="farmshift-modal" style={{ maxWidth: '680px' }} onClick={(e) => e.stopPropagation()}>
            <div className="farmshift-modal-header">
              <h3 className="farmshift-modal-title" style={{ display: 'flex', alignItems: 'center', gap: '8px', color: 'var(--color-primary)' }}>
                <ScanText size={18} /> Bóc tách phiếu nhập / Hóa đơn A4
              </h3>
              <button
                type="button"
                className={`${styles.detailCloseButton} ${styles.ocrCloseButton}`}
                aria-label="Đóng bóc tách hóa đơn"
                disabled={ocrLoading}
                onClick={handleCloseOcrModal}
              >
                ✕
              </button>
            </div>
            <div className="farmshift-modal-body">
              <input
                type="file"
                ref={fileInputRef}
                accept="image/*,application/pdf"
                style={{ display: 'none' }}
                onChange={(e) => {
                  const file = e.target.files?.[0];
                  if (file) {
                    stopCamera();
                    handleTriggerOcr(file);
                    e.target.value = '';
                  }
                }}
              />
              <input
                type="file"
                ref={cameraInputRef}
                accept="image/*"
                capture="environment"
                style={{ display: 'none' }}
                onChange={(e) => {
                  const file = e.target.files?.[0];
                  if (file) {
                    stopCamera();
                    handleTriggerOcr(file);
                    e.target.value = '';
                  }
                }}
              />

              {/* Mode switch tabs: Tải file & Chụp ảnh */}
              {!ocrLoading && (
                <div
                  style={{
                    display: 'grid',
                    gridTemplateColumns: '1fr 1fr',
                    gap: '8px',
                    padding: '4px',
                    backgroundColor: 'var(--color-surface-soft)',
                    borderRadius: 'var(--rounded-lg)',
                    marginBottom: '16px'
                  }}
                >
                  <button
                    type="button"
                    onClick={() => {
                      stopCamera();
                      setOcrTab('upload');
                    }}
                    style={{
                      display: 'flex',
                      alignItems: 'center',
                      justifyContent: 'center',
                      gap: '8px',
                      padding: '10px 16px',
                      borderRadius: 'var(--rounded-md)',
                      border: 'none',
                      fontWeight: 600,
                      fontSize: '13px',
                      cursor: 'pointer',
                      transition: 'all 0.2s ease',
                      backgroundColor: ocrTab === 'upload' ? 'var(--color-surface)' : 'transparent',
                      color: ocrTab === 'upload' ? 'var(--color-primary)' : 'var(--color-muted)',
                      boxShadow: ocrTab === 'upload' ? '0 1px 3px rgba(0,0,0,0.1)' : 'none'
                    }}
                  >
                    <Upload size={16} /> Tải file / Kéo thả
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      setOcrTab('camera');
                      startCamera();
                    }}
                    style={{
                      display: 'flex',
                      alignItems: 'center',
                      justifyContent: 'center',
                      gap: '8px',
                      padding: '10px 16px',
                      borderRadius: 'var(--rounded-md)',
                      border: 'none',
                      fontWeight: 600,
                      fontSize: '13px',
                      cursor: 'pointer',
                      transition: 'all 0.2s ease',
                      backgroundColor: ocrTab === 'camera' ? 'var(--color-surface)' : 'transparent',
                      color: ocrTab === 'camera' ? 'var(--color-primary)' : 'var(--color-muted)',
                      boxShadow: ocrTab === 'camera' ? '0 1px 3px rgba(0,0,0,0.1)' : 'none'
                    }}
                  >
                    <Camera size={16} /> Chụp ảnh trực tiếp
                  </button>
                </div>
              )}

              {/* Loading State with blurred preview background */}
              {ocrLoading && (
                <div
                  style={{
                    position: 'relative',
                    height: '340px',
                    borderRadius: 'var(--rounded-lg)',
                    overflow: 'hidden',
                    marginBottom: '16px',
                    backgroundColor: '#111827',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    border: '1px solid var(--color-hairline)'
                  }}
                >
                  {/* Ảnh mờ của chứng từ đang xử lý làm nền */}
                  {ocrPreviewUrl ? (
                    <img
                      src={ocrPreviewUrl}
                      alt="Ảnh chứng từ đang bóc tách"
                      style={{
                        position: 'absolute',
                        top: 0,
                        left: 0,
                        width: '100%',
                        height: '100%',
                        objectFit: 'contain',
                        filter: 'blur(6px) brightness(0.6)',
                        transform: 'scale(1.08)',
                        pointerEvents: 'none'
                      }}
                    />
                  ) : (
                    <div
                      style={{
                        position: 'absolute',
                        top: 0,
                        left: 0,
                        width: '100%',
                        height: '100%',
                        background: 'linear-gradient(135deg, rgba(16,185,129,0.15), rgba(17,24,39,0.95))'
                      }}
                    />
                  )}

                  {/* Card thông tin quét AI nổi bật */}
                  <div
                    style={{
                      position: 'relative',
                      zIndex: 2,
                      display: 'flex',
                      flexDirection: 'column',
                      alignItems: 'center',
                      gap: '12px',
                      padding: '24px 32px',
                      borderRadius: '12px',
                      backgroundColor: 'rgba(17, 24, 39, 0.82)',
                      backdropFilter: 'blur(10px)',
                      border: '1px solid rgba(255, 255, 255, 0.18)',
                      boxShadow: '0 12px 32px rgba(0, 0, 0, 0.45)',
                      maxWidth: '85%',
                      textAlign: 'center'
                    }}
                  >
                    <Loader2 size={40} color="#10b981" className="farmshift-spinner" />
                    <div>
                      <div style={{ fontWeight: 600, fontSize: '15.5px', color: '#ffffff', marginBottom: '4px' }}>
                        Đang bóc tách chứng từ bằng AI Vision...
                      </div>
                      <div style={{ fontSize: '12.5px', color: '#9ca3af' }}>
                        {ocrPreviewName ? <span style={{ color: '#d1fae5', fontWeight: 500 }}>{ocrPreviewName} • </span> : null}
                        Đang căn chỉnh góc nghiêng và trích xuất bảng biểu
                      </div>
                    </div>
                  </div>
                </div>
              )}

              {/* Tab 1: Upload / Dropzone */}
              {!ocrLoading && ocrTab === 'upload' && (
                <div
                  style={{
                    border: dragOver ? '2px dashed var(--color-primary)' : '2px dashed var(--color-border-strong)',
                    borderRadius: 'var(--rounded-lg)',
                    padding: '24px 20px',
                    textAlign: 'center',
                    backgroundColor: dragOver ? 'rgba(1, 151, 136, 0.05)' : 'var(--color-surface-soft)',
                    cursor: 'pointer',
                    marginBottom: '16px',
                    transition: 'all 0.2s ease'
                  }}
                  onClick={() => {
                    if (fileInputRef.current) fileInputRef.current.click();
                  }}
                  onDragOver={(e) => {
                    e.preventDefault();
                    setDragOver(true);
                  }}
                  onDragLeave={() => setDragOver(false)}
                  onDrop={(e) => {
                    e.preventDefault();
                    setDragOver(false);
                    const file = e.dataTransfer.files?.[0];
                    if (file) handleTriggerOcr(file);
                  }}
                >
                  <div style={{ display: 'inline-flex', padding: '12px', borderRadius: '50%', backgroundColor: 'rgba(1, 151, 136, 0.1)', color: 'var(--color-primary)', marginBottom: '10px' }}>
                    <Upload size={32} />
                  </div>
                  <div style={{ fontWeight: 600, fontSize: '15px', color: 'var(--color-ink)' }}>
                    Kéo thả hoặc bấm vào đây để chọn Hóa đơn / Phiếu xuất kho
                  </div>
                  <div style={{ marginTop: '14px', display: 'flex', justifyContent: 'center', gap: '8px' }}>
                    <span className="farmshift-btn farmshift-btn-secondary" style={{ pointerEvents: 'none', fontSize: '12px', padding: '5px 12px' }}>
                      📁 Duyệt tệp từ thiết bị
                    </span>
                  </div>
                </div>
              )}

              {/* Tab 2: Camera Stream / Capture */}
              {!ocrLoading && ocrTab === 'camera' && (
                <div style={{ marginBottom: '16px' }}>
                  {cameraError ? (
                    <div
                      style={{
                        padding: '24px',
                        textAlign: 'center',
                        backgroundColor: 'var(--color-surface-soft)',
                        borderRadius: 'var(--rounded-lg)',
                        border: '1px solid var(--color-hairline)'
                      }}
                    >
                      <AlertTriangle size={36} color="var(--color-warning)" style={{ margin: '0 auto 10px auto' }} />
                      <div style={{ fontWeight: 600, color: 'var(--color-ink)', marginBottom: '6px' }}>
                        Không thể kết nối trực tiếp đến Camera
                      </div>
                      <div style={{ fontSize: '13px', color: 'var(--color-muted)', marginBottom: '16px' }}>
                        {cameraError}
                      </div>
                      <div style={{ display: 'flex', justifyContent: 'center', gap: '10px', flexWrap: 'wrap' }}>
                        <button
                          type="button"
                          className="farmshift-btn farmshift-btn-mint"
                          onClick={() => {
                            if (cameraInputRef.current) cameraInputRef.current.click();
                          }}
                        >
                          <Smartphone size={15} /> Mở ứng dụng Máy ảnh trên máy
                        </button>
                        <button
                          type="button"
                          className="farmshift-btn farmshift-btn-secondary"
                          onClick={() => startCamera()}
                        >
                          <RefreshCw size={14} /> Thử lại
                        </button>
                      </div>
                    </div>
                  ) : (
                    <div>
                      {/* Video Viewfinder Container */}
                      <div
                        style={{
                          position: 'relative',
                          width: '100%',
                          height: '320px',
                          backgroundColor: '#000',
                          borderRadius: 'var(--rounded-lg)',
                          overflow: 'hidden',
                          display: 'flex',
                          alignItems: 'center',
                          justifyContent: 'center'
                        }}
                      >
                        <video
                          ref={handleVideoRef}
                          autoPlay
                          playsInline
                          muted
                          onLoadedMetadata={() => {
                            if (videoRef.current) {
                              videoRef.current.play().catch(() => {});
                            }
                          }}
                          style={{
                            width: '100%',
                            height: '100%',
                            objectFit: 'contain'
                          }}
                        />

                        {/* Viewfinder frame overlay for A4 alignment */}
                        <div
                          style={{
                            position: 'absolute',
                            top: '16px',
                            bottom: '16px',
                            left: '24px',
                            right: '24px',
                            border: '2px dashed rgba(255, 255, 255, 0.7)',
                            borderRadius: '8px',
                            pointerEvents: 'none',
                            display: 'flex',
                            alignItems: 'flex-start',
                            justifyContent: 'center',
                            paddingTop: '8px'
                          }}
                        >
                          <span
                            style={{
                              backgroundColor: 'rgba(0,0,0,0.65)',
                              color: '#fff',
                              fontSize: '12px',
                              padding: '4px 10px',
                              borderRadius: '4px',
                              fontWeight: 500
                            }}
                          >
                            Căn chỉnh hóa đơn A4 vào giữa khung hình
                          </span>
                        </div>

                        {isCameraStarting && (
                          <div style={{ position: 'absolute', color: '#fff', display: 'flex', alignItems: 'center', gap: '8px' }}>
                            <Loader2 size={24} className="farmshift-spinner" /> Đang khởi động camera...
                          </div>
                        )}
                      </div>

                      {/* Camera Action Toolbar */}
                      <div
                        style={{
                          display: 'flex',
                          alignItems: 'center',
                          justifyContent: 'space-between',
                          marginTop: '10px',
                          padding: '8px 12px',
                          backgroundColor: 'var(--color-surface-soft)',
                          borderRadius: 'var(--rounded-md)'
                        }}
                      >
                        <button
                          type="button"
                          className="farmshift-btn farmshift-btn-ghost"
                          onClick={() => {
                            if (cameraInputRef.current) cameraInputRef.current.click();
                          }}
                          title="Chụp bằng ứng dụng máy ảnh trên điện thoại / tablet"
                          style={{ fontSize: '13px', display: 'flex', alignItems: 'center', gap: '6px' }}
                        >
                          <Smartphone size={15} /> App máy ảnh
                        </button>

                        <button
                          type="button"
                          className="farmshift-btn farmshift-btn-mint"
                          onClick={handleCapturePhoto}
                          disabled={isCameraStarting}
                          style={{
                            padding: '9px 20px',
                            fontSize: '13px',
                            fontWeight: 600,
                            display: 'flex',
                            alignItems: 'center',
                            gap: '8px',
                            boxShadow: '0 2px 8px rgba(1, 151, 136, 0.3)'
                          }}
                        >
                          <Camera size={16} /> Chụp & Bóc tách ngay
                        </button>

                        <button
                          type="button"
                          className="farmshift-btn farmshift-btn-ghost"
                          onClick={handleSwitchFacing}
                          title="Đổi camera trước / sau"
                          style={{ fontSize: '13px', display: 'flex', alignItems: 'center', gap: '6px' }}
                        >
                          <RefreshCw size={15} /> Đổi camera
                        </button>
                      </div>
                    </div>
                  )}
                </div>
              )}

                            <div style={{ backgroundColor: 'var(--color-surface-soft)', padding: '14px', borderRadius: 'var(--rounded-md)', border: '1px solid var(--color-hairline)', fontSize: '13px' }}>
                <ul style={{ margin: '0 0 0 18px', padding: 0, color: 'var(--color-body)' }}>
                  <li>Nhận diện tên Nhà cung cấp, ngày lập đơn và số hóa đơn</li>
                  <li>Bóc tách bảng danh sách mặt hàng, số lượng bao/kg và đơn giá</li>
                  <li>Nhận diện tình trạng thanh toán (Trả sau, Thanh toán một phần, Hoàn tất)</li>
                  <li>Tự động điền dữ liệu vào form tạo đơn nhập và khớp tồn kho</li>
                </ul>
              </div>
            </div>
            <div className="farmshift-modal-footer">
              <button
                type="button"
                className="farmshift-btn farmshift-btn-secondary"
                disabled={ocrLoading}
                onClick={handleCloseOcrModal}
              >
                Đóng
              </button>
            </div>
          </div>
        </div>
      )}

      {/* ── Modal: Thêm / Sửa / Xóa Nhà cung cấp ──────────── */}
      {supplierModal && (
        <div
          className="farmshift-modal-backdrop"
          style={{ zIndex: 1200 }}
          onClick={(e) => {
            if (e.target === e.currentTarget && !isSupplierDirty) {
              setSupplierModal(null);
              setSupplierErrors({});
            }
          }}
        >
          <div className={`farmshift-modal ${styles.supplierModal}`} style={{ maxWidth: '600px' }} onClick={(e) => e.stopPropagation()}>
            <div className="farmshift-modal-header">
              <h3 className="farmshift-modal-title">
                {supplierModal.mode === 'create' ? 'Thêm mới Nhà cung cấp' : supplierModal.mode === 'edit' ? 'Chỉnh sửa Nhà cung cấp' : 'Xóa Nhà cung cấp'}
              </h3>
              <button
                onClick={() => {
                  setSupplierModal(null);
                  setSupplierErrors({});
                }}
                style={{ background: 'none', border: 'none', cursor: 'pointer' }}
              >
                ✕
              </button>
            </div>
            {supplierModal.mode === 'delete' ? (
              <form onSubmit={handleSaveSupplier}>
                <div className="farmshift-modal-body">
                  <p>Bạn có chắc chắn muốn xóa nhà cung cấp <strong>{supplierModal.item?.name}</strong>?</p>
                </div>
                <div className="farmshift-modal-footer">
                  <button
                    type="button"
                    className="farmshift-btn farmshift-btn-secondary"
                    onClick={() => {
                      setSupplierModal(null);
                      setSupplierErrors({});
                    }}
                  >
                    Hủy
                  </button>
                  <button type="submit" className="farmshift-btn farmshift-btn-danger">Xác nhận xóa</button>
                </div>
              </form>
            ) : (
              <form noValidate onSubmit={handleSaveSupplier}>
                <div className="farmshift-modal-body">
                  <div className="farmshift-form-group">
                    <label htmlFor="sup-name" className="farmshift-form-label">Tên nhà cung cấp *</label>
                    <input
                      id="sup-name"
                      type="text"
                      className={`farmshift-form-control ${supplierErrors.name ? 'has-error' : ''}`}
                      value={supplierForm.name}
                      onChange={(e) => {
                        setSupplierForm({ ...supplierForm, name: e.target.value });
                        if (supplierErrors.name) setSupplierErrors(prev => ({ ...prev, name: '' }));
                      }}
                      required
                    />
                    {supplierErrors.name && (
                      <div className="farmshift-field-error">
                        <AlertTriangle size={12} /> {supplierErrors.name}
                      </div>
                    )}
                  </div>
                  <div className={styles.supplierFormGrid} style={{ marginTop: '10px' }}>
                    <div className="farmshift-form-group">
                      <label htmlFor="sup-rep" className="farmshift-form-label">Người đại diện *</label>
                      <input
                        id="sup-rep"
                        type="text"
                        className={`farmshift-form-control ${supplierErrors.representative ? 'has-error' : ''}`}
                        value={supplierForm.representative}
                        onChange={(e) => {
                          setSupplierForm({ ...supplierForm, representative: e.target.value });
                          if (supplierErrors.representative) setSupplierErrors(prev => ({ ...prev, representative: '' }));
                        }}
                        required
                      />
                      {supplierErrors.representative && (
                        <div className="farmshift-field-error">
                          <AlertTriangle size={12} /> {supplierErrors.representative}
                        </div>
                      )}
                    </div>
                    <div className="farmshift-form-group">
                      <label htmlFor="sup-phone" className="farmshift-form-label">Số điện thoại *</label>
                      <input
                        id="sup-phone"
                        type="text"
                        placeholder="0912345678 hoặc 02838221133"
                        className={`farmshift-form-control ${supplierErrors.phone ? 'has-error' : ''}`}
                        value={supplierForm.phone}
                        onChange={(e) => {
                          setSupplierForm({ ...supplierForm, phone: e.target.value });
                          if (supplierErrors.phone) setSupplierErrors(prev => ({ ...prev, phone: '' }));
                        }}
                        required
                      />
                      {supplierErrors.phone && (
                        <div className="farmshift-field-error">
                          <AlertTriangle size={12} /> {supplierErrors.phone}
                        </div>
                      )}
                    </div>
                  </div>
                  <div className="farmshift-form-group" style={{ marginTop: '10px' }}>
                    <label htmlFor="sup-group" className="farmshift-form-label">Nhóm nhà cung cấp *</label>
                    <select
                      id="sup-group"
                      className={`farmshift-form-control ${supplierErrors.productTypeId ? 'has-error' : ''}`}
                      value={supplierForm.productTypeId || (productTypes[0]?.id ? String(productTypes[0].id) : '1')}
                      onChange={(e) => {
                        setSupplierForm({ ...supplierForm, productTypeId: e.target.value });
                        if (supplierErrors.productTypeId) setSupplierErrors(prev => ({ ...prev, productTypeId: '' }));
                      }}
                      required
                    >
                      {productTypes.length === 0 ? (
                        <option value="1">Thức ăn chăn nuôi (Mặc định)</option>
                      ) : (
                        productTypes.map(pt => (
                          <option key={pt.id} value={pt.id}>{pt.name}</option>
                        ))
                      )}
                    </select>
                    {supplierErrors.productTypeId && (
                      <div className="farmshift-field-error">
                        <AlertTriangle size={12} /> {supplierErrors.productTypeId}
                      </div>
                    )}
                  </div>
                  <div className={styles.supplierFormGrid} style={{ marginTop: '10px' }}>
                    <div className="farmshift-form-group">
                      <label htmlFor="sup-email" className="farmshift-form-label">Email liên hệ</label>
                      <input
                        id="sup-email"
                        type="email"
                        placeholder="contact@supplier.vn"
                        className={`farmshift-form-control ${supplierErrors.email ? 'has-error' : ''}`}
                        value={supplierForm.email || ''}
                        onChange={(e) => {
                          setSupplierForm({ ...supplierForm, email: e.target.value });
                          if (supplierErrors.email) setSupplierErrors(prev => ({ ...prev, email: '' }));
                        }}
                      />
                      {supplierErrors.email && (
                        <div className="farmshift-field-error">
                          <AlertTriangle size={12} /> {supplierErrors.email}
                        </div>
                      )}
                    </div>
                    <div className="farmshift-form-group">
                      <label htmlFor="sup-tax" className="farmshift-form-label">Mã số thuế</label>
                      <input
                        id="sup-tax"
                        type="text"
                        placeholder="0312345678"
                        className={`farmshift-form-control ${supplierErrors.taxCode ? 'has-error' : ''}`}
                        value={supplierForm.taxCode || ''}
                        onChange={(e) => {
                          setSupplierForm({ ...supplierForm, taxCode: e.target.value });
                          if (supplierErrors.taxCode) setSupplierErrors(prev => ({ ...prev, taxCode: '' }));
                        }}
                      />
                      {supplierErrors.taxCode && (
                        <div className="farmshift-field-error">
                          <AlertTriangle size={12} /> {supplierErrors.taxCode}
                        </div>
                      )}
                    </div>
                  </div>
                  <div className="farmshift-form-group" style={{ marginTop: '10px' }}>
                    <label htmlFor="sup-addr" className="farmshift-form-label">Địa chỉ</label>
                    <input
                      id="sup-addr"
                      type="text"
                      className="farmshift-form-control"
                      value={supplierForm.address}
                      onChange={(e) => setSupplierForm({ ...supplierForm, address: e.target.value })}
                    />
                  </div>
                  <div className="farmshift-form-group" style={{ marginTop: '10px' }}>
                    <label htmlFor="sup-note" className="farmshift-form-label">Ghi chú</label>
                    <input
                      id="sup-note"
                      type="text"
                      className="farmshift-form-control"
                      value={supplierForm.note}
                      onChange={(e) => setSupplierForm({ ...supplierForm, note: e.target.value })}
                    />
                  </div>
                  <div className="farmshift-form-group" style={{ marginTop: '12px' }}>
                    <label className="farmshift-form-label" style={{ display: 'flex', alignItems: 'center', gap: '6px' }}>
                      <Tag size={14} color="var(--color-primary)" /> Gắn thẻ Tag phân loại Nhà cung cấp
                    </label>
                    <div style={{ display: 'flex', gap: '6px', flexWrap: 'wrap', marginTop: '6px' }}>
                      {tags.length === 0 ? (
                        <div style={{ fontSize: '12px', color: 'var(--color-muted)' }}>
                          Chưa có thẻ tag nào. Tạo thêm thẻ tại tab <strong>Thẻ Tags phân loại</strong>.
                        </div>
                      ) : (
                        tags.map(t => {
                          const isSelected = (supplierForm.tagIds || []).includes(t.id);
                          return (
                            <button
                              key={t.id}
                              type="button"
                              onClick={() => {
                                const current = supplierForm.tagIds || [];
                                const updated = isSelected ? current.filter(id => id !== t.id) : [...current, t.id];
                                setSupplierForm({ ...supplierForm, tagIds: updated });
                              }}
                              style={{
                                display: 'inline-flex',
                                alignItems: 'center',
                                gap: '6px',
                                fontSize: '12px',
                                padding: '4px 10px',
                                borderRadius: '16px',
                                border: `1.5px solid ${isSelected ? t.color || 'var(--color-primary)' : 'var(--color-hairline)'}`,
                                backgroundColor: isSelected ? `${t.color || '#019788'}18` : 'var(--color-surface-soft)',
                                color: isSelected ? (t.color || 'var(--color-primary)') : 'var(--color-ink)',
                                fontWeight: isSelected ? 600 : 400,
                                cursor: 'pointer',
                                transition: 'all 0.15s ease'
                              }}
                            >
                              <span style={{ width: '8px', height: '8px', borderRadius: '50%', backgroundColor: t.color || '#019788' }} />
                              {t.name}
                              {isSelected && <span style={{ fontSize: '11px', marginLeft: '2px' }}>✓</span>}
                            </button>
                          );
                        })
                      )}
                    </div>
                  </div>
                </div>
                <div className="farmshift-modal-footer">
                  <button type="button" className="farmshift-btn farmshift-btn-secondary" onClick={() => setSupplierModal(null)}>Hủy</button>
                  <button type="submit" className="farmshift-btn farmshift-btn-mint">Lưu thông tin</button>
                </div>
              </form>
            )}
          </div>
        </div>
      )}

      {/* ── Modal: Thêm / Sửa / Xóa Thẻ Tag ─────────────── */}
      {tagModal && (
        <div
          className="farmshift-modal-backdrop"
          onClick={(e) => {
            if (e.target === e.currentTarget && !isTagDirty) {
              setTagModal(null);
              setTagErrors({});
            }
          }}
        >
          <div className="farmshift-modal" style={{ maxWidth: '480px' }} onClick={(e) => e.stopPropagation()}>
            <div className="farmshift-modal-header">
              <h3 className="farmshift-modal-title">
                {tagModal.mode === 'create' ? 'Thêm mới Thẻ Tag' : tagModal.mode === 'edit' ? 'Chỉnh sửa Thẻ Tag' : 'Xóa Thẻ Tag'}
              </h3>
              <button
                onClick={() => {
                  setTagModal(null);
                  setTagErrors({});
                }}
                style={{ background: 'none', border: 'none', cursor: 'pointer' }}
              >
                ✕
              </button>
            </div>
            {tagModal.mode === 'delete' ? (
              <form onSubmit={handleSaveTag}>
                <div className="farmshift-modal-body">
                  <p>Bạn có chắc chắn muốn xóa thẻ tag <strong>{tagModal.item?.name}</strong>?</p>
                </div>
                <div className="farmshift-modal-footer">
                  <button
                    type="button"
                    className="farmshift-btn farmshift-btn-secondary"
                    onClick={() => {
                      setTagModal(null);
                      setTagErrors({});
                    }}
                  >
                    Hủy
                  </button>
                  <button type="submit" className="farmshift-btn farmshift-btn-danger">Xác nhận xóa</button>
                </div>
              </form>
            ) : (
              <form noValidate onSubmit={handleSaveTag}>
                <div className="farmshift-modal-body">
                  <div className="farmshift-form-group">
                    <label htmlFor="tag-name" className="farmshift-form-label">Tên thẻ Tag *</label>
                    <input
                      id="tag-name"
                      type="text"
                      className={`farmshift-form-control ${tagErrors.name ? 'has-error' : ''}`}
                      placeholder="Cám Giai đoạn 1 (Úm)..."
                      value={tagForm.name}
                      onChange={(e) => {
                        setTagForm({ ...tagForm, name: e.target.value });
                        if (tagErrors.name) setTagErrors(prev => ({ ...prev, name: '' }));
                      }}
                      required
                    />
                    {tagErrors.name && (
                      <div className="farmshift-field-error">
                        <AlertTriangle size={12} /> {tagErrors.name}
                      </div>
                    )}
                  </div>
                  <div className="farmshift-form-group" style={{ marginTop: '10px' }}>
                    <label htmlFor="tag-color" className="farmshift-form-label">Màu sắc nhận diện *</label>
                    <div style={{ display: 'flex', gap: '8px', alignItems: 'center' }}>
                      <input
                        type="color"
                        value={tagForm.color}
                        onChange={(e) => {
                          setTagForm({ ...tagForm, color: e.target.value });
                          if (tagErrors.color) setTagErrors(prev => ({ ...prev, color: '' }));
                        }}
                        style={{ width: '40px', height: '36px', padding: 0, border: 'none', cursor: 'pointer', borderRadius: '4px' }}
                      />
                      <input
                        id="tag-color"
                        type="text"
                        className={`farmshift-form-control ${tagErrors.color ? 'has-error' : ''}`}
                        value={tagForm.color}
                        onChange={(e) => {
                          setTagForm({ ...tagForm, color: e.target.value });
                          if (tagErrors.color) setTagErrors(prev => ({ ...prev, color: '' }));
                        }}
                        style={{ fontFamily: 'monospace' }}
                      />
                    </div>
                    {tagErrors.color && (
                      <div className="farmshift-field-error">
                        <AlertTriangle size={12} /> {tagErrors.color}
                      </div>
                    )}
                  </div>
                  <div className="farmshift-form-group" style={{ marginTop: '10px' }}>
                    <label htmlFor="tag-desc" className="farmshift-form-label">Mô tả</label>
                    <input
                      id="tag-desc"
                      type="text"
                      className="farmshift-form-control"
                      placeholder="Ghi chú thêm về mục đích của tag..."
                      value={tagForm.description}
                      onChange={(e) => setTagForm({ ...tagForm, description: e.target.value })}
                    />
                  </div>
                </div>
                <div className="farmshift-modal-footer">
                  <button
                    type="button"
                    className="farmshift-btn farmshift-btn-secondary"
                    onClick={() => {
                      setTagModal(null);
                      setTagErrors({});
                    }}
                  >
                    Hủy
                  </button>
                  <button type="submit" className="farmshift-btn farmshift-btn-mint">Lưu thẻ Tag</button>
                </div>
              </form>
            )}
          </div>
        </div>
      )}
      {/* ── Modal: Chi tiết Nhà cung cấp & Sổ nợ (FIN-10 / FIN-18) ─ */}
      {supplierDetailModal && (() => {
        const { supplier, history, loading: histLoading } = supplierDetailModal;
        const ledger = Array.isArray(history?.ledger) ? history.ledger : [];
        const supInvoices = Array.isArray(history?.invoices) ? history.invoices : [];
        return (
          <div
            className="farmshift-modal-backdrop"
            style={{ zIndex: 1150 }}
            onClick={(e) => { if (e.target === e.currentTarget) setSupplierDetailModal(null); }}
          >
            <div className="farmshift-modal" style={{ maxWidth: '820px' }} onClick={(e) => e.stopPropagation()}>
              <div className="farmshift-modal-header" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <h3 className="farmshift-modal-title">Hồ sơ & Sổ công nợ: {history?.supplierName || supplier?.name}</h3>
                <button
                  type="button"
                  onClick={() => setSupplierDetailModal(null)}
                  style={{ background: 'none', border: 'none', cursor: 'pointer', fontSize: '16px' }}
                  aria-label="Đóng hồ sơ nhà cung cấp"
                >
                  ✕
                </button>
              </div>
              <div className="farmshift-modal-body" style={{ maxHeight: '72vh', overflowY: 'auto' }}>
                <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(210px, 1fr))', gap: '10px', marginBottom: '16px', padding: '12px 14px', borderRadius: '10px', backgroundColor: 'var(--color-surface-soft)', border: '1px solid var(--color-hairline)', fontSize: '13px' }}>
                  <div><span style={{ color: 'var(--color-muted)' }}>Người đại diện:</span> <strong>{history?.representative || supplier?.representative || '—'}</strong></div>
                  <div><span style={{ color: 'var(--color-muted)' }}>Số điện thoại:</span> <strong>{history?.phone || supplier?.phone || '—'}</strong></div>
                  <div><span style={{ color: 'var(--color-muted)' }}>Email:</span> <strong>{history?.email || '—'}</strong></div>
                  <div><span style={{ color: 'var(--color-muted)' }}>Mã số thuế:</span> <strong>{history?.taxCode || '—'}</strong></div>
                  <div><span style={{ color: 'var(--color-muted)' }}>Địa chỉ:</span> <strong>{history?.address || '—'}</strong></div>
                  <div><span style={{ color: 'var(--color-muted)' }}>Ngân hàng:</span> <strong>{history?.bankName ? `${history.bankName}${history.bankAccount ? ` - ${history.bankAccount}` : ''}` : '—'}</strong></div>
                  <div><span style={{ color: 'var(--color-muted)' }}>Chính sách TT:</span> <strong>{history?.paymentPolicy || 'Trả theo đơn'}</strong></div>
                  <div><span style={{ color: 'var(--color-muted)' }}>Nhóm hàng:</span> <strong>{history?.productTypeName || supplier?.productTypeName || '—'}</strong></div>
                </div>

                <div style={{ display: 'grid', gridTemplateColumns: 'repeat(3, 1fr)', gap: '12px', marginBottom: '16px' }}>
                  <div className="farmshift-card" style={{ margin: 0, padding: '12px 14px' }}>
                    <div style={{ fontSize: '12px', color: 'var(--color-muted)' }}>TỔNG NHẬP LŨY KẾ</div>
                    <strong style={{ fontSize: '17px', color: 'var(--color-ink)' }}>{Number(history?.totalPurchased || 0).toLocaleString('vi-VN')} đ</strong>
                  </div>
                  <div className="farmshift-card" style={{ margin: 0, padding: '12px 14px' }}>
                    <div style={{ fontSize: '12px', color: 'var(--color-muted)' }}>ĐÃ THANH TOÁN</div>
                    <strong style={{ fontSize: '17px', color: '#0b7a5c' }}>{Number(history?.totalPaid || 0).toLocaleString('vi-VN')} đ</strong>
                  </div>
                  <div className="farmshift-card" style={{ margin: 0, padding: '12px 14px' }}>
                    <div style={{ fontSize: '12px', color: 'var(--color-muted)' }}>DƯ NỢ HIỆN TẠI</div>
                    <strong style={{ fontSize: '17px', color: Number(history?.currentDebt || 0) > 0 ? '#c63030' : '#0b7a5c' }}>{Number(history?.currentDebt || 0).toLocaleString('vi-VN')} đ</strong>
                  </div>
                </div>

                <h4 style={{ margin: '0 0 8px', fontSize: '14px', color: 'var(--color-ink)' }}>
                  Lịch sử phát sinh công nợ & thanh toán {histLoading ? '(đang cập nhật...)' : ''}
                </h4>
                <div className="farmshift-table-container" style={{ border: '1px solid var(--color-hairline)', borderRadius: '8px', marginBottom: '16px' }}>
                  <table className="farmshift-table" style={{ fontSize: '13px', margin: 0 }}>
                    <thead>
                      <tr>
                        <th>Ngày</th>
                        <th>Chứng từ</th>
                        <th>Diễn giải</th>
                        <th>Phát sinh (+)</th>
                        <th>Thanh toán (-)</th>
                        <th>Dư nợ</th>
                      </tr>
                    </thead>
                    <tbody>
                      {!ledger.length ? (
                        <tr><td colSpan={6} style={{ textAlign: 'center', padding: '18px', color: 'var(--color-muted)' }}>Chưa có lịch sử phát sinh công nợ.</td></tr>
                      ) : ledger.map((entry, idx) => (
                        <tr key={`${entry.referenceCode}-${idx}`}>
                          <td>{entry.date ? String(entry.date).split('-').reverse().join('/') : '—'}</td>
                          <td><strong>{entry.referenceCode || '—'}</strong></td>
                          <td>{entry.description}</td>
                          <td>{Number(entry.debitAmount || 0) > 0 ? `${Number(entry.debitAmount).toLocaleString('vi-VN')} đ` : '—'}</td>
                          <td style={{ color: '#0b7a5c' }}>{Number(entry.creditAmount || 0) > 0 ? `${Number(entry.creditAmount).toLocaleString('vi-VN')} đ` : '—'}</td>
                          <td><strong>{Number(entry.runningBalance || 0).toLocaleString('vi-VN')} đ</strong></td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>

                {supInvoices.length > 0 && (
                  <>
                    <h4 style={{ margin: '0 0 8px', fontSize: '14px', color: 'var(--color-ink)' }}>Danh sách hóa đơn của nhà cung cấp ({supInvoices.length})</h4>
                    <div className="farmshift-table-container" style={{ border: '1px solid var(--color-hairline)', borderRadius: '8px' }}>
                      <table className="farmshift-table" style={{ fontSize: '13px', margin: 0 }}>
                        <thead>
                          <tr>
                            <th>Mã đơn</th>
                            <th>Ngày</th>
                            <th>Tổng tiền</th>
                            <th>Đã trả</th>
                            <th>Còn nợ</th>
                            <th>Trạng thái</th>
                          </tr>
                        </thead>
                        <tbody>
                          {supInvoices.map(inv => (
                            <tr key={inv.id}>
                              <td><strong>{inv.code}</strong></td>
                              <td>{inv.date ? String(inv.date).split('-').reverse().join('/') : '—'}</td>
                              <td>{Number(inv.totalAmount || 0).toLocaleString('vi-VN')} đ</td>
                              <td style={{ color: '#0b7a5c' }}>{Number(inv.paidAmount || 0).toLocaleString('vi-VN')} đ</td>
                              <td style={{ color: Number(inv.debtAmount || 0) > 0 ? '#c63030' : 'var(--color-muted)' }}>
                                <strong>{Number(inv.debtAmount || 0).toLocaleString('vi-VN')} đ</strong>
                              </td>
                              <td>{inv.paymentStatus}</td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  </>
                )}
              </div>
              <div className="farmshift-modal-footer">
                <button type="button" className="farmshift-btn farmshift-btn-secondary" onClick={() => setSupplierDetailModal(null)}>
                  Đóng
                </button>
              </div>
            </div>
          </div>
        );
      })()}

      {/* Printable A4 Voucher rendered for browser print dialog */}
      {selectedOrder && (
        <PrintablePurchaseVoucher order={selectedOrder} />
      )}
    </FarmShiftLayout>
  );
};
