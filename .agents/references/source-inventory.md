# Kiểm kê sinh từ mã nguồn

> Sinh bằng `python .agents/scripts/audit_context.py --write`; không sửa tay.
> Đây là kiểm kê tĩnh, không phải kết quả chạy test hoặc schema live.

## Số lượng và cách đếm

| Khóa | Số lượng |
| :--- | ---: |
| `controllers` | 41 |
| `service_java_files` | 83 |
| `repository_interfaces` | 48 |
| `config_java_files` | 31 |
| `application_runners` | 21 |
| `backend_test_classes_files` | 125 |
| `frontend_services` | 38 |
| `frontend_utils` | 19 |
| `frontend_tests` | 73 |
| `ai_services` | 9 |
| `ai_test_files` | 12 |
| `entities` | 48 |
| `collection_tables` | 2 |
| `join_tables` | 5 |
| `jdbc_tables` | 2 |
| `physical_tables` | 57 |
| `ai_test_methods` | 86 |
| `frontend_component_directories` | 17 |

`service_java_files` gồm cả interface, helper và handler; không đồng nghĩa số @Service bean.
`backend_test_classes_files` đếm file có annotation test, không đếm số case runtime/parameterized.
`ai_test_methods` đếm AST test_*; kết quả runner vẫn là căn cứ cuối cùng.

## Bảng JPA

| Bảng | Entity |
| :--- | :--- |
| `accounts` | [Account](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/Account.java) |
| `ai_interaction_logs` | [AiInteractionLog](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/AiInteractionLog.java) |
| `barn_routine_task_checks` | [BarnRoutineTaskCheck](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/BarnRoutineTaskCheck.java) |
| `barn_workers` | [BarnWorker](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/BarnWorker.java) |
| `barns` | [Barn](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/Barn.java) |
| `brands` | [Brand](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/Brand.java) |
| `customer_contacts` | [CustomerContact](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/CustomerContact.java) |
| `customers` | [Customer](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/Customer.java) |
| `cycle_carried_expenses` | [CycleCarriedExpense](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/CycleCarriedExpense.java) |
| `cycle_diseases` | [CycleDisease](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/CycleDisease.java) |
| `cycle_expenses` | [CycleExpense](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/CycleExpense.java) |
| `cycle_opened_feeds` | [CycleOpenedFeed](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/CycleOpenedFeed.java) |
| `daily_task_logs` | [DailyTaskLog](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/DailyTaskLog.java) |
| `disease_treatment_logs` | [DiseaseTreatmentLog](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/DiseaseTreatmentLog.java) |
| `farm_areas` | [FarmArea](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/FarmArea.java) |
| `farming_cycles` | [FarmingCycle](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/FarmingCycle.java) |
| `farming_program_steps` | [FarmingProgramStep](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/FarmingProgramStep.java) |
| `farming_programs` | [FarmingProgram](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/FarmingProgram.java) |
| `farms` | [Farm](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/Farm.java) |
| `feed_records` | [FeedRecord](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/FeedRecord.java) |
| `flock_movements` | [FlockMovement](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/FlockMovement.java) |
| `flocks` | [Flock](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/Flock.java) |
| `internal_stock_categories` | [InternalStockCategory](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/InternalStockCategory.java) |
| `internal_stock_voucher_items` | [InternalStockVoucherItem](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/InternalStockVoucherItem.java) |
| `internal_stock_voucher_numbers` | [InternalStockVoucherNumber](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/InternalStockVoucherNumber.java) |
| `internal_stock_vouchers` | [InternalStockVoucher](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/InternalStockVoucher.java) |
| `inventory_items` | [InventoryItem](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/InventoryItem.java) |
| `measurement_units` | [MeasurementUnit](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/MeasurementUnit.java) |
| `otp_tokens` | [OtpToken](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/OtpToken.java) |
| `product_categories` | [ProductCategory](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/ProductCategory.java) |
| `product_types` | [ProductType](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/ProductType.java) |
| `purchase_invoice_items` | [PurchaseInvoiceItem](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/PurchaseInvoiceItem.java) |
| `purchase_invoices` | [PurchaseInvoice](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/PurchaseInvoice.java) |
| `purchase_payments` | [PurchasePayment](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/PurchasePayment.java) |
| `purchase_tags` | [PurchaseTag](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/PurchaseTag.java) |
| `push_subscriptions` | [PushSubscription](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/PushSubscription.java) |
| `role_permission_audits` | [RolePermissionAudit](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/RolePermissionAudit.java) |
| `role_permission_policies` | [RolePermissionPolicy](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/RolePermissionPolicy.java) |
| `roles` | [Role](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/Role.java) |
| `sales_invoice_numbers` | [SalesInvoiceNumber](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/SalesInvoiceNumber.java) |
| `sales_orders` | [SalesOrder](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/SalesOrder.java) |
| `specifications` | [Specification](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/Specification.java) |
| `suppliers` | [Supplier](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/Supplier.java) |
| `transfer_categories` | [TransferCategory](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/TransferCategory.java) |
| `warehouse_categories` | [WarehouseCategory](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/WarehouseCategory.java) |
| `weight_samples` | [WeightSample](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/WeightSample.java) |
| `work_task_checks` | [WorkTaskCheck](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/WorkTaskCheck.java) |
| `work_tasks` | [WorkTask](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/entity/WorkTask.java) |

## Collection tables

`daily_stock_allocations`, `disease_treatment_stock_allocations`

## Join tables

`farm_area_warehouses`, `farm_area_workers`, `purchase_invoice_tag_mappings`, `supplier_tag_mappings`, `warehouse_workers`

## JDBC-only tables

`barn_cameras`, `iot_activation_events`

## controllers

- [AiAssistantController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/AiAssistantController.java) — `/api/ai`
- [AuthController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/AuthController.java) — `/api/auth`
- [BarnCameraController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/BarnCameraController.java) — `/api/barns/{barnId}/camera`
- [BarnController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/BarnController.java) — `/api/barns`
- [BarnResponsibilityController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/BarnResponsibilityController.java) — mapping theo method
- [BrandController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/BrandController.java) — `/api/brands`
- [CustomerContactController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/CustomerContactController.java) — `/api/customer-contacts`
- [CycleController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/CycleController.java) — mapping theo method
- [CycleDiseaseController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/CycleDiseaseController.java) — `/api/cycles/{cycleId}/diseases`
- [DailyPlanController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/DailyPlanController.java) — mapping theo method
- [DashboardController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/DashboardController.java) — mapping theo method
- [DebtController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/DebtController.java) — `/api/debts`
- [EmployeeController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/EmployeeController.java) — `/api/employees`
- [FarmAreaController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/FarmAreaController.java) — `/api/farm-areas`, `/api/areas`
- [FarmController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/FarmController.java) — `/api/farm`
- [FarmingProgramController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/FarmingProgramController.java) — `/api/farming-programs`
- [FileUploadController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/FileUploadController.java) — `/api/files`
- [FlockController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/FlockController.java) — `/api/flocks`
- [HealthController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/HealthController.java) — mapping theo method
- [InternalStockController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/InternalStockController.java) — `/api/internal-stock`
- [InventoryItemController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/InventoryItemController.java) — `/api/inventory-items`
- [IotEventController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/IotEventController.java) — `/api/barns/{barnId}/iot-events`
- [IotTelemetryController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/IotTelemetryController.java) — `/api/iot/telemetry`
- [MeasurementUnitController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/MeasurementUnitController.java) — `/api/measurement-units`
- [PhoneCameraController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/PhoneCameraController.java) — `/api/phone-camera`
- [ProductCategoryController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/ProductCategoryController.java) — `/api/product-categories`
- [ProductTypeController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/ProductTypeController.java) — `/api/product-types`
- [PurchaseController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/PurchaseController.java) — `/api/purchases`
- [PurchaseTagController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/PurchaseTagController.java) — `/api/purchase-tags`
- [PushNotificationController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/PushNotificationController.java) — `/api/push`
- [ReportController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/ReportController.java) — `/api/reports`
- [RolePermissionController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/RolePermissionController.java) — `/api/role-permissions`
- [SalesCustomerController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/SalesCustomerController.java) — `/api/sales/customers`
- [SalesOrderController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/SalesOrderController.java) — `/api/sales/orders`
- [SpecificationController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/SpecificationController.java) — `/api/specifications`
- [SupplierController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/SupplierController.java) — `/api/suppliers`
- [TransferCategoryController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/TransferCategoryController.java) — `/api/transfer-categories`
- [UserController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/UserController.java) — `/api/user`
- [WarehouseCategoryController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/WarehouseCategoryController.java) — `/api/warehouse-categories`
- [WarehouseResponsibilityController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/WarehouseResponsibilityController.java) — mapping theo method
- [WorkAssignmentController.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/controller/WorkAssignmentController.java) — mapping theo method

## service_java_files

- [AiInteractionFlywheelService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ai/AiInteractionFlywheelService.java)
- [AiRateLimiter.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ai/AiRateLimiter.java)
- [AiRbacPolicy.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ai/AiRbacPolicy.java)
- [AiSecurityGuard.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ai/AiSecurityGuard.java)
- [AiSuggestionService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ai/AiSuggestionService.java)
- [AssistantCommandDispatcher.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ai/AssistantCommandDispatcher.java)
- [AssistantCommandHandler.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ai/AssistantCommandHandler.java)
- [AssistantExecutionContext.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ai/AssistantExecutionContext.java)
- [DynamicVietnameseSpeechNormalizer.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ai/DynamicVietnameseSpeechNormalizer.java)
- [FarmKnowledgeRagService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ai/FarmKnowledgeRagService.java)
- [FarmStructureCommandService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ai/FarmStructureCommandService.java)
- [CompoundJournalCommandHandler.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ai/handler/CompoundJournalCommandHandler.java)
- [InternalStockAndBatchHandler.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ai/handler/InternalStockAndBatchHandler.java)
- [IoTTelemetryCommandHandler.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ai/handler/IoTTelemetryCommandHandler.java)
- [NavigationCommandHandler.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ai/handler/NavigationCommandHandler.java)
- [ProcurementAndDebtHandler.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ai/handler/ProcurementAndDebtHandler.java)
- [StructuredLlmToolFallbackHandler.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ai/handler/StructuredLlmToolFallbackHandler.java)
- [VoiceContextPromptBuilder.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ai/VoiceContextPromptBuilder.java)
- [AiAssistantService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/AiAssistantService.java)
- [AreaWarehouseService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/AreaWarehouseService.java)
- [AssistantNavigationRouter.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/AssistantNavigationRouter.java)
- [AuthService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/AuthService.java)
- [BarnResponsibilityService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/BarnResponsibilityService.java)
- [BarnRoutineTaskCatalog.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/BarnRoutineTaskCatalog.java)
- [BarnService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/BarnService.java)
- [BrandService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/BrandService.java)
- [CustomerContactService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/CustomerContactService.java)
- [CycleDiseaseService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/CycleDiseaseService.java)
- [CycleRecordService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/CycleRecordService.java)
- [CycleService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/CycleService.java)
- [DailyPlanService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/DailyPlanService.java)
- [DailyStockSources.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/DailyStockSources.java)
- [DashboardService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/DashboardService.java)
- [DebtService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/DebtService.java)
- [EmailService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/EmailService.java)
- [EmployeeService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/EmployeeService.java)
- [FarmAreaService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/FarmAreaService.java)
- [FarmingProgramExcelService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/FarmingProgramExcelService.java)
- [FarmingProgramService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/FarmingProgramService.java)
- [FarmService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/FarmService.java)
- [FileUploadService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/FileUploadService.java)
- [FlockService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/FlockService.java)
- [FuzzyEntityResolver.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/FuzzyEntityResolver.java)
- [GroqWhisperService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/GroqWhisperService.java)
- [AuthServiceImpl.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/impl/AuthServiceImpl.java)
- [EmailServiceImpl.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/impl/EmailServiceImpl.java)
- [EmployeeServiceImpl.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/impl/EmployeeServiceImpl.java)
- [FileUploadServiceImpl.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/impl/FileUploadServiceImpl.java)
- [InternalStockCodeServiceImpl.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/impl/InternalStockCodeServiceImpl.java)
- [LocalFileUploadService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/impl/LocalFileUploadService.java)
- [ProductImageOptimizer.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/impl/ProductImageOptimizer.java)
- [UserServiceImpl.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/impl/UserServiceImpl.java)
- [InternalStockCategoryService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/InternalStockCategoryService.java)
- [InternalStockCodeGenerator.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/InternalStockCodeGenerator.java)
- [InternalStockService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/InternalStockService.java)
- [InventoryItemService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/InventoryItemService.java)
- [IotTelemetryRegistry.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/iot/IotTelemetryRegistry.java)
- [MeasurementUnitService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/MeasurementUnitService.java)
- [AiServiceVisionClient.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ocr/AiServiceVisionClient.java)
- [PurchaseOcrService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ocr/PurchaseOcrService.java)
- [SalesWeightVisionClient.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ocr/SalesWeightVisionClient.java)
- [VisionClient.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ocr/VisionClient.java)
- [WeightSlipStorage.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ocr/WeightSlipStorage.java)
- [ProductCategoryService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ProductCategoryService.java)
- [ProductTypeService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ProductTypeService.java)
- [PurchaseService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/PurchaseService.java)
- [PurchaseTagService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/PurchaseTagService.java)
- [RealtimeSyncService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/RealtimeSyncService.java)
- [ReportService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/ReportService.java)
- [SalesInvoiceCodeService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/SalesInvoiceCodeService.java)
- [SalesInvoiceService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/SalesInvoiceService.java)
- [SalesOrderService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/SalesOrderService.java)
- [SpecificationService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/SpecificationService.java)
- [SupplierService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/SupplierService.java)
- [TransferCategoryService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/TransferCategoryService.java)
- [UsageMath.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/UsageMath.java)
- [UserService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/UserService.java)
- [VietnameseSpeechNormalizer.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/VietnameseSpeechNormalizer.java)
- [WarehouseCategoryService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/WarehouseCategoryService.java)
- [WarehouseResponsibilityService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/WarehouseResponsibilityService.java)
- [WebPushDeliveryClient.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/WebPushDeliveryClient.java)
- [WebPushService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/WebPushService.java)
- [WorkAssignmentService.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/service/WorkAssignmentService.java)

## repository_interfaces

- [AccountRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/AccountRepository.java)
- [AiInteractionLogRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/AiInteractionLogRepository.java)
- [BarnRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/BarnRepository.java)
- [BarnRoutineTaskCheckRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/BarnRoutineTaskCheckRepository.java)
- [BarnWorkerRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/BarnWorkerRepository.java)
- [BrandRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/BrandRepository.java)
- [CustomerContactRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/CustomerContactRepository.java)
- [CustomerRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/CustomerRepository.java)
- [CycleCarriedExpenseRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/CycleCarriedExpenseRepository.java)
- [CycleDiseaseRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/CycleDiseaseRepository.java)
- [CycleExpenseRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/CycleExpenseRepository.java)
- [CycleOpenedFeedRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/CycleOpenedFeedRepository.java)
- [DailyTaskLogRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/DailyTaskLogRepository.java)
- [DiseaseTreatmentLogRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/DiseaseTreatmentLogRepository.java)
- [FarmAreaRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/FarmAreaRepository.java)
- [FarmingCycleRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/FarmingCycleRepository.java)
- [FarmingProgramRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/FarmingProgramRepository.java)
- [FarmingProgramStepRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/FarmingProgramStepRepository.java)
- [FarmRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/FarmRepository.java)
- [FeedRecordRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/FeedRecordRepository.java)
- [FlockMovementRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/FlockMovementRepository.java)
- [FlockRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/FlockRepository.java)
- [InternalStockCategoryRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/InternalStockCategoryRepository.java)
- [InternalStockVoucherItemRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/InternalStockVoucherItemRepository.java)
- [InternalStockVoucherNumberRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/InternalStockVoucherNumberRepository.java)
- [InternalStockVoucherRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/InternalStockVoucherRepository.java)
- [InventoryItemRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/InventoryItemRepository.java)
- [MeasurementUnitRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/MeasurementUnitRepository.java)
- [OtpTokenRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/OtpTokenRepository.java)
- [ProductCategoryRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/ProductCategoryRepository.java)
- [ProductTypeRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/ProductTypeRepository.java)
- [PurchaseInvoiceItemRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/PurchaseInvoiceItemRepository.java)
- [PurchaseInvoiceRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/PurchaseInvoiceRepository.java)
- [PurchasePaymentRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/PurchasePaymentRepository.java)
- [PurchaseTagRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/PurchaseTagRepository.java)
- [PushSubscriptionRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/PushSubscriptionRepository.java)
- [RolePermissionAuditRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/RolePermissionAuditRepository.java)
- [RolePermissionPolicyRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/RolePermissionPolicyRepository.java)
- [RoleRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/RoleRepository.java)
- [SalesInvoiceNumberRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/SalesInvoiceNumberRepository.java)
- [SalesOrderRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/SalesOrderRepository.java)
- [SpecificationRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/SpecificationRepository.java)
- [SupplierRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/SupplierRepository.java)
- [TransferCategoryRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/TransferCategoryRepository.java)
- [WarehouseCategoryRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/WarehouseCategoryRepository.java)
- [WeightSampleRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/WeightSampleRepository.java)
- [WorkTaskCheckRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/WorkTaskCheckRepository.java)
- [WorkTaskRepository.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/repository/WorkTaskRepository.java)

## config_java_files

- [AiInteractionLogSchemaUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/AiInteractionLogSchemaUpgrade.java)
- [AreaWarehouseSchemaUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/AreaWarehouseSchemaUpgrade.java)
- [AsyncConfig.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/AsyncConfig.java)
- [BarnResponsibilitySchemaUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/BarnResponsibilitySchemaUpgrade.java)
- [BarnRoutineTaskSchemaUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/BarnRoutineTaskSchemaUpgrade.java)
- [BrandNameKeyUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/BrandNameKeyUpgrade.java)
- [CorsOriginsProperties.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/CorsOriginsProperties.java)
- [DailyStockAllocationSchemaUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/DailyStockAllocationSchemaUpgrade.java)
- [DiseaseRecordSchemaUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/DiseaseRecordSchemaUpgrade.java)
- [FarmingProgramUpgradeSchemaRunner.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/FarmingProgramUpgradeSchemaRunner.java)
- [FarmJournalSchemaUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/FarmJournalSchemaUpgrade.java)
- [InternalStockSeedRunner.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/InternalStockSeedRunner.java)
- [InventoryLotSchemaUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/InventoryLotSchemaUpgrade.java)
- [IotEventSchemaUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/IotEventSchemaUpgrade.java)
- [LocalAiServiceLauncher.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/LocalAiServiceLauncher.java)
- [OpenedFeedSchemaUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/OpenedFeedSchemaUpgrade.java)
- [ProductionSecretsGuard.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/ProductionSecretsGuard.java)
- [PurchasingDebtSchemaUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/PurchasingDebtSchemaUpgrade.java)
- [PushSubscriptionSchemaUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/PushSubscriptionSchemaUpgrade.java)
- [R2Config.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/R2Config.java)
- [RealtimeSyncInterceptor.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/RealtimeSyncInterceptor.java)
- [SalesInvoiceCodeMigration.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/SalesInvoiceCodeMigration.java)
- [SalesOrderSchemaUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/SalesOrderSchemaUpgrade.java)
- [SecurityConfig.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/SecurityConfig.java)
- [SupplierNameKeyUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/SupplierNameKeyUpgrade.java)
- [TransferCategorySchemaUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/TransferCategorySchemaUpgrade.java)
- [WarehousePreferencesSchemaUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/WarehousePreferencesSchemaUpgrade.java)
- [WarehouseWorkersSchemaUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/WarehouseWorkersSchemaUpgrade.java)
- [WebMvcConfig.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/WebMvcConfig.java)
- [WebPushConfig.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/WebPushConfig.java)
- [WebSocketConfig.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/WebSocketConfig.java)

## application_runners

- [AiInteractionLogSchemaUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/AiInteractionLogSchemaUpgrade.java)
- [AreaWarehouseSchemaUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/AreaWarehouseSchemaUpgrade.java)
- [BarnResponsibilitySchemaUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/BarnResponsibilitySchemaUpgrade.java)
- [BarnRoutineTaskSchemaUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/BarnRoutineTaskSchemaUpgrade.java)
- [BrandNameKeyUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/BrandNameKeyUpgrade.java)
- [DailyStockAllocationSchemaUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/DailyStockAllocationSchemaUpgrade.java)
- [DiseaseRecordSchemaUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/DiseaseRecordSchemaUpgrade.java)
- [FarmingProgramUpgradeSchemaRunner.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/FarmingProgramUpgradeSchemaRunner.java)
- [FarmJournalSchemaUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/FarmJournalSchemaUpgrade.java)
- [InternalStockSeedRunner.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/InternalStockSeedRunner.java)
- [InventoryLotSchemaUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/InventoryLotSchemaUpgrade.java)
- [IotEventSchemaUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/IotEventSchemaUpgrade.java)
- [OpenedFeedSchemaUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/OpenedFeedSchemaUpgrade.java)
- [PurchasingDebtSchemaUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/PurchasingDebtSchemaUpgrade.java)
- [PushSubscriptionSchemaUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/PushSubscriptionSchemaUpgrade.java)
- [SalesInvoiceCodeMigration.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/SalesInvoiceCodeMigration.java)
- [SalesOrderSchemaUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/SalesOrderSchemaUpgrade.java)
- [SupplierNameKeyUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/SupplierNameKeyUpgrade.java)
- [TransferCategorySchemaUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/TransferCategorySchemaUpgrade.java)
- [WarehousePreferencesSchemaUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/WarehousePreferencesSchemaUpgrade.java)
- [WarehouseWorkersSchemaUpgrade.java](../../backendFarmShift/src/main/java/com/farmshift/backendFarmShift/config/WarehouseWorkersSchemaUpgrade.java)

## backend_test_classes_files

- [AiAssistantIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/AiAssistantIntegrationTest.java)
- [AiAssistantSecurityAndDomainTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/AiAssistantSecurityAndDomainTest.java)
- [AiFarmStructureIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/AiFarmStructureIntegrationTest.java)
- [AiServiceVisionClientTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/AiServiceVisionClientTest.java)
- [AiSuggestionIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/AiSuggestionIntegrationTest.java)
- [AreaWarehouseFlowTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/AreaWarehouseFlowTest.java)
- [BackendFarmShiftApplicationTests.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/BackendFarmShiftApplicationTests.java)
- [BarnResponsibilityServiceTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/BarnResponsibilityServiceTest.java)
- [BrandIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/BrandIntegrationTest.java)
- [ConcurrencyProtectionIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/ConcurrencyProtectionIntegrationTest.java)
- [LocalAiServiceLauncherTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/config/LocalAiServiceLauncherTest.java)
- [ContactPhoneValidationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/ContactPhoneValidationTest.java)
- [CustomerContactIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/CustomerContactIntegrationTest.java)
- [CycleDiseaseIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/CycleDiseaseIntegrationTest.java)
- [CycleHistoryIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/CycleHistoryIntegrationTest.java)
- [CycleIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/CycleIntegrationTest.java)
- [DailyPlanIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/DailyPlanIntegrationTest.java)
- [DailyStockSourcesTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/DailyStockSourcesTest.java)
- [DashboardIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/DashboardIntegrationTest.java)
- [DebtIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/DebtIntegrationTest.java)
- [EmployeeControllerIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/EmployeeControllerIntegrationTest.java)
- [FarmAreaIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/FarmAreaIntegrationTest.java)
- [FarmControllerIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/FarmControllerIntegrationTest.java)
- [FarmingProgramExcelIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/FarmingProgramExcelIntegrationTest.java)
- [FarmingProgramIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/FarmingProgramIntegrationTest.java)
- [FlockCompositionCorrectionIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/FlockCompositionCorrectionIntegrationTest.java)
- [FlockPurchaseInvoiceIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/FlockPurchaseInvoiceIntegrationTest.java)
- [FullSystemIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/FullSystemIntegrationTest.java)
- [HealthIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/HealthIntegrationTest.java)
- [InternalStockIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/InternalStockIntegrationTest.java)
- [InventoryItemIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/InventoryItemIntegrationTest.java)
- [InventoryLotSchemaUpgradeTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/InventoryLotSchemaUpgradeTest.java)
- [IotEventControllerTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/IotEventControllerTest.java)
- [LlmFirstToolCallingRoutingTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/LlmFirstToolCallingRoutingTest.java)
- [LocalAvatarIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/LocalAvatarIntegrationTest.java)
- [MeasurementUnitIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/MeasurementUnitIntegrationTest.java)
- [ProductCategoryIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/ProductCategoryIntegrationTest.java)
- [ProductTypeIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/ProductTypeIntegrationTest.java)
- [ProfileEmailIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/ProfileEmailIntegrationTest.java)
- [PublicMessagesIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/PublicMessagesIntegrationTest.java)
- [PublicMessagesTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/PublicMessagesTest.java)
- [PurchaseIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/PurchaseIntegrationTest.java)
- [PurchaseOcrServiceTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/PurchaseOcrServiceTest.java)
- [ReportIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/ReportIntegrationTest.java)
- [RolePermissionIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/RolePermissionIntegrationTest.java)
- [SalesInvoiceIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/SalesInvoiceIntegrationTest.java)
- [SalesOrderServiceTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/SalesOrderServiceTest.java)
- [SalesWeightSlipIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/SalesWeightSlipIntegrationTest.java)
- [HttpRateLimitFilterTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/security/HttpRateLimitFilterTest.java)
- [SeedDataIntegrityIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/SeedDataIntegrityIntegrationTest.java)
- [EmployeeServiceImplTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/service/impl/EmployeeServiceImplTest.java)
- [ProductImageOptimizerTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/service/impl/ProductImageOptimizerTest.java)
- [R2FileUploadServiceTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/service/impl/R2FileUploadServiceTest.java)
- [SpecificationIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/SpecificationIntegrationTest.java)
- [Stage1AiUpgradeTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/Stage1AiUpgradeTest.java)
- [Stage2FlywheelIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/Stage2FlywheelIntegrationTest.java)
- [Stage3HybridRagAndDynamicRetrievalTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/Stage3HybridRagAndDynamicRetrievalTest.java)
- [SupplierIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/SupplierIntegrationTest.java)
- [TransferCategoryIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/TransferCategoryIntegrationTest.java)
- [AccountBusinessRulesUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/authentication/AccountBusinessRulesUnitTest.java)
- [AuthenticationUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/authentication/AuthenticationUnitTest.java)
- [ChangePasswordUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/authentication/ChangePasswordUnitTest.java)
- [CreateEmployeeUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/authentication/CreateEmployeeUnitTest.java)
- [PasswordChangeUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/authentication/PasswordChangeUnitTest.java)
- [ResetPasswordUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/authentication/ResetPasswordUnitTest.java)
- [UpdateEmployeeUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/authentication/UpdateEmployeeUnitTest.java)
- [UpdateProfileUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/authentication/UpdateProfileUnitTest.java)
- [VerifyOtpUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/authentication/VerifyOtpUnitTest.java)
- [AddCycleExpenseUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/farmingoperations/AddCycleExpenseUnitTest.java)
- [AddWeightSampleUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/farmingoperations/AddWeightSampleUnitTest.java)
- [BreedingSettingsUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/farmingoperations/BreedingSettingsUnitTest.java)
- [CreateDailyLogUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/farmingoperations/CreateDailyLogUnitTest.java)
- [CreateWorkTaskUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/farmingoperations/CreateWorkTaskUnitTest.java)
- [CycleJournalBusinessRulesUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/farmingoperations/CycleJournalBusinessRulesUnitTest.java)
- [CycleLifecycleUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/farmingoperations/CycleLifecycleUnitTest.java)
- [FlockBusinessRulesUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/farmingoperations/FlockBusinessRulesUnitTest.java)
- [HarvestFlockUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/farmingoperations/HarvestFlockUnitTest.java)
- [ImportFlockUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/farmingoperations/ImportFlockUnitTest.java)
- [RecordFlockLossUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/farmingoperations/RecordFlockLossUnitTest.java)
- [TransferFlockUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/farmingoperations/TransferFlockUnitTest.java)
- [UpdateMealScheduleUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/farmingoperations/UpdateMealScheduleUnitTest.java)
- [UpdateWorkTaskUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/farmingoperations/UpdateWorkTaskUnitTest.java)
- [WorkTaskBusinessRulesUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/farmingoperations/WorkTaskBusinessRulesUnitTest.java)
- [AreaWorkerAssignmentUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/farmmanagement/AreaWorkerAssignmentUnitTest.java)
- [CreateBarnUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/farmmanagement/CreateBarnUnitTest.java)
- [CreateFarmAreaUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/farmmanagement/CreateFarmAreaUnitTest.java)
- [FarmStructureBusinessRulesUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/farmmanagement/FarmStructureBusinessRulesUnitTest.java)
- [UpdateBarnUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/farmmanagement/UpdateBarnUnitTest.java)
- [UpdateCurrentFarmUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/farmmanagement/UpdateCurrentFarmUnitTest.java)
- [UpdateFarmAreaUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/farmmanagement/UpdateFarmAreaUnitTest.java)
- [CreatePurchaseInvoiceUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/finance/CreatePurchaseInvoiceUnitTest.java)
- [CreatePurchaseTagUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/finance/CreatePurchaseTagUnitTest.java)
- [CreateSalesOrderUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/finance/CreateSalesOrderUnitTest.java)
- [PurchaseBusinessRulesUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/finance/PurchaseBusinessRulesUnitTest.java)
- [SalesOrderBusinessRulesUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/finance/SalesOrderBusinessRulesUnitTest.java)
- [UpdatePurchaseInvoiceUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/finance/UpdatePurchaseInvoiceUnitTest.java)
- [UpdatePurchaseTagUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/finance/UpdatePurchaseTagUnitTest.java)
- [UpdateSalesOrderUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/finance/UpdateSalesOrderUnitTest.java)
- [AddNewReasonUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/inventory/AddNewReasonUnitTest.java)
- [CatalogBusinessRulesUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/inventory/CatalogBusinessRulesUnitTest.java)
- [CreateBrandUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/inventory/CreateBrandUnitTest.java)
- [CreateCustomerContactUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/inventory/CreateCustomerContactUnitTest.java)
- [CreateInternalStockVoucherUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/inventory/CreateInternalStockVoucherUnitTest.java)
- [CreateInventoryItemUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/inventory/CreateInventoryItemUnitTest.java)
- [CreateMeasurementUnitUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/inventory/CreateMeasurementUnitUnitTest.java)
- [CreateProductCategoryUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/inventory/CreateProductCategoryUnitTest.java)
- [CreateProductTypeUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/inventory/CreateProductTypeUnitTest.java)
- [CreateSupplierUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/inventory/CreateSupplierUnitTest.java)
- [CreateWarehouseCategoryUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/inventory/CreateWarehouseCategoryUnitTest.java)
- [InternalStockVoucherBusinessUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/inventory/InternalStockVoucherBusinessUnitTest.java)
- [UpdateBrandUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/inventory/UpdateBrandUnitTest.java)
- [UpdateCustomerContactUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/inventory/UpdateCustomerContactUnitTest.java)
- [UpdateInventoryItemUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/inventory/UpdateInventoryItemUnitTest.java)
- [UpdateMeasurementUnitUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/inventory/UpdateMeasurementUnitUnitTest.java)
- [UpdateProductCategoryUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/inventory/UpdateProductCategoryUnitTest.java)
- [UpdateProductTypeUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/inventory/UpdateProductTypeUnitTest.java)
- [UpdateSupplierUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/inventory/UpdateSupplierUnitTest.java)
- [UpdateWarehouseCategoryUnitTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/unit/inventory/UpdateWarehouseCategoryUnitTest.java)
- [VoiceSttIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/VoiceSttIntegrationTest.java)
- [WarehouseCategoryIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/WarehouseCategoryIntegrationTest.java)
- [WarehouseResponsibilityIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/WarehouseResponsibilityIntegrationTest.java)
- [WebPushIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/WebPushIntegrationTest.java)
- [WebSocketRealtimeSyncIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/WebSocketRealtimeSyncIntegrationTest.java)
- [WorkAssignmentIntegrationTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/WorkAssignmentIntegrationTest.java)
- [WorkerTaskStockDeductionTest.java](../../backendFarmShift/src/test/java/com/farmshift/backendFarmShift/WorkerTaskStockDeductionTest.java)

## frontend_services

- [aiAssistantService.js](../../frontendFarmShift/src/services/aiAssistantService.js)
- [authService.js](../../frontendFarmShift/src/services/authService.js)
- [brandService.js](../../frontendFarmShift/src/services/brandService.js)
- [cachePolicy.js](../../frontendFarmShift/src/services/cachePolicy.js)
- [customerContactService.js](../../frontendFarmShift/src/services/customerContactService.js)
- [cycleDiseaseService.js](../../frontendFarmShift/src/services/cycleDiseaseService.js)
- [cycleService.js](../../frontendFarmShift/src/services/cycleService.js)
- [dailyPlanService.js](../../frontendFarmShift/src/services/dailyPlanService.js)
- [dashboardService.js](../../frontendFarmShift/src/services/dashboardService.js)
- [dataCache.js](../../frontendFarmShift/src/services/dataCache.js)
- [debtService.js](../../frontendFarmShift/src/services/debtService.js)
- [employeeService.js](../../frontendFarmShift/src/services/employeeService.js)
- [esp32MqttService.js](../../frontendFarmShift/src/services/esp32MqttService.js)
- [farmAreaService.js](../../frontendFarmShift/src/services/farmAreaService.js)
- [farmingProgramService.js](../../frontendFarmShift/src/services/farmingProgramService.js)
- [farmService.js](../../frontendFarmShift/src/services/farmService.js)
- [fileService.js](../../frontendFarmShift/src/services/fileService.js)
- [internalStockService.js](../../frontendFarmShift/src/services/internalStockService.js)
- [inventoryItemService.js](../../frontendFarmShift/src/services/inventoryItemService.js)
- [iotSession.js](../../frontendFarmShift/src/services/iotSession.js)
- [localSalesStorage.js](../../frontendFarmShift/src/services/localSalesStorage.js)
- [measurementUnitService.js](../../frontendFarmShift/src/services/measurementUnitService.js)
- [productCategoryService.js](../../frontendFarmShift/src/services/productCategoryService.js)
- [productTypeService.js](../../frontendFarmShift/src/services/productTypeService.js)
- [purchaseService.js](../../frontendFarmShift/src/services/purchaseService.js)
- [realtimeSocket.js](../../frontendFarmShift/src/services/realtimeSocket.js)
- [reportService.js](../../frontendFarmShift/src/services/reportService.js)
- [rolePermissionService.js](../../frontendFarmShift/src/services/rolePermissionService.js)
- [salesCustomerService.js](../../frontendFarmShift/src/services/salesCustomerService.js)
- [specificationService.js](../../frontendFarmShift/src/services/specificationService.js)
- [supplierService.js](../../frontendFarmShift/src/services/supplierService.js)
- [transferCategoryService.js](../../frontendFarmShift/src/services/transferCategoryService.js)
- [userService.js](../../frontendFarmShift/src/services/userService.js)
- [warehouseCategoryService.js](../../frontendFarmShift/src/services/warehouseCategoryService.js)
- [warehouseResponsibilityService.js](../../frontendFarmShift/src/services/warehouseResponsibilityService.js)
- [webPushClient.js](../../frontendFarmShift/src/services/webPushClient.js)
- [weightSlipService.js](../../frontendFarmShift/src/services/weightSlipService.js)
- [workAssignmentService.js](../../frontendFarmShift/src/services/workAssignmentService.js)

## frontend_utils

- [aiChatStorage.js](../../frontendFarmShift/src/utils/aiChatStorage.js)
- [api.js](../../frontendFarmShift/src/utils/api.js)
- [audioRecorder.js](../../frontendFarmShift/src/utils/audioRecorder.js)
- [authStorage.js](../../frontendFarmShift/src/utils/authStorage.js)
- [clientSession.js](../../frontendFarmShift/src/utils/clientSession.js)
- [contactPhone.js](../../frontendFarmShift/src/utils/contactPhone.js)
- [cycleHistoryGroups.js](../../frontendFarmShift/src/utils/cycleHistoryGroups.js)
- [inventoryEvents.js](../../frontendFarmShift/src/utils/inventoryEvents.js)
- [inventoryGroups.js](../../frontendFarmShift/src/utils/inventoryGroups.js)
- [permissionDefaults.js](../../frontendFarmShift/src/utils/permissionDefaults.js)
- [permissionRoutes.js](../../frontendFarmShift/src/utils/permissionRoutes.js)
- [salesLines.js](../../frontendFarmShift/src/utils/salesLines.js)
- [salesOcr.js](../../frontendFarmShift/src/utils/salesOcr.js)
- [selectFormatters.js](../../frontendFarmShift/src/utils/selectFormatters.js)
- [systemMessages.js](../../frontendFarmShift/src/utils/systemMessages.js)
- [userMessages.js](../../frontendFarmShift/src/utils/userMessages.js)
- [vietnameseValidation.js](../../frontendFarmShift/src/utils/vietnameseValidation.js)
- [vietnameseWords.js](../../frontendFarmShift/src/utils/vietnameseWords.js)
- [warehouseCategoryOrder.js](../../frontendFarmShift/src/utils/warehouseCategoryOrder.js)

## frontend_tests

- [aiChatbotSecurity.test.jsx](../../frontendFarmShift/src/__tests__/aiChatbotSecurity.test.jsx)
- [aiChatboxUxAndSuggestions.test.jsx](../../frontendFarmShift/src/__tests__/aiChatboxUxAndSuggestions.test.jsx)
- [areaWarehouses.test.jsx](../../frontendFarmShift/src/__tests__/areaWarehouses.test.jsx)
- [authSession.test.jsx](../../frontendFarmShift/src/__tests__/authSession.test.jsx)
- [avatarUpload.test.jsx](../../frontendFarmShift/src/__tests__/avatarUpload.test.jsx)
- [barnDetail.test.jsx](../../frontendFarmShift/src/__tests__/barnDetail.test.jsx)
- [barnJournal.test.jsx](../../frontendFarmShift/src/__tests__/barnJournal.test.jsx)
- [barnResponsibilities.test.jsx](../../frontendFarmShift/src/__tests__/barnResponsibilities.test.jsx)
- [brands.test.jsx](../../frontendFarmShift/src/__tests__/brands.test.jsx)
- [cacheConsistency.test.js](../../frontendFarmShift/src/__tests__/cacheConsistency.test.js)
- [contactPhone.test.js](../../frontendFarmShift/src/__tests__/contactPhone.test.js)
- [customerContacts.test.jsx](../../frontendFarmShift/src/__tests__/customerContacts.test.jsx)
- [cycleHistory.test.jsx](../../frontendFarmShift/src/__tests__/cycleHistory.test.jsx)
- [dailyPlanCard.test.jsx](../../frontendFarmShift/src/__tests__/dailyPlanCard.test.jsx)
- [dashboard.test.jsx](../../frontendFarmShift/src/__tests__/dashboard.test.jsx)
- [dataCache.test.jsx](../../frontendFarmShift/src/__tests__/dataCache.test.jsx)
- [dateInput.test.jsx](../../frontendFarmShift/src/__tests__/dateInput.test.jsx)
- [diseaseLog.test.jsx](../../frontendFarmShift/src/__tests__/diseaseLog.test.jsx)
- [dynamicValidation.test.jsx](../../frontendFarmShift/src/__tests__/dynamicValidation.test.jsx)
- [employeeManagementModal.test.jsx](../../frontendFarmShift/src/__tests__/employeeManagementModal.test.jsx)
- [farmAreas.test.jsx](../../frontendFarmShift/src/__tests__/farmAreas.test.jsx)
- [farmingPrograms.test.jsx](../../frontendFarmShift/src/__tests__/farmingPrograms.test.jsx)
- [farmSettings.test.jsx](../../frontendFarmShift/src/__tests__/farmSettings.test.jsx)
- [fcrComparison.test.jsx](../../frontendFarmShift/src/__tests__/fcrComparison.test.jsx)
- [flockImportSupplier.test.jsx](../../frontendFarmShift/src/__tests__/flockImportSupplier.test.jsx)
- [fullSystemSweep.test.jsx](../../frontendFarmShift/src/__tests__/fullSystemSweep.test.jsx)
- [internalStock.test.jsx](../../frontendFarmShift/src/__tests__/internalStock.test.jsx)
- [inventoryCrud.test.jsx](../../frontendFarmShift/src/__tests__/inventoryCrud.test.jsx)
- [inventoryGroups.test.js](../../frontendFarmShift/src/__tests__/inventoryGroups.test.js)
- [inventoryWarehouseTabs.test.jsx](../../frontendFarmShift/src/__tests__/inventoryWarehouseTabs.test.jsx)
- [invoiceImagePreview.test.jsx](../../frontendFarmShift/src/__tests__/invoiceImagePreview.test.jsx)
- [iot.test.jsx](../../frontendFarmShift/src/__tests__/iot.test.jsx)
- [iotSession.test.js](../../frontendFarmShift/src/__tests__/iotSession.test.js)
- [legacyDashboardPermissions.test.jsx](../../frontendFarmShift/src/__tests__/legacyDashboardPermissions.test.jsx)
- [localPagination.test.jsx](../../frontendFarmShift/src/__tests__/localPagination.test.jsx)
- [localSalesStorage.test.js](../../frontendFarmShift/src/__tests__/localSalesStorage.test.js)
- [mealSchedule.test.jsx](../../frontendFarmShift/src/__tests__/mealSchedule.test.jsx)
- [measurementUnits.test.jsx](../../frontendFarmShift/src/__tests__/measurementUnits.test.jsx)
- [mediaCamera.test.jsx](../../frontendFarmShift/src/__tests__/mediaCamera.test.jsx)
- [notificationDropdown.test.jsx](../../frontendFarmShift/src/__tests__/notificationDropdown.test.jsx)
- [productCategories.test.jsx](../../frontendFarmShift/src/__tests__/productCategories.test.jsx)
- [productTypes.test.jsx](../../frontendFarmShift/src/__tests__/productTypes.test.jsx)
- [programExport.test.jsx](../../frontendFarmShift/src/__tests__/programExport.test.jsx)
- [purchaseInvoiceTemplate.test.jsx](../../frontendFarmShift/src/__tests__/purchaseInvoiceTemplate.test.jsx)
- [purchaseRowActions.test.jsx](../../frontendFarmShift/src/__tests__/purchaseRowActions.test.jsx)
- [purchases.test.jsx](../../frontendFarmShift/src/__tests__/purchases.test.jsx)
- [realtimeSync.test.jsx](../../frontendFarmShift/src/__tests__/realtimeSync.test.jsx)
- [reports.test.jsx](../../frontendFarmShift/src/__tests__/reports.test.jsx)
- [responsiveDataTable.test.jsx](../../frontendFarmShift/src/__tests__/responsiveDataTable.test.jsx)
- [responsiveShell.test.jsx](../../frontendFarmShift/src/__tests__/responsiveShell.test.jsx)
- [roleBasedNavigation.test.jsx](../../frontendFarmShift/src/__tests__/roleBasedNavigation.test.jsx)
- [rolePermissionsEditor.test.jsx](../../frontendFarmShift/src/__tests__/rolePermissionsEditor.test.jsx)
- [salesCreatePage.test.jsx](../../frontendFarmShift/src/__tests__/salesCreatePage.test.jsx)
- [salesInvoiceTemplate.test.jsx](../../frontendFarmShift/src/__tests__/salesInvoiceTemplate.test.jsx)
- [salesOcr.test.js](../../frontendFarmShift/src/__tests__/salesOcr.test.js)
- [sidebarScroll.test.jsx](../../frontendFarmShift/src/__tests__/sidebarScroll.test.jsx)
- [stockPlanning.test.jsx](../../frontendFarmShift/src/__tests__/stockPlanning.test.jsx)
- [suppliers.test.jsx](../../frontendFarmShift/src/__tests__/suppliers.test.jsx)
- [tabCacheIntegration.test.jsx](../../frontendFarmShift/src/__tests__/tabCacheIntegration.test.jsx)
- [todayTasks.test.jsx](../../frontendFarmShift/src/__tests__/todayTasks.test.jsx)
- [transferCategories.test.jsx](../../frontendFarmShift/src/__tests__/transferCategories.test.jsx)
- [userMessages.test.jsx](../../frontendFarmShift/src/__tests__/userMessages.test.jsx)
- [uxPolishComponents.test.jsx](../../frontendFarmShift/src/__tests__/uxPolishComponents.test.jsx)
- [voiceAssistant.test.jsx](../../frontendFarmShift/src/__tests__/voiceAssistant.test.jsx)
- [voiceRecorder.test.jsx](../../frontendFarmShift/src/__tests__/voiceRecorder.test.jsx)
- [warehouseCategories.test.jsx](../../frontendFarmShift/src/__tests__/warehouseCategories.test.jsx)
- [warehouseResponsibilities.test.jsx](../../frontendFarmShift/src/__tests__/warehouseResponsibilities.test.jsx)
- [webPush.test.jsx](../../frontendFarmShift/src/__tests__/webPush.test.jsx)
- [weightSlipCapture.test.jsx](../../frontendFarmShift/src/__tests__/weightSlipCapture.test.jsx)
- [weightSlipPreview.test.jsx](../../frontendFarmShift/src/__tests__/weightSlipPreview.test.jsx)
- [workAssignment.test.jsx](../../frontendFarmShift/src/__tests__/workAssignment.test.jsx)
- [workAssignmentCache.test.js](../../frontendFarmShift/src/__tests__/workAssignmentCache.test.js)
- [AccountView.test.jsx](../../frontendFarmShift/src/features/farmshift/AccountView.test.jsx)

## ai_services

- [agent_tools.py](../../aiServiceFarmShift/app/services/agent_tools.py)
- [document_loader.py](../../aiServiceFarmShift/app/services/document_loader.py)
- [ocr_service.py](../../aiServiceFarmShift/app/services/ocr_service.py)
- [phonetic_postprocess.py](../../aiServiceFarmShift/app/services/phonetic_postprocess.py)
- [stt_postprocess.py](../../aiServiceFarmShift/app/services/stt_postprocess.py)
- [voice_hallucination_guard.py](../../aiServiceFarmShift/app/services/voice_hallucination_guard.py)
- [voice_service.py](../../aiServiceFarmShift/app/services/voice_service.py)
- [weight_slip_images.py](../../aiServiceFarmShift/app/services/weight_slip_images.py)
- [weight_slip_ocr.py](../../aiServiceFarmShift/app/services/weight_slip_ocr.py)

## ai_test_files

- [test_eval_pipeline.py](../../aiServiceFarmShift/tests/test_eval_pipeline.py)
- [test_handwriting_ocr.py](../../aiServiceFarmShift/tests/test_handwriting_ocr.py)
- [test_invoice_line_discount.py](../../aiServiceFarmShift/tests/test_invoice_line_discount.py)
- [test_invoice_model_compatibility.py](../../aiServiceFarmShift/tests/test_invoice_model_compatibility.py)
- [test_invoice_ocr.py](../../aiServiceFarmShift/tests/test_invoice_ocr.py)
- [test_invoice_total_reconciliation.py](../../aiServiceFarmShift/tests/test_invoice_total_reconciliation.py)
- [test_sales_ocr_benchmark.py](../../aiServiceFarmShift/tests/test_sales_ocr_benchmark.py)
- [test_sales_ocr_model_payload.py](../../aiServiceFarmShift/tests/test_sales_ocr_model_payload.py)
- [test_sales_template_v2.py](../../aiServiceFarmShift/tests/test_sales_template_v2.py)
- [test_training_pipeline.py](../../aiServiceFarmShift/tests/test_training_pipeline.py)
- [test_voice_stt_pipeline.py](../../aiServiceFarmShift/tests/test_voice_stt_pipeline.py)
- [test_weight_slip_ocr.py](../../aiServiceFarmShift/tests/test_weight_slip_ocr.py)
