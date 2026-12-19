# Cache invalidation và đồng bộ realtime

> Sinh từ dataCache.js bằng audit_context.py --write; không sửa tay bảng ánh xạ.
> Nguồn: [dataCache](../../frontendFarmShift/src/services/dataCache.js), [api](../../frontendFarmShift/src/utils/api.js), [realtime rule](../rules/04-realtime-iot-and-push.md).

## Hành vi hiện hành

- GET có cache RAM + sessionStorage, TTL mặc định 5 phút, scope theo user, dedup promise và tách AbortSignal của caller.
- shouldSkipCache: auth, AI trừ suggestions, voice, files/upload, export/excel-template, blob/arraybuffer hoặc skipCache=true. TTL suggestions được caller cấu hình riêng.
- Mutation match tất cả trigger bằng URL không /api và không query; không match thì invalidate resource đầu đường dẫn. Không suy mọi trigger đều có /ai/suggestions.
- api.js bỏ invalidate mutation phone-camera và iot/telemetry; GET IotEventLog dùng skipCache=true. /barns/{id}/camera và /iot-events vẫn match /barns.
- unauthorized (FE hiện phát khi HTTP 401) clearAll; farmshift:ai-action dùng executed/actionType để quyết định invalidateAllFarmData. Không đồng nhất với việc backend chỉ broadcast AI khi executed=true.
- STOMP /topic/farm-updates bỏ self echo bằng X-Client-Id; useRealtimeRefresh debounce 200ms, reconnect invalidate toàn farm.
- Nhập hàng có thể tạo NCC/hàng/đơn vị và dùng Kho tổng: giữ invalidation rộng. Đổi tổng/order không chuyển hàng; xóa kho có chuyển nguyên lô và liên kết khu nên cần phạm vi invalidate rộng của /warehouse-categories.

## INVALIDATION_MATRIX — 39 trigger prefixes

| Mutation prefix | Prefix bị invalidate |
| :--- | :--- |
| `/employees` | `/employees`, `/users`, `/user/all`, `/user/profile`, `/account`, `/accounts`, `/work-assignments`, `/warehouse-responsibilities`, `/barn-responsibilities` |
| `/user/profile` | `/user/profile`, `/user/all`, `/employees`, `/account` |
| `/user/avatar` | `/user/profile`, `/user/all`, `/employees`, `/account` |
| `/purchases` | `/purchases`, `/inventory-items`, `/inventory`, `/warehouse-categories`, `/warehouses`, `/product-categories`, `/product-types`, `/products`, `/measurement-units`, `/units`, `/suppliers`, `/debts`, `/cycles`, `/flocks`, `/barns`, `/reports`, `/dashboard`, `/ai/suggestions` |
| `/suppliers` | `/suppliers`, `/purchases`, `/debts` |
| `/purchase-tags` | `/purchase-tags`, `/suppliers`, `/purchases` |
| `/internal-stock` | `/internal-stock`, `/inventory-items`, `/inventory`, `/warehouse-categories`, `/warehouses`, `/product-categories`, `/cycles`, `/reports`, `/dashboard`, `/ai/suggestions` |
| `/inventory-items` | `/inventory-items`, `/inventory`, `/warehouse-categories`, `/warehouses`, `/product-categories`, `/product-types`, `/products`, `/measurement-units`, `/units`, `/brands`, `/purchases`, `/internal-stock`, `/reports`, `/dashboard`, `/ai/suggestions` |
| `/warehouse-categories` | `/warehouse-categories`, `/warehouses`, `/warehouse-responsibilities`, `/inventory-items`, `/inventory`, `/internal-stock`, `/purchases`, `/farm-areas`, `/areas`, `/work-assignments`, `/daily-plan`, `/daily-plans`, `/cycles`, `/journal`, `/today-tasks`, `/reports`, `/dashboard`, `/ai/suggestions` |
| `/warehouses` | `/warehouse-categories`, `/warehouses`, `/warehouse-responsibilities`, `/inventory-items`, `/inventory`, `/internal-stock`, `/purchases`, `/ai/suggestions` |
| `/product-categories` | `/product-categories`, `/inventory-items`, `/inventory`, `/purchases`, `/internal-stock`, `/ai/suggestions` |
| `/product-types` | `/product-types`, `/product-categories`, `/suppliers`, `/purchases` |
| `/measurement-units` | `/measurement-units`, `/inventory-items`, `/purchases` |
| `/brands` | `/brands`, `/inventory-items`, `/purchases` |
| `/barns` | `/purchases`, `/suppliers`, `/debts`, `/sales`, `/customer-contacts`, `/barn-responsibilities`, `/warehouse-responsibilities`, `/work-assignments`, `/daily-plan`, `/barns`, `/farm-areas`, `/areas`, `/cycles`, `/flocks`, `/journal`, `/today-tasks`, `/daily-plans`, `/dashboard`, `/reports`, `/ai/suggestions` |
| `/farm-areas` | `/farm-areas`, `/areas`, `/barns`, `/warehouse-categories`, `/warehouses`, `/warehouse-responsibilities`, `/inventory-items`, `/inventory`, `/today-tasks`, `/daily-plans`, `/daily-plan`, `/barn-responsibilities`, `/work-assignments`, `/reports`, `/dashboard`, `/ai/suggestions` |
| `/areas` | `/farm-areas`, `/areas`, `/barns`, `/warehouse-categories`, `/warehouses`, `/warehouse-responsibilities`, `/inventory-items`, `/inventory`, `/today-tasks`, `/daily-plans`, `/daily-plan`, `/barn-responsibilities`, `/work-assignments`, `/reports`, `/dashboard`, `/ai/suggestions` |
| `/cycles` | `/purchases`, `/suppliers`, `/debts`, `/sales`, `/customer-contacts`, `/daily-plan`, `/inventory-items`, `/inventory`, `/cycles`, `/cycles/history`, `/barns`, `/flocks`, `/journal`, `/today-tasks`, `/daily-plans`, `/dashboard`, `/reports`, `/ai/suggestions` |
| `/diseases` | `/cycles`, `/cycles/history`, `/inventory-items`, `/inventory`, `/reports`, `/dashboard`, `/ai/suggestions` |
| `/flocks` | `/flocks`, `/purchases`, `/debts`, `/suppliers`, `/cycles`, `/barns`, `/journal`, `/today-tasks`, `/daily-plans`, `/daily-plan`, `/dashboard`, `/reports`, `/ai/suggestions` |
| `/journal` | `/journal`, `/today-tasks`, `/daily-plans`, `/inventory-items`, `/inventory`, `/barns`, `/cycles`, `/reports`, `/dashboard`, `/ai/suggestions` |
| `/today-tasks` | `/today-tasks`, `/journal`, `/daily-plans`, `/inventory-items`, `/inventory`, `/barns`, `/cycles`, `/reports`, `/dashboard`, `/ai/suggestions` |
| `/daily-plans` | `/daily-plans`, `/today-tasks`, `/journal`, `/inventory-items`, `/inventory`, `/barns`, `/cycles`, `/reports`, `/dashboard`, `/ai/suggestions` |
| `/sales-orders` | `/sales-orders`, `/sales`, `/debts`, `/flocks`, `/customer-contacts`, `/customers`, `/barns`, `/cycles`, `/reports`, `/dashboard`, `/ai/suggestions` |
| `/sales` | `/sales-orders`, `/sales`, `/debts`, `/flocks`, `/customer-contacts`, `/customers`, `/barns`, `/cycles`, `/reports`, `/dashboard`, `/ai/suggestions` |
| `/customer-contacts` | `/customer-contacts`, `/customers`, `/sales-orders`, `/sales` |
| `/customers` | `/customer-contacts`, `/customers`, `/sales-orders`, `/sales` |
| `/reports` | `/reports`, `/dashboard` |
| `/dashboard` | `/dashboard` |
| `/users` | `/users`, `/user/all`, `/employees`, `/accounts`, `/work-assignments` |
| `/work-tasks` | `/work-tasks`, `/work-assignments`, `/daily-plan`, `/daily-plans`, `/today-tasks`, `/reports`, `/dashboard`, `/ai/suggestions` |
| `/work-assignments` | `/work-assignments`, `/warehouse-responsibilities`, `/daily-plans`, `/today-tasks`, `/reports`, `/dashboard`, `/ai/suggestions` |
| `/debts` | `/debts`, `/purchases`, `/suppliers`, `/reports`, `/dashboard`, `/ai/suggestions` |
| `/transfer-categories` | `/transfer-categories`, `/internal-stock` |
| `/farming-programs` | `/farming-programs`, `/cycles`, `/daily-plan`, `/daily-plans`, `/today-tasks`, `/barns`, `/ai/suggestions` |
| `/specifications` | `/specifications`, `/inventory-items`, `/purchases` |
| `/warehouse-responsibilities` | `/warehouse-responsibilities`, `/warehouse-categories`, `/warehouses` |
| `/farm` | `/farm`, `/settings`, `/daily-plan`, `/daily-plans`, `/today-tasks`, `/cycles` |
| `/push/preferences` | `/push/preferences` |

Ngoại lệ broadcast backend và import-excel preview/commit xem rule 04; cache invalidation không tự bảo đảm component reload nếu thiếu subscription phù hợp.
