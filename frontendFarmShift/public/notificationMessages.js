/* Classic-script helper: push delivery also runs while the SPA is closed. */
self.farmshiftNotificationText = (value, fallback) => {
  const text = String(value ?? '')
    .replace(/[([]\s*(?:mã\s*(?:lỗi\s*)?[:：]?\s*)?MSG\s*\d+(?:\s*[/,;|&-]\s*(?:MSG\s*)?\d+)*\s*[)\]]/gi, '')
    .replace(/\bMSG\s*\d+\b\s*[:：-]?\s*/gi, '')
    .replace(/[^\S\r\n]+([.,;!?])/g, '$1')
    .replace(/[^\S\r\n]{2,}/g, ' ').trim();
  if (!text) return fallback;
  if (/[ăâđêôơưĂÂĐÊÔƠƯ\u1EA0-\u1EF9àáèéìíòóùúỳýÀÁÈÉÌÍÒÓÙÚỲÝ]/u.test(text)) return text;
  if (/\p{L}/u.test(text) && !/^(?:FarmShift|[\d\s.,%°:+/()-]+(?:kg|con|°C)?)$/i.test(text)) return fallback;
  return text;
};
