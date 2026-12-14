# Rule 04 — STOMP, IoT, Camera và Web Push

## STOMP/cache

RealtimeSyncInterceptor phát /topic/farm-updates sau mutation API 2xx, dùng X-Client-Id tránh self echo; FE useRealtimeRefresh debounce 200ms, reconnect invalidate toàn farm. AiAssistantController chỉ broadcast sau response executed=true.

Ngoại lệ hiện hành: /api/auth/, /api/ai/, /api/voice/, /api/files/, /api/phone-camera/, /api/iot/, /api/push/, /api/ws; import-excel chỉ broadcast khi mode=commit. **/api/barns/{id}/iot-events và /camera không thuộc /api/iot/**: kiểm tra prefix thực tế trước khi kết luận có bị skip. [Cache map](../references/cache-invalidation-map.md) là bản trích ma trận hiện hành.

## MQTT/telemetry và lịch sử

- esp32MqttService dùng broker TLS WebSocket wss://broker.emqx.io:8084/mqtt, prefix quyquy/iotproject/esp32, qos=0/retain=false/queueQoSZero=false.
- Điều khiển tự động: hysteresis 1°C, chống lặp 10s, chỉ sensor mới <=15s; quá 5 phút báo MSG22. Bật/tắt tay phải tắt automatic của relay. Lịch sử cảm biến 24h/7d ở localStorage, không suy dữ liệu live từ lịch sử.
- IotTelemetryRegistry lưu snapshot live RAM; AI không bịa nhiệt độ khi thiếu/stale.
- **Đã có DB JDBC:** IotEventSchemaUpgrade tạo iot_activation_events (UUID, barn/device/relay/mode, temperature1/3 Double, occurred_at/recorded_at TIMESTAMP WITH TIME ZONE, actor) và barn_cameras (barn_id PK, stream_path). Không có entity JPA cho hai bảng này.
- IotEventController GET/POST /api/barns/{barnId}/iot-events kiểm tra scope qua BarnService; UUID chống ghi lặp, GET page 5 dòng, thứ tự occurred_at DESC/id DESC. IotEventLog đọc skipCache=true.

## Hai luồng camera

1. PhoneCameraController: ghép cặp RAM 8h, publish JPEG <=200KB/khung (FRAME_MS=5s), poll ảnh khoảng 1.200ms; PUT token công khai, thao tác quản lý OWNER.
2. BarnCameraController: GET/PUT /api/barns/{barnId}/camera, streamPath chỉ A-Za-z0-9_- dài 1–100; GET authenticated/scope, PUT OWNER; lưu barn_cameras. Không nhầm cấu hình stream với ảnh RAM của điện thoại.

## Push

WebPushConfig/WebPushService hỗ trợ cấu hình VAPID hoặc fallback deterministic P-256 từ jwt.secret. Subscription active=false khi provider trả 404/410. Bốn preference trên accounts; worker notify_debt_overdue luôn false.

Cảnh báo IoT và DEATH >=5 hoặc >=0,5% chỉ gửi OWNER và WORKER được giao chuồng, có bật preference; không gửi ACCOUNTANT hoặc worker chuồng khác. Cooldown IoT FE 300.000ms mỗi chuồng, MSG34 cho vượt ngưỡng.

GeneralSettingsView/NotificationContext/webPushClient quản lý thiết bị/preference; /notifications cho ALL_ROLES dù /general-settings chỉ OWNER. Service worker import notificationMessages.js để tiếng Việt/ẩn mã MSG khi SPA đóng. Icon favicon.png/favicon.svg; iOS chưa cài PWA cần hướng dẫn cài.
