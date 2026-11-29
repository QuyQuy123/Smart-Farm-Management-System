import { toUserMessage } from './userMessages';

/** Browser validation uses the browser's locale unless we provide our own text. */
export function installVietnameseValidation(root = document) {
  const ownMessages = new WeakSet();
  const onInvalid = event => {
    const input = event.target;
    if (typeof input?.setCustomValidity !== 'function') return;
    if (ownMessages.has(input)) input.setCustomValidity('');
    const validity = input.validity;
    const wasCustomError = validity.customError;
    let message;
    if (validity.customError) message = toUserMessage(input.validationMessage, 'Giá trị không hợp lệ. Vui lòng kiểm tra lại.');
    else if (validity.valueMissing) message = 'Vui lòng điền thông tin bắt buộc.';
    else if (validity.typeMismatch && input.type === 'email') message = 'Vui lòng nhập địa chỉ email hợp lệ.';
    else if (validity.typeMismatch && input.type === 'url') message = 'Vui lòng nhập đường dẫn hợp lệ.';
    else if (validity.rangeUnderflow) message = `Giá trị phải lớn hơn hoặc bằng ${input.min}.`;
    else if (validity.rangeOverflow) message = `Giá trị phải nhỏ hơn hoặc bằng ${input.max}.`;
    else if (validity.tooShort) message = `Vui lòng nhập ít nhất ${input.minLength} ký tự.`;
    else if (validity.tooLong) message = `Vui lòng nhập không quá ${input.maxLength} ký tự.`;
    else if (validity.patternMismatch || validity.badInput || validity.stepMismatch) message = 'Giá trị không đúng định dạng. Vui lòng kiểm tra lại.';
    else return;
    input.setCustomValidity(message);
    if (!wasCustomError || ownMessages.has(input)) ownMessages.add(input);
  };
  const clear = event => {
    if (ownMessages.has(event.target)) {
      event.target.setCustomValidity('');
      ownMessages.delete(event.target);
    }
  };
  root.addEventListener('invalid', onInvalid, true);
  root.addEventListener('input', clear, true);
  root.addEventListener('change', clear, true);
  return () => {
    root.removeEventListener('invalid', onInvalid, true);
    root.removeEventListener('input', clear, true);
    root.removeEventListener('change', clear, true);
  };
}
