/**
 * Login & Create Account controller with thorough client-side email, name & password validation.
 */
(function () {
  var mode = 'login';
  var minPasswordLength = 8;
  var allowSelfRegistration = true;
  var form = document.getElementById('auth-form');
  var fullNameGroup = document.getElementById('group-full-name');
  var extraGroup = document.getElementById('group-register-extra');
  var demoSection = document.getElementById('demo-section');
  var titleEl = document.getElementById('auth-title');
  var subtitleEl = document.getElementById('auth-subtitle');
  var submitBtn = document.getElementById('btn-auth-submit');
  var switchText = document.getElementById('auth-switch-text');
  var switchBtn = document.getElementById('btn-auth-toggle');
  var alertBox = document.getElementById('auth-alert');
  var dbAlert = document.getElementById('db-offline-alert');

  var fullNameInput = document.getElementById('input-fullName');
  var emailInput = document.getElementById('input-email');
  var passwordInput = document.getElementById('input-password');
  var jobTitleInput = document.getElementById('input-jobTitle');
  var phoneInput = document.getElementById('input-phone');

  function showAlert(msg, type) {
    if (!msg) {
      alertBox.classList.add('hidden');
      alertBox.textContent = '';
      return;
    }
    alertBox.className = 'alert ' + (type || 'error');
    alertBox.textContent = msg;
    alertBox.classList.remove('hidden');
  }

  function setMode(nextMode) {
    mode = nextMode;
    EITSOMValidate.clearFormErrors(form);
    showAlert('');
    if (mode === 'login') {
      fullNameGroup.classList.add('hidden');
      extraGroup.classList.add('hidden');
      demoSection.classList.remove('hidden');
      titleEl.textContent = 'Sign in to EITSOM';
      subtitleEl.textContent = 'Enter your corporate credentials to access the portal.';
      submitBtn.textContent = 'Sign In';
      passwordInput.placeholder = 'Enter your password';
      switchText.textContent = 'New employee?';
      switchBtn.textContent = 'Create an account';
    } else {
      fullNameGroup.classList.remove('hidden');
      extraGroup.classList.remove('hidden');
      demoSection.classList.add('hidden');
      titleEl.textContent = 'Create Employee Account';
      subtitleEl.textContent = 'Self-service registration creates an Employee requester account.';
      submitBtn.textContent = 'Create Account';
      passwordInput.placeholder = 'Minimum ' + minPasswordLength + ' characters';
      switchText.textContent = 'Already have an account?';
      switchBtn.textContent = 'Sign in';
    }
  }

  var initialMode = (document.body.getAttribute('data-initial-mode') || EITSOM.getParam('mode') || 'login').toLowerCase();
  if (initialMode === 'register') {
    setMode('register');
  }

  // Load public portal settings (self-registration toggle, min password length, portal title)
  EITSOM.api.get('/auth/config')
    .then(function (res) {
      var cfg = res && res.data;
      if (!cfg) return;
      if (typeof cfg.minPasswordLength === 'number' && cfg.minPasswordLength >= 6) {
        minPasswordLength = cfg.minPasswordLength;
        if (mode === 'register') {
          passwordInput.placeholder = 'Minimum ' + minPasswordLength + ' characters';
        }
      }
      if (cfg.portalTitle) {
        var sub = document.getElementById('hero-portal-subtitle');
        if (sub) sub.textContent = cfg.portalTitle;
      }
      if (cfg.allowSelfRegistration === false) {
        allowSelfRegistration = false;
        if (mode === 'register') {
          setMode('login');
          showAlert('Self-registration is currently disabled by your administrator.', 'error');
        }
        switchBtn.classList.add('hidden');
        switchText.textContent = 'Account creation is managed by IT Admin.';
      }
    })
    .catch(function () {});

  switchBtn.addEventListener('click', function () {
    setMode(mode === 'login' ? 'register' : 'login');
  });

  document.querySelectorAll('[data-demo-email]').forEach(function (btn) {
    btn.addEventListener('click', function () {
      setMode('login');
      emailInput.value = btn.getAttribute('data-demo-email');
      passwordInput.value = btn.getAttribute('data-demo-password');
    });
  });

  // Live clear error when user corrects input
  [fullNameInput, emailInput, passwordInput].forEach(function (el) {
    el.addEventListener('input', function () {
      EITSOMValidate.setFieldError(el, '');
    });
  });

  // Check if already signed in & backend DB status
  EITSOM.api.health().then(function (h) {
    if (!h.ok) dbAlert.classList.remove('hidden');
  });

  EITSOM.api.get('/auth/me')
    .then(function (res) {
      if (res && res.data) {
        window.location.href = 'dashboard.html';
      }
    })
    .catch(function () {});

  form.addEventListener('submit', async function (e) {
    e.preventDefault();
    EITSOMValidate.clearFormErrors(form);
    showAlert('');

    var fullName = EITSOMValidate.cleanText(fullNameInput.value);
    var email = EITSOMValidate.sanitizeEmail(emailInput.value);
    var password = passwordInput.value || '';
    var hasError = false;

    // Normalize the displayed input value so user sees trimmed email
    emailInput.value = email;

    if (mode === 'register' && fullName.length < 2) {
      EITSOMValidate.setFieldError(fullNameInput, 'Full name must be at least 2 characters.');
      hasError = true;
    }

    if (!email) {
      EITSOMValidate.setFieldError(emailInput, 'Email address is required.');
      hasError = true;
    } else if (!EITSOMValidate.isValidEmail(email)) {
      EITSOMValidate.setFieldError(emailInput, 'Please enter a valid email address (e.g., name@example.com).');
      hasError = true;
    }

    if (!password) {
      EITSOMValidate.setFieldError(passwordInput, 'Password is required.');
      hasError = true;
    } else if (mode === 'register' && password.length < minPasswordLength) {
      EITSOMValidate.setFieldError(passwordInput, 'Password must be at least ' + minPasswordLength + ' characters long.');
      hasError = true;
    }

    if (mode === 'register' && !allowSelfRegistration) {
      showAlert('Self-registration is currently disabled by your administrator.', 'error');
      return;
    }

    if (hasError) return;

    submitBtn.disabled = true;
    submitBtn.textContent = mode === 'login' ? 'Signing in...' : 'Creating account...';

    try {
      if (mode === 'login') {
        await EITSOM.api.post('/auth/login', { email: email, password: password });
      } else {
        await EITSOM.api.post('/auth/register', {
          fullName: fullName,
          email: email,
          password: password,
          jobTitle: EITSOMValidate.cleanText(jobTitleInput.value),
          phone: EITSOMValidate.cleanText(phoneInput.value),
        });
      }
      window.location.href = 'dashboard.html';
    } catch (err) {
      showAlert(err.message || 'Authentication failed', 'error');
      submitBtn.disabled = false;
      submitBtn.textContent = mode === 'login' ? 'Sign In' : 'Create Account';
    }
  });
})();
