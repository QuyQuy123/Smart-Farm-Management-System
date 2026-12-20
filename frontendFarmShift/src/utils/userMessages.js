import { SYSTEM_MESSAGES } from '../constants/systemMessages';

export const DEFAULT_USER_ERROR = 'Không thể thực hiện thao tác. Vui lòng thử lại.';
const translations = new Map(Object.values(SYSTEM_MESSAGES).map(item => [item.en, item.vi]));
for (const [en, vi] of Object.entries({
  Success: 'Thành công', Error: 'Lỗi', Warning: 'Cảnh báo', Info: 'Thông báo', OK: 'Thành công',
  'Login successful': 'Đăng nhập thành công.',
  'Profile updated successfully': 'Đã cập nhật hồ sơ cá nhân.',
  'Password changed successfully': 'Đổi mật khẩu thành công.',
  'File uploaded successfully': 'Đã tải tệp lên thành công.',
  'Validation failed': 'Dữ liệu không hợp lệ. Vui lòng kiểm tra lại.',
})) translations.set(en, vi);
const vietnamese = /[ăâđêôơưĂÂĐÊÔƠƯ\u1EA0-\u1EF9àáèéìíòóùúỳýÀÁÈÉÌÍÒÓÙÚỲÝ]/u;

/** Remove only internal message markers, preserving business quantities and ordinary parentheses. */
export function stripMessageCodes(value) {
  return String(value ?? '')
    .replace(/[([]\s*(?:mã\s*(?:lỗi\s*)?[:：]?\s*)?MSG\s*\d+(?:\s*[/,;|&-]\s*(?:MSG\s*)?\d+)*\s*[)\]]/gi, '')
    .replace(/\bMSG\s*\d+\b\s*[:：-]?\s*/gi, '')
    .replace(/[^\S\r\n]+([.,;!?])/g, '$1')
    .replace(/[^\S\r\n]{2,}/g, ' ')
    .trim();
}

/** Only pass presentation messages here, never names, notes, IDs or arbitrary business data. */
export function toUserMessage(value, fallback = DEFAULT_USER_ERROR) {
  const raw = typeof value === 'string' ? value.trim() : value instanceof Error ? value.message : '';
  const code = raw.match(/^\s*[([]?\s*(MSG\s*\d+)\s*[)\]]?\s*[.!]?\s*$/i)?.[1]?.replace(/\s/g, '').toUpperCase();
  if (code && SYSTEM_MESSAGES[code]) return SYSTEM_MESSAGES[code].vi;
  if (translations.has(raw)) return translations.get(raw);
  const text = stripMessageCodes(raw);
  if (!text) return fallback;
  if (translations.has(text)) return translations.get(text);
  if (/network error|failed to fetch|load failed|fetch failed|err_network|econnrefused|connection (?:closed|lost|refused)/i.test(text)) {
    return 'Không thể kết nối máy chủ. Vui lòng kiểm tra kết nối mạng và thử lại.';
  }
  if (/timeout|timed out|etimedout|econnaborted/i.test(text)) return 'Yêu cầu xử lý quá thời gian chờ. Vui lòng thử lại.';
  if (/notallowederror|permission denied|permission dismissed/i.test(text)) return 'Quyền truy cập đã bị từ chối. Vui lòng kiểm tra quyền của trình duyệt.';
  if (/notfounderror|requested device not found/i.test(text)) return 'Không tìm thấy thiết bị phù hợp. Vui lòng kiểm tra thiết bị và thử lại.';
  if (/notreadableerror|could not start (?:video|audio) source/i.test(text)) return 'Không thể sử dụng thiết bị. Vui lòng kiểm tra thiết bị có đang được ứng dụng khác sử dụng hay không.';
  if (/request failed with status code|internal server error|bad gateway|service unavailable|gateway timeout|typeerror|syntaxerror|exception:|sqlstate|<html|<!doctype/i.test(text)) return fallback;
  // Unknown provider/library prose must never be displayed as raw English diagnostics.
  if (!vietnamese.test(text) && /\p{L}/u.test(text) && !/^(?:FarmShift|[\d\s.,%°:+/()-]+(?:kg|con|°C)?)$/i.test(text)) return fallback;
  return text;
}

const messageKeys = new Set(['message', 'msg', 'reply', 'detail', 'warning', 'warnings', 'error', 'errors', 'reason']);
const opaqueKeys = new Set(['pendingAction', 'actionContext', 'prefillData', 'parameters', 'params', 'payload']);
const metadataKeys = new Set(['code', 'errorCode', 'messageCode', 'type', 'loc', 'path', 'field', 'input', 'sheet', 'column', 'row']);

/** Normalize only notification fields. Preserve IDs, codes, signed payloads and business text. */
export function normalizeResponseMessages(value, messageContext = false) {
  if (typeof value === 'string') return messageContext ? toUserMessage(value) : value;
  if (Array.isArray(value)) return value.map(item => normalizeResponseMessages(item, messageContext));
  if (!value || typeof value !== 'object' || Object.getPrototypeOf(value) !== Object.prototype) return value;
  return Object.fromEntries(Object.entries(value).map(([key, item]) => [key,
    // Error maps are arbitrary field names, but their values are presentation messages.
    opaqueKeys.has(key) || metadataKeys.has(key) ? item
      : normalizeResponseMessages(item, messageKeys.has(key) || (messageContext && typeof item === 'string')),
  ]));
}

export function normalizeApiError(error) {
  if (error?.code === 'ERR_CANCELED' || error?.name === 'CanceledError' || error?.name === 'AbortError') return error;
  const status = error?.response?.status;
  const fallback = ({
    400: 'Dữ liệu gửi lên không hợp lệ. Vui lòng kiểm tra và thử lại.',
    401: SYSTEM_MESSAGES.MSG06.vi,
    403: SYSTEM_MESSAGES.MSG05.vi,
    404: 'Không tìm thấy dữ liệu được yêu cầu.',
    405: 'Thao tác này không được hỗ trợ.',
    413: 'Tệp tải lên vượt quá dung lượng cho phép.',
    429: 'Bạn gửi quá nhiều yêu cầu. Vui lòng chờ một lát rồi thử lại.',
  })[status] || DEFAULT_USER_ERROR;
  if (error?.response) {
    const data = error.response.data;
    const normalized = normalizeResponseMessages(data);
    // Validation maps, FastAPI detail arrays and gateway HTML need the same safe envelope.
    error.response.data = data && typeof data === 'object' && !Array.isArray(data)
      ? { ...normalized, message: toUserMessage(typeof data.message === 'string' ? data.message : typeof data.detail === 'string' ? data.detail : '', fallback) }
      : { message: fallback };
    if (data?.success === false && data.data && typeof data.data === 'object' && !Array.isArray(data.data)
      && Object.values(data.data).every(item => typeof item === 'string')) {
      error.response.data.data = normalizeResponseMessages(data.data, true);
    }
  }
  error.message = toUserMessage(error?.response?.data?.message || error?.message, fallback);
  return error;
}
