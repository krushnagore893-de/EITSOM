/**
 * Shared client-side form validation mirroring backend com.eitsom.util.ValidationUtil.
 * Strips invisible Unicode characters and normalizes email addresses before checking.
 */
(function (window) {
  var INVISIBLE_RE = /[\u00A0\u1680\u2000-\u200D\u202F\u205F\u3000\uFEFF]/g;
  var EMAIL_RE = /^[A-Za-z0-9](?:[A-Za-z0-9._%+-]{0,62}[A-Za-z0-9])?@[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?(?:\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)*\.[A-Za-z]{2,24}$/;

  function cleanText(val) {
    return String(val == null ? '' : val).replace(INVISIBLE_RE, ' ').trim();
  }

  function sanitizeEmail(val) {
    return String(val == null ? '' : val).replace(INVISIBLE_RE, '').trim().toLowerCase();
  }

  function isValidEmail(val) {
    var cleaned = sanitizeEmail(val);
    if (!cleaned || cleaned.length > 254 || cleaned.indexOf('..') !== -1) {
      return false;
    }
    return EMAIL_RE.test(cleaned);
  }

  function setFieldError(inputEl, message) {
    if (!inputEl) return;
    if (message) {
      inputEl.classList.add('invalid');
    } else {
      inputEl.classList.remove('invalid');
    }
    var errEl = inputEl.parentNode ? inputEl.parentNode.querySelector('.field-error') : null;
    if (errEl) {
      errEl.textContent = message || '';
    }
  }

  function clearFormErrors(formEl) {
    if (!formEl) return;
    formEl.querySelectorAll('.invalid').forEach(function (el) { el.classList.remove('invalid'); });
    formEl.querySelectorAll('.field-error').forEach(function (el) { el.textContent = ''; });
  }

  window.EITSOMValidate = {
    cleanText: cleanText,
    sanitizeEmail: sanitizeEmail,
    isValidEmail: isValidEmail,
    setFieldError: setFieldError,
    clearFormErrors: clearFormErrors,
  };
})(window);
