/**
 * Shared layout shell (sidebar, topbar, auth session guard, notifications badge,
 * database status pill, logout / switch account).
 */
(function (window) {
  var ICONS = {
    dashboard: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9"><rect x="3" y="3" width="7" height="9" rx="1.5"/><rect x="14" y="3" width="7" height="5" rx="1.5"/><rect x="14" y="12" width="7" height="9" rx="1.5"/><rect x="3" y="16" width="7" height="5" rx="1.5"/></svg>',
    tickets: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9"><path d="M2 9a3 3 0 0 1 0 6v2a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-2a3 3 0 0 1 0-6V7a2 2 0 0 0-2-2H4a2 2 0 0 0-2 2Z"/><path d="M13 5v2M13 17v2M13 11v2"/></svg>',
    assets: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9"><rect x="2" y="3" width="20" height="14" rx="2"/><path d="M8 21h8M12 17v4"/></svg>',
    kb: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9"><path d="M4 19.5v-15A2.5 2.5 0 0 1 6.5 2H20v20H6.5a2.5 2.5 0 0 1 0-5H20"/></svg>',
    notifications: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9"><path d="M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9"/><path d="M10.3 21a1.94 1.94 0 0 0 3.4 0"/></svg>',
    employees: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9"><path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M22 21v-2a4 4 0 0 0-3-3.87"/><path d="M16 3.13a4 4 0 0 1 0 7.75"/></svg>',
    technicians: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9"><path d="M14.7 6.3a1 1 0 0 0 0 1.4l1.6 1.6a1 1 0 0 0 1.4 0l3.77-3.77a6 6 0 0 1-7.94 7.94l-6.91 6.91a2.12 2.12 0 0 1-3-3l6.91-6.91a6 6 0 0 1 7.94-7.94l-3.76 3.76z"/></svg>',
    departments: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9"><rect x="4" y="2" width="16" height="20" rx="2"/><path d="M9 22v-4h6v4M8 6h.01M16 6h.01M12 6h.01M12 10h.01M12 14h.01"/></svg>',
    reports: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9"><line x1="18" y1="20" x2="18" y2="10"/><line x1="12" y1="20" x2="12" y2="4"/><line x1="6" y1="20" x2="6" y2="14"/></svg>',
    changes: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9"><circle cx="18" cy="18" r="3"/><circle cx="6" cy="6" r="3"/><path d="M13 6h3a2 2 0 0 1 2 2v7M6 9v12"/></svg>',
    admin: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9"><circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 1 1-4 0v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 1 1 0-4h.09A1.65 1.65 0 0 0 4.6 9"/></svg>',
    users: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9"><path d="M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M23 21v-2a4 4 0 0 0-3-3.87"/><path d="M16 3.13a4 4 0 0 1 0 7.75"/></svg>',
    settings: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9"><line x1="4" y1="21" x2="4" y2="14"/><line x1="4" y1="10" x2="4" y2="3"/><line x1="12" y1="21" x2="12" y2="12"/><line x1="12" y1="8" x2="12" y2="3"/><line x1="20" y1="21" x2="20" y2="16"/><line x1="20" y1="12" x2="20" y2="3"/><line x1="1" y1="14" x2="7" y2="14"/><line x1="9" y1="8" x2="15" y2="8"/><line x1="17" y1="16" x2="23" y2="16"/></svg>',
    audit: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9"><path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/><path d="m9 12 2 2 4-4"/></svg>',
    profile: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9"><path d="M20 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2"/><circle cx="12" cy="7" r="4"/></svg>',
    switchAcc: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9"><path d="m17 2 4 4-4 4"/><path d="M3 11v-1a4 4 0 0 1 4-4h14"/><path d="m7 22-4-4 4-4"/><path d="M21 13v1a4 4 0 0 1-4 4H3"/></svg>',
    logout: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9"><path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4"/><polyline points="16 17 21 12 16 7"/><line x1="21" y1="12" x2="9" y2="12"/></svg>',
    menu: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9"><line x1="4" y1="6" x2="20" y2="6"/><line x1="4" y1="12" x2="20" y2="12"/><line x1="4" y1="18" x2="20" y2="18"/></svg>',
  };

  function navLink(href, key, label, activeKey, extraHtml) {
    return '<a class="nav-item ' + (activeKey === key ? 'active' : '') + '" href="' + href + '">' +
      ICONS[key] + '<span>' + EITSOM.esc(label) + '</span>' + (extraHtml || '') + '</a>';
  }

  async function doLogout() {
    try {
      await EITSOM.api.post('/auth/logout', {});
    } catch (e) {
      // Proceed to login screen anyway
    }
    window.location.href = 'index.html';
  }

  async function initPage(options) {
    options = options || {};
    var activeKey = options.activeKey || 'dashboard';
    var pageTitle = options.title || 'EITSOM';
    var pageSubtitle = options.subtitle || '';
    var requireStaff = Boolean(options.requireStaff);
    var requireAdmin = Boolean(options.requireAdmin);

    var user;
    try {
      var me = await EITSOM.api.get('/auth/me');
      user = me.data;
    } catch (e) {
      window.location.href = 'index.html';
      return null;
    }

    var isAdmin = user.role === 'ADMIN';
    var isTech = user.role === 'TECHNICIAN';
    var isStaff = isAdmin || isTech;

    if (requireAdmin && !isAdmin) {
      EITSOM.toast('Administrator access required', 'error');
      window.location.href = 'dashboard.html';
      return null;
    }
    if (requireStaff && !isStaff) {
      EITSOM.toast('Staff access required', 'error');
      window.location.href = 'dashboard.html';
      return null;
    }

    var sidebarHtml =
      '<div class="sidebar-brand">' +
        '<div class="brand-mark">EI</div>' +
        '<div class="brand-text"><h1>EITSOM</h1><span>Enterprise ITSM Suite</span></div>' +
      '</div>' +
      '<nav class="sidebar-nav">' +
        '<div class="nav-section-label">Workspace</div>' +
        navLink('dashboard.html', 'dashboard', 'Dashboard', activeKey) +
        navLink('tickets.html', 'tickets', isAdmin ? 'All Tickets' : isTech ? 'Assigned Tickets' : 'My Tickets', activeKey) +
        navLink('assets.html', 'assets', isStaff ? 'Asset Management' : 'My Assets', activeKey) +
        navLink('kb.html', 'kb', 'Knowledge Base', activeKey) +
        navLink('notifications.html', 'notifications', 'Notifications', activeKey, '<span id="sidebar-unread" class="sidebar-nav-badge hidden">0</span>') +
        (isStaff
          ? '<div class="nav-section-label">IT Operations</div>' +
            navLink('employees.html', 'employees', 'Employees', activeKey) +
            navLink('technicians.html', 'technicians', 'Technicians', activeKey) +
            navLink('departments.html', 'departments', 'Departments', activeKey) +
            navLink('reports.html', 'reports', 'Reports & Analytics', activeKey) +
            navLink('changes.html', 'changes', 'Change Requests', activeKey)
          : '') +
        (isAdmin
          ? '<div class="nav-section-label">Administration</div>' +
            navLink('admin.html', 'admin', 'Admin Panel', activeKey) +
            navLink('users.html', 'users', 'User Management', activeKey) +
            navLink('audit.html', 'audit', 'Audit Logs', activeKey) +
            navLink('settings.html', 'settings', 'System Settings', activeKey)
          : '') +
        '<div class="nav-section-label">Account</div>' +
        navLink('profile.html', 'profile', 'My Profile', activeKey) +
        '<button type="button" class="nav-item" id="btn-switch-account">' + ICONS.switchAcc + '<span>Switch Account</span></button>' +
      '</nav>' +
      '<div class="sidebar-footer">' +
        '<div class="user-chip">' +
          '<a href="profile.html" class="avatar" style="text-decoration:none;">' + EITSOM.esc(EITSOM.getInitials(user.fullName)) + '</a>' +
          '<a href="profile.html" class="user-chip-info" style="text-decoration:none;">' +
            '<div class="user-chip-name">' + EITSOM.esc(user.fullName) + '</div>' +
            '<div class="user-chip-role">' + EITSOM.esc(EITSOM.humanize(user.role)) + '</div>' +
          '</a>' +
          '<button type="button" class="icon-btn-dark" id="btn-logout" title="Sign out">' + ICONS.logout + '</button>' +
        '</div>' +
      '</div>';

    var sidebar = document.getElementById('app-sidebar');
    if (sidebar) sidebar.innerHTML = sidebarHtml;

    var topbar = document.getElementById('app-topbar');
    if (topbar) {
      topbar.innerHTML =
        '<div class="topbar-left">' +
          '<button type="button" class="mobile-menu-btn" id="btn-menu" aria-label="Toggle menu">' + ICONS.menu + '</button>' +
          '<div>' +
            '<h2 class="topbar-title">' + EITSOM.esc(pageTitle) + '</h2>' +
            '<div class="topbar-subtitle">' + EITSOM.esc(pageSubtitle) + '</div>' +
          '</div>' +
        '</div>' +
        '<div class="topbar-right">' +
          '<a href="notifications.html" class="notif-btn" title="Notifications">' +
            ICONS.notifications +
            '<span id="topbar-unread" class="notif-badge hidden">0</span>' +
          '</a>' +
          '<span class="db-pill" id="db-pill"><span class="status-dot"></span>MySQL Live</span>' +
        '</div>';
    }

    var menuBtn = document.getElementById('btn-menu');
    if (menuBtn && sidebar) {
      menuBtn.addEventListener('click', function () { sidebar.classList.toggle('open'); });
    }
    var logoutBtn = document.getElementById('btn-logout');
    if (logoutBtn) logoutBtn.addEventListener('click', doLogout);
    var switchBtn = document.getElementById('btn-switch-account');
    if (switchBtn) switchBtn.addEventListener('click', doLogout);

    // Check DB status and unread notifications in background
    EITSOM.api.health().then(function (h) {
      var pill = document.getElementById('db-pill');
      if (pill && !h.ok) {
        pill.innerHTML = '<span class="status-dot offline"></span>DB Offline';
      }
    });
    refreshUnread();

    return { user: user, isAdmin: isAdmin, isTechnician: isTech, isStaff: isStaff };
  }

  function refreshUnread() {
    EITSOM.api.get('/notifications', { unreadOnly: 'true', limit: 1 })
      .then(function (res) {
        updateUnreadBadges((res.data && res.data.unreadCount) || 0);
      })
      .catch(function () {});
  }

  function updateUnreadBadges(count) {
    ['sidebar-unread', 'topbar-unread'].forEach(function (id) {
      var el = document.getElementById(id);
      if (!el) return;
      if (count > 0) {
        el.textContent = count > 99 ? '99+' : String(count);
        el.classList.remove('hidden');
      } else {
        el.classList.add('hidden');
      }
    });
  }

  window.EITSOMLayout = {
    initPage: initPage,
    refreshUnread: refreshUnread,
    updateUnreadBadges: updateUnreadBadges,
    logout: doLogout,
  };
})(window);
