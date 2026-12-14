# Reference: Công thức Nghiệp vụ & Quy tắc Miền FarmShift

> **Đối chiếu 14/12/2026; kiểm kê bảng và giới hạn hiện tại ở source-inventory.md/context-sync-status.md.**
> **Tài liệu tra cứu nhanh** đối chiếu trực tiếp từ [CycleService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/CycleService.java), [ReportService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ReportService.java), [DailyPlanService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/DailyPlanService.java), [PurchaseService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/PurchaseService.java), [InternalStockService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/InternalStockService.java), [AreaWarehouseService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/AreaWarehouseService.java) và [InternalStockAndBatchHandler.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ai/handler/InternalStockAndBatchHandler.java).

---

## 1. Quản lý Lô Tồn kho & Giá Bình quân Gia quyền

### 1.1. Mô hình Dữ liệu Thực tế trên `inventory_items`
- [InventoryLotSchemaUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/InventoryLotSchemaUpgrade.java) đã xóa ràng buộc cũ `uq_inventory_warehouse_product`. Hệ thống **không dùng bảng `inventory_batches` riêng** và **đã loại bỏ hoàn toàn** `expiry_date`, `lot_number`, `min_stock`.
- Bảng `inventory_items` lưu **mỗi đợt nhập là 1 dòng** với các cột cốt lõi:
  - `purchase_invoice_item_id` (`UNIQUE`): gắn trực tiếp tới dòng hàng trong `purchase_invoice_items`.
  - `price`: `NUMERIC(19,2)` (đơn giá riêng của từng đợt nhập).
  - `stock`: `NUMERIC(19,6)` (số lượng tồn khả dụng hiện tại).
  - `created_at`: timestamp dùng cho thứ tự xuất FIFO (`OrderByCreatedAtAscIdAsc`).
- **Mã lô hiển thị trên Trợ lý AI (`InternalStockAndBatchHandler.formatBatchCode`):**
  - Định dạng **`#<yyyyMMdd-HHmm>`** từ `InventoryItem.createdAt` (ví dụ `Cám Higro 01 #20261117-0830`).
- **Kho nhận hóa đơn:** Khi nhập, mỗi dòng được ghi `purchase_invoice_items.warehouse_id`: ưu tiên kho chỉ định, nếu chưa chọn thì dùng Kho tổng cấu hình (`is_general = TRUE`). Form OCR hoặc bước xác nhận chọn kho hiện có qua `{items: [{itemId, warehouseId}]}`; backend không đoán theo tên, lấy kho đầu tiên hoặc tự tạo kho. Nháp được phép chưa có kho; đổi Kho tổng không di chuyển dữ liệu đã nhập.
- **Quy tắc ghi kho:**
  - `PurchaseService.increaseStockForInvoice`: Dòng danh mục chưa từng nhập kho (`purchase_invoice_item_id IS NULL AND stock = 0`) được tận dụng cho đợt nhập đầu tiên; mọi đợt nhập tiếp theo **luôn tạo dòng `InventoryItem` mới** (kể cả khi trùng đơn giá).
  - `InventoryItemService.save` (tạo/sửa danh mục thủ công): Vẫn kiểm tra `existsByWarehouse_IdAndProduct_IdAndIdNotAndDeletedFalse` để chống tạo trùng danh mục thủ công chưa xóa trong cùng 1 kho (`INVENTORY_DUPLICATE`). Lô đã xóa không ngăn tạo lại hàng.

### 1.2. Công thức Giá Bình quân Gia quyền (`Weighted Average Cost`) & FIFO
- **Giá Bình quân Gia quyền** (dùng khi tra cứu tồn kho & giá TB trong `InternalStockAndBatchHandler` và thống kê giá trị kho):
  $$\text{Weighted Avg Price} = \operatorname{ROUND}\!\left(\frac{\sum_{i} \left(\text{stock}_i \times \text{price}_i\right)}{\sum_{i} \text{stock}_i},\ 0,\ \texttt{HALF\_UP}\right) \quad (\text{nếu } \sum \text{stock}_i > 0,\ \text{ngược lại } 0)$$
- **Hiển thị Kho:** `InventoryItemService.list` trả `averagePrice` theo công thức tồn còn lại trên cho từng nhóm kho/sản phẩm/đơn vị; lô hết tồn không góp vào bình quân. Xóa lô hết tồn đặt `deleted=TRUE`, giữ ID/FK/FIFO; hoàn kho qua `returnStock` tự hiện lại.
- **Trừ kho FIFO & Hoàn tác 1:1 (`DailyPlanService`):**
  1. Dò danh sách lô cùng `(warehouse_id, product_id, unit_id)` sắp xếp theo `(createdAt ASC, id ASC)`.
  2. Trừ từng lô qua `InventoryItemRepository.takeStock(item.getId(), take)` (`UPDATE inventory_items SET stock = stock - :qty WHERE id = :id AND stock >= :qty`). Nếu trả về `0` $\rightarrow$ ném `STOCK_NOT_ENOUGH` (`MSG27`) hoặc `STOCK_CHANGED`.
  3. Lưu từng phần phân bổ vào `daily_stock_allocations` (`item_id`, `quantity`), tính tổng chi phí theo giá gốc từng lô:
     $$\text{Cost} = \operatorname{ROUND}\!\left(\sum_{i} \left(\text{take}_i \times \text{price}_i\right),\ 0,\ \texttt{HALF\_UP}\right)$$
  4. Khi `undo()`, hoàn trả đúng từng dòng phân bổ bằng `returnStock(allocation.item.id, allocation.quantity)`.

---

## 2. Luồng Liên kết `Khu nuôi -> Kho hàng` & `Khu/Chuồng -> Công nhân`

```mermaid
flowchart LR
    Area["Khu nuôi (farm_areas)"] -->|"farm_area_warehouses (N-N)"| Wh["Kho cám (FEED) & Kho thuốc (MEDICINE)"]
    Area -->|"1-N"| Barn["Chuồng nuôi (barns)"]
    Area -->|"farm_area_workers (N-N)"| Worker["Công nhân phụ trách"]
    Barn -.->|"workers_override = FALSE/NULL\nKế thừa từ Khu nuôi"| Worker
    Barn -->|"workers_override = TRUE\nDanh sách riêng (barn_workers)"| Worker
    Worker -.->|"DailyStockSources\nTự động giải quyết kho của Khu"| Wh
```

1. **Liên kết Kho theo Khu nuôi ([AreaWarehouseService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/AreaWarehouseService.java)):**
   - Khi tạo/sửa `FarmArea`, chủ trại có thể chọn sẵn các kho (`warehouseIds`) vào `farm_area_warehouses` (hỗ trợ nhiều Khu **dùng chung kho**).
   - Nếu không chọn kho có sẵn, hệ thống tự động tạo cặp kho riêng theo tên Khu: **`Kho cám <Tên khu>`** (`kind = 'FEED'`) và **`Kho thuốc <Tên khu>`** (`kind = 'MEDICINE'`).
   - Khi đổi tên Khu: chỉ tự đổi tên kho nếu kho đó chưa dùng chung cho khu khác. Khi xóa Khu: gỡ liên kết trong `farm_area_warehouses`; kho trống & không dùng chung thì xóa, kho đã có tồn/sản phẩm/phiếu hoặc đang dùng chung thì giữ lại.
2. **Kế thừa Công nhân & Giải quyết Kho Xuất (`BarnResponsibilityService`, `DailyStockSources`):**
   - Chuồng có `workers_override = FALSE` (hoặc `NULL`) tự động kế thừa công nhân của Khu (`farm_area_workers`); khi bật `workers_override = TRUE` mới đọc riêng từ `barn_workers`.
   - Công nhân phụ trách Khu/Chuồng **tự động được phép** xác nhận việc và trừ kho cám/thuốc thuộc Khu đó (`DailyStockSources` đối chiếu tên sản phẩm NFC + `UsageUnit`), không cần bước gán thủ công công nhân vào từng kho.

---

## 3. Công thức KPI Sinh học, Giá thành & Backtest Lứa nuôi

### 3.1. Công thức Cốt lõi ([CycleService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/CycleService.java) & [ReportService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ReportService.java))
- **Sinh khối hiện có:**
  $$\text{Biomass (kg)} = \operatorname{ROUND}\!\left(\text{AvgWeightKg} \times \text{CurrentLiveQty},\ 1,\ \texttt{HALF\_UP}\right)$$
- **Tăng trọng thuần:**
  $$\text{Gain (kg)} = \text{RawBiomass} + \text{OutWeightKg} - \text{ImportWeightKg} - \text{TransferInWeightKg} + \text{CarriedGainKg}$$
  *(Trong đó $\text{OutWeightKg} = \text{HarvestedWeightKg} + \text{CullWeightKg} + \text{TransferOutWeightKg}$).*
- **Hệ số Chuyển đổi Thức ăn (`FCR`):**
  $$\text{FCR} = \operatorname{ROUND}\!\left(\frac{\text{FeedConsumedKg}}{\text{Gain}},\ 2,\ \texttt{HALF\_UP}\right) \quad (\text{null nếu } \text{Gain} \le 0 \text{ hoặc } \text{FeedConsumedKg} \le 0)$$
- **Tăng trọng bình quân ngày (`ADG`, g/con/ngày):**
  $$\text{ADG} = \operatorname{ROUND}\!\left(\frac{\max\!\left(0,\ \text{AvgWeightKg} - \text{InitialAvgWeightKg}\right) \times 1000}{\text{AgeDays}},\ 1,\ \texttt{HALF\_UP}\right)$$
- **Tỷ lệ Hao hụt & Tỷ lệ Sống (`%`):**
  $$\text{LossRate} = \operatorname{ROUND}\!\left(\frac{(\text{Deaths} + \text{Culls}) \times 100}{\text{SurvivalBase}},\ 2,\ \texttt{HALF\_UP}\right), \qquad \text{SurvivalRate} = \frac{(\text{SurvivalBase} - \text{Loss}) \times 100}{\text{SurvivalBase}}$$
- **Tổng Chi phí Lứa & Giá vốn/kg:**
  $$\text{TotalCost} = \text{ChickCost} + \text{FeedCost} + \text{MedicineCost} + \text{OtherDirectCost}$$
  *(Bỏ qua `ELECTRICITY`, `WATER`, `LABOR` vì `countsInCycleCost() == false`).*
  $$\text{CostPerKg} = \operatorname{ROUND}\!\left(\frac{\text{TotalCost}}{\text{BiomassKg} + \text{HarvestedWeightKg}},\ 0,\ \texttt{HALF\_UP}\right)$$

### 3.2. Định mức Chuẩn & Ngưỡng Sai lệch Theo Ngày Tuổi
- **Bảng mẫu tiêu chuẩn 3 giai đoạn trong [BreedingSettingsView.jsx](../../frontendFarmShift/src/features/farmshift/BreedingSettingsView.jsx) (`MT001` – `MT004`) & `FarmingProgram`:**

| Giai đoạn ngày tuổi | Giống tham chiếu | Trọng lượng mục tiêu | Tiêu thụ / con / ngày | FCR chuẩn mục tiêu |
| :--- | :--- | :--- | :--- | :--- |
| **Úm (1 – 21 ngày)** | `Gà Mía thương phẩm` (`MT001`) | `0.45 kg` | `35 g` | `1.25` |
| **Sinh trưởng / Phát triển (22 – 50 ngày)** | `Gà Mía thương phẩm` (`MT002`) | `1.40 kg` | `85 g` | `1.80` |
| **Vỗ béo (> 50 ngày: 51 – 75 ngày)** | `Gà J-Dabaco thương phẩm` (`MT003`) | `2.35 kg` | `125 g` | `2.10` |
| **Nuôi dài ngày thả đồi (45 – 90 ngày)** | `Gà Ta Lạc Thủy thả đồi` (`MT004`) | `2.10 kg` | `110 g` | `2.35` |

- **Ngưỡng sai lệch Phiếu việc (`DailyPlanService`):** Cám **`±10%`** (`FEED_TOLERANCE = 0.10`), Thuốc & Vắc-xin **`±1%`** (`DOSE_TOLERANCE = 0.01`). Vượt ngưỡng phải nhập `note` lý do (`DAILY_TASK_NOTE_REQUIRED`).
- **Tách/chuyển đàn (`FlockService.transfer` + `CycleService.carryWithFlock`):** Tách sang chuồng trống tự mở lứa mới giữ nguyên `hatch_date`, cộng dồn `carried_days` và chia tỷ lệ `moved / currentQuantity` (`scale 3 HALF_UP`) cho `carried_feed_kg`, `carried_feed_cost`, `carried_gain_kg` và `cycle_carried_expenses`.
- **Nhập đàn cùng lứa:** Không được cách ngày nhập con giống đầu tiên quá **3 ngày** (`MAX_IMPORT_SPREAD_DAYS = 3`). Khi ngày hiện tại (Asia/Bangkok) đã qua ngày nhập mua đầu tiên + 3 ngày, khóa nhập thêm đàn ở UI và API (`FLOCK_IMPORT_CLOSED`), kể cả chọn ngày nhập cũ. Ngày đầu + 3 còn được nhập; chưa có đàn mua thì chưa tính hạn; đàn mua đã lưu trữ vẫn giữ mốc đầu tiên.
- **Backtest Báo cáo (`[from, to]`):** Dữ liệu phát sinh lọc theo `[from, to]`; tồn đàn tại `effectiveTo = min(to, cycleEndDateOrToday)` tính lùi bằng `futureQtyDelta` trên `Flock.quantity` và tách rõ `realizedProfit` (lứa `CLOSED`) với `wipCost`/`wipRevenue` (lứa `ACTIVE`).

### 3.3. Lịch chăm sóc 90 ngày theo yêu cầu trang trại (đầu vào xây seed, chưa phải dữ liệu đã nạp)

#### A. Định mức Cám 3 Giai đoạn (tính trên 1.000 con)
| Giai đoạn | Khoảng ngày tuổi | Loại cám / Ghi chú | Định mức thực tế | Số cữ cho ăn / ngày |
| :--- | :--- | :--- | :--- | :--- |
| **Giai đoạn 1** | Ngày 1 – 30 | Cám mảnh | `30 bao / 1.000 con / 30 ngày` | **4 cữ/ngày** (sáng, trưa, chiều, tối) |
| **Giai đoạn 2** | Ngày 31 – 60 | Cám phát triển | `100 bao / 1.000 con / 30 ngày` | **3 cữ/ngày** (sáng, trưa, tối) |
| **Giai đoạn 3** | Ngày 61 – 90 | Cám vỗ béo *(ghi chú nguồn tin nhắn gốc đánh nhầm thành "gđ 4")* | `130 bao / 1.000 con / 30 ngày` | **2 cữ/ngày** (sáng, tối) |

#### B. Lịch Uống thuốc, Men tiêu hóa & Thuốc bổ (Định hướng thay thế tab Nhiệt độ)
| Khoảng ngày tuổi | Phương thức cấp | Nội dung thuốc / Bổ sung | Định lượng chuẩn |
| :--- | :--- | :--- | :--- |
| **Ngày 1 – 7** | Uống bằng **bình xách tay** *(gà nhỏ chưa dùng hệ thống uống tự động)* | Thuốc úm | `0,5 gói / 1.000 con` |
| **Ngày 7 – 15** | Pha vào bình xách tay | Men tiêu hóa hằng ngày | `TBD — chờ xác nhận thêm` |
| **Ngày 15 – 60** | Hằng ngày | Duy trì men tiêu hóa + bổ thận, gan, vitamin, các loại thuốc bổ | `TBD — chờ xác nhận thêm` |
| **Từ ngày 75 trở đi** | Bổ sung | Sâm kích lườn | `TBD — chờ xác nhận thêm` |

#### C. Lịch Vắc-xin & Thủ thuật Chăm sóc Chuẩn (90 ngày)
| Ngày tuổi | Công việc / Loại vắc-xin | Ghi chú |
| :--- | :--- | :--- |
| **Ngày 3** | Vắc-xin 3 chủng: Thận, IB, Newcastle/Lasota *(tin nhắn gốc: "new net sơn")*, Viêm phế quản | Đợt vắc-xin đầu chu kỳ |
| **Ngày 8** | Vắc-xin Gumboro | — |
| **Ngày 12** | Vắc-xin Đậu gà | — |
| **Ngày 16** | Vắc-xin IB lần 2 + **Làm mỏ lần 1** | Kết hợp thủ thuật làm mỏ |
| **Ngày 21** | Nhắc lại Gumboro | — |
| **Ngày 28** | Vắc-xin ILT | — |
| **Ngày 35** | Tiêm Cúm gia cầm | — |
| **Ngày 45** | **Làm mỏ lại (lần 2)** | Thủ thuật chăm sóc |
| **Ngày 70** | Nhắc lại Newcastle + Cúm | — |

- Xóa kho (OWNER): chuyển nguyên các dòng inventory sang Kho tổng, không gộp lô/đổi giá/tồn/ID. Chuyển liên kết khu, đánh dấu warehouse.deleted; chứng từ giữ FK cũ và undo trả đúng ID lô ở kho nhận. Xóa chính Kho tổng phải chọn kho thay thế; thao tác nguyên tử, lặp lại không chuyển tiếp lần nữa.


## 4. Cám nguyên bao, chương trình và bệnh án

- FarmingProgramStep FEED.quantity là g/con/ngày. BAGS_PER_1000_BIRDS giữ bags_per_1000_birds và bag_weight_kg để round-trip định mức gốc. Số cữ chia đều và làm tròn 3 số theo DailyPlanService, không tự dùng tỷ lệ 35/30/35 từ seed cũ nếu service chia đều.
- Daily task group key dùng category + I<inventoryItemId> khi step có item, hoặc N<tên chuẩn hóa>; cám thêm :M<cữ>. Thay generator phải khớp task key để không mất trạng thái done.
- Kho trừ nguyên bao khi cám lẻ thiếu; CycleOpenedFeed giữ remaining_kg/remaining_value theo cycle/product. DailyTaskLog giữ opened_bags_kg/cost, actual/cost và allocations; FeedRecord phản ánh kg thực ăn. Undo phải cân đối cả bao, phần dư và chi phí, không chỉ cộng stock.
- DRINKING_MEDICINE, MEDICINE, VACCINE dùng UsageMath/UsageUnit và basis theo unit. Thiếu quantity/đơn vị rõ thì kế hoạch unknown; seed không được giả liều hoặc ghi đã dùng cho bước chưa xác nhận.
- CARE_PROCEDURE cho làm mỏ; WORK/TEMPERATURE chỉ đọc legacy, không tái tạo tab chương trình cũ. Routine qua BarnRoutineTaskCatalog/barn_routine_task_checks, giao thêm qua work_tasks/work_task_checks.
- Bệnh án cycle_diseases/treatment_logs có allocations riêng và expense liên kết; deleteTreatment hoàn đúng lô. Close workflow kiểm tra ngày cuối và xử lý cám dư/bệnh, không chỉ đổi trạng thái.

## 5. Xuất bán nhiều dòng

SalesOrderRequest nhận items 1–100, cycleId (alias batchId), flockId tùy chọn; SalesOrderLine là JSONB record, không phải bảng. total_weight scale=3; tổng con/kg/tiền từ từng dòng, unitPrice tổng là bình quân tương thích. Các dòng phải chung lứa và kiểm tra tồn cộng dồn trước khi ghi.

Không flockId thì phân bổ các đàn ACTIVE theo importDate/id; có flockId chỉ trừ đúng đàn. Cặp maleQuantity/femaleQuantity phải đủ, không âm và cộng bằng quantity. Cả lứa có phân loại chỉ dùng MALE/FEMALE tương ứng, không mượn MIXED; OCR thiếu cặp phải chọn nguồn đàn rõ. Giữ tương thích đơn cũ không items.

Mỗi movement lưu sales_order_id, giá từng dòng và trọng lượng phân bổ tổng khớp dòng; order.movement_id trỏ phần đầu để tương thích. Update hoàn tất cả allocations, có fallback movement_id với đơn cũ, rồi lập kế hoạch mới cùng transaction. Đối soát customer.total_bought/debt với invoice totals/paid.

**Giới hạn đã phát hiện:** normalization nhiều dòng có thể làm mất flockId cấp đơn khi cycleId null; auto-close khi bán hết bỏ qua close workflow. Đây là lỗi review chưa sửa, không phải quy tắc cho generator học theo. Xem context-sync-status.md.

## 6. Seed và số liệu minh họa

Seed/scripts đã xây lại snapshot 01/09–14/12/2026 theo 2 khu (`Khu Gà Mía`, `Khu Gà Hồ`)/5 chuồng: Mía 1 (90 ngày, 790 con), Mía 2 (4 ngày, 1.000 con), Hồ 1 (1 ngày, 1.000 con), Hồ 2 đã đóng và Hồ 3 trống; 5 tài khoản (1 OWNER `Miền Bính`, 1 ACCOUNTANT, 3 WORKER). Xem PHẦN 12 docs/database.md và chạy generator --check trước khi cập nhật tiếp. Liều thuốc/vắc-xin chưa được xác nhận để unknown và không tạo tiêu thụ/chi phí giả. Mô phỏng phải đối soát lô nhập/trừ/hoàn, bao mở/ăn/dư, movement/tồn đàn, đơn/tiền/công nợ, khóa ngoại và sequence; số bảng theo entity + collection + join + JDBC (hiện 55), không theo số entity.

## Nhập đàn và sửa khai báo ban đầu

Nhập mua kiểm tra toàn bộ flocks của lứa (cả archived/TRANSFER): tối đa một mỗi giới tính, Xô độc lập với Trống/Mái. Dữ liệu cũ sai cơ cấu cần sửa/xóa trước khi nhập tiếp; không tự sửa seed hay gộp đàn. Sửa/xóa chỉ OWNER, trước khi bất kỳ đàn nào trong lứa có chương trình, đàn PURCHASE pristine và không có phát sinh nhật ký/chuyển/bán/bệnh án hoặc thanh toán. Hóa đơn chưa trả được đồng bộ nguyên ID/code cùng transaction, số con chuồng và movement IMPORT cập nhật theo số mới. Hóa đơn có thanh toán không sửa/xóa. Hạn ba ngày vẫn áp dụng nhập mới; sửa khai báo ban đầu giữ validation ngày/tuổi nhưng không bị chặn theo đồng hồ hiện tại.

---

## 7. Bản đồ Vị trí Công thức Tính toán (BE & FE Locator)

> Bảng tra nhanh vị trí code thực thi cho từng công thức ở cả **Backend** (`backendFarmShift`) và **Frontend** (`frontendFarmShift`) để đối chiếu trực tiếp mà không phải dò thủ công.

| Nhóm / Chỉ số | Backend (Nguồn chuẩn) | Frontend (Hiển thị / Preview / Nháp) |
| :--- | :--- | :--- |
| **Biomass (Sinh khối)** | [CycleService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/CycleService.java#L905-L906) (`metrics`), [ReportService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ReportService.java#L312-L313) (`getSummary`) | Nhận trực tiếp từ API; chi tiết chuồng tại [BarnDetailView.jsx](../../frontendFarmShift/src/features/farmshift/BarnDetailView.jsx#L672-L680) |
| **Gain (Tăng trọng thuần) & FCR** | [CycleService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/CycleService.java#L909-L910) (`metrics`), [ReportService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ReportService.java#L315-L316) & [`L449-L453`](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ReportService.java#L449-L453) (`avgFcr`) | Lịch sử lứa: [cycleHistoryGroups.js](../../frontendFarmShift/src/utils/cycleHistoryGroups.js#L61-L111); Báo cáo: [ReportsView.jsx](../../frontendFarmShift/src/features/farmshift/ReportsView.jsx#L276-L305) |
| **ADG (g/con/ngày)** | [ReportService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ReportService.java#L399) | Nhận từ `GrowthCycleRow` trong [ReportsView.jsx](../../frontendFarmShift/src/features/farmshift/ReportsView.jsx) |
| **Tỷ lệ Sống / Hao hụt** | [CycleService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/CycleService.java#L917) (`rate`), [ReportService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ReportService.java#L279-L283) & [`L422-L427`](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ReportService.java#L422-L427) | Tổng hợp theo bộ lọc tại [ReportsView.jsx](../../frontendFarmShift/src/features/farmshift/ReportsView.jsx#L479-L481) |
| **Tổng chi phí lứa & Giá vốn/kg** | [CycleService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/CycleService.java#L953), [ReportService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ReportService.java#L320-L321) | Nhận từ API; tính tổng tiền cám hiển thị ở chuồng tại [BarnDetailView.jsx](../../frontendFarmShift/src/features/farmshift/BarnDetailView.jsx#L710) & [`L987`](../../frontendFarmShift/src/features/farmshift/BarnDetailView.jsx#L987) |
| **Lợi nhuận thực (`realizedProfit`) & Dở dang (`wipCost`)** | [ReportService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ReportService.java#L107) & [`L378-L382`](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ReportService.java#L378-L382) & [`L442-L443`](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ReportService.java#L442-L443) | [ReportsView.jsx](../../frontendFarmShift/src/features/farmshift/ReportsView.jsx#L275-L304) (`marginPct`) & [`L422-L466`](../../frontendFarmShift/src/features/farmshift/ReportsView.jsx#L422-L466) |
| **Chia tỷ lệ khi Tách/Chuyển đàn** | [CycleService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/CycleService.java#L383-L423) (`carryWithFlock`) | Hiển thị thông tin kế thừa tuổi/chương trình tại [BarnDetailView.jsx](../../frontendFarmShift/src/features/farmshift/BarnDetailView.jsx#L480) |
| **Cám mở bao (`cycle_opened_feeds`) & Chi phí xuất FIFO** | [DailyPlanService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/DailyPlanService.java#L344-L411) (`confirm`), [CycleService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/CycleService.java#L629) (`handleOpenedFeedAtClose`) | Hiển thị banner cám đã mở tại [BarnDetailView.jsx](../../frontendFarmShift/src/features/farmshift/BarnDetailView.jsx#L970-L977); preview trừ tồn tại [selectFormatters.js](../../frontendFarmShift/src/utils/selectFormatters.js#L188-L206) |
| **Giá Bình quân Gia quyền Kho (`averagePrice`)** | [InventoryItemService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/InventoryItemService.java#L78-L80) | Fallback nhóm kho cache tại [inventoryGroups.js](../../frontendFarmShift/src/utils/inventoryGroups.js#L27) |
| **Hóa đơn Nhập hàng (Chiết khấu, VAT, Tổng tiền, Nợ)** | [PurchaseService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/PurchaseService.java#L45-L50), [`L84-L93`](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/PurchaseService.java#L84-L93), [`L155-L162`](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/PurchaseService.java#L155-L162), [`L556`](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/PurchaseService.java#L556) | Tính form/preview trong [PurchasesView.jsx](../../frontendFarmShift/src/features/farmshift/PurchasesView.jsx) |
| **Xuất bán nhiều dòng (Số con, Kg, Thành tiền, Đơn giá TB)** | [SalesOrderService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/SalesOrderService.java#L150-L162) & [`L349-L360`](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/SalesOrderService.java#L349-L360) | Phân bổ tồn theo dòng: [salesLines.js](../../frontendFarmShift/src/utils/salesLines.js#L32-L45); Nháp OCR: [salesOcr.js](../../frontendFarmShift/src/utils/salesOcr.js#L23); Form: [SalesView.jsx](../../frontendFarmShift/src/features/farmshift/SalesView.jsx) & [SalesDetailLines.jsx](../../frontendFarmShift/src/features/farmshift/SalesDetailLines.jsx) |
| **Công nợ NCC & Khách hàng** | [DebtService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/DebtService.java#L57-L90) (NCC), [`L120-L195`](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/DebtService.java#L120-L195) (Khách & Net), [`L220-L302`](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/DebtService.java#L220-L302) (Lịch sử NCC) | Hiển thị & đối chiếu tại [PurchasesView.jsx](../../frontendFarmShift/src/features/farmshift/PurchasesView.jsx) & [SalesView.jsx](../../frontendFarmShift/src/features/farmshift/SalesView.jsx) |

