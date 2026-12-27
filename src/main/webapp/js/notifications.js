(async function () {
  var ctx = await EITSOMLayout.initPage({
    activeKey: 'notifications',
    title: 'Notifications',
    subtitle: 'Ticket creations, assignments, status updates & resolution alerts',
  });
  if (!ctx) return;

  var unreadOnly = false;

  async function load() {
    var listEl = document.getElementById('notifications-list');
    try {
      var res = await EITSOM.api.get('/notifications', { unreadOnly: unreadOnly ? 'true' : 'false', limit: 100 });
      var items = (res.data && res.data.items) || [];
      var unread = (res.data && res.data.unreadCount) || 0;
      document.getElementById('btn-tab-unread').textContent = 'Unread (' + unread + ')';
      EITSOMLayout.updateUnreadBadges(unread);
      var markAllBtn = document.getElementById('btn-mark-all');
      if (unread > 0) markAllBtn.classList.remove('hidden'); else markAllBtn.classList.add('hidden');

      if (!items.length) {
        listEl.innerHTML = '<div class="empty-state"><h3>You\'re all caught up</h3><p>Ticket creations, assignments, status updates, and resolutions appear here.</p></div>';
        return;
      }
      listEl.innerHTML = items.map(function (n) {
        return '<div class="notif-item ' + (n.read ? '' : 'unread') + '">' +
          '<div style="flex:1;">' +
            '<div style="display:flex;align-items:center;gap:8px;margin-bottom:4px;flex-wrap:wrap;">' + EITSOM.badge(n.type) + '<strong style="font-size:13.5px;">' + EITSOM.esc(n.title) + '</strong>' + (!n.read ? ' <span class="badge blue">New</span>' : '') + '</div>' +
            '<div style="font-size:13px;color:var(--text-secondary);margin-bottom:4px;">' + EITSOM.esc(n.message) + '</div>' +
            '<div style="font-size:11.5px;color:var(--text-muted);">' + EITSOM.formatDateTime(n.createdAt) + '</div>' +
          '</div>' +
          '<div class="actions-cell">' +
            (n.ticketId ? '<a class="btn btn-secondary btn-sm" href="tickets.html?id=' + n.ticketId + '" data-read-link="' + n.id + '">Open Ticket</a>' : '') +
            (!n.read ? '<button type="button" class="btn btn-ghost btn-sm" data-read="' + n.id + '">Mark Read</button>' : '') +
          '</div></div>';
      }).join('');

      listEl.querySelectorAll('[data-read]').forEach(function (b) {
        b.addEventListener('click', async function () {
          try { await EITSOM.api.post('/notifications/' + b.getAttribute('data-read') + '/read', {}); load(); }
          catch (err) { EITSOM.toast(err.message, 'error'); }
        });
      });
      listEl.querySelectorAll('[data-read-link]').forEach(function (link) {
        link.addEventListener('click', async function (e) {
          var id = link.getAttribute('data-read-link');
          var href = link.getAttribute('href');
          if (!id || !href) return;
          e.preventDefault();
          try { await EITSOM.api.post('/notifications/' + id + '/read', {}); } catch (err) {}
          window.location.href = href;
        });
      });
    } catch (err) {
      listEl.innerHTML = '<div class="empty-state"><h3>Unable to load notifications</h3><p>' + EITSOM.esc(err.message) + '</p></div>';
      EITSOM.toast(err.message, 'error');
    }
  }

  document.getElementById('btn-tab-all').addEventListener('click', function () {
    unreadOnly = false;
    this.className = 'btn btn-primary btn-sm';
    document.getElementById('btn-tab-unread').className = 'btn btn-secondary btn-sm';
    load();
  });
  document.getElementById('btn-tab-unread').addEventListener('click', function () {
    unreadOnly = true;
    this.className = 'btn btn-primary btn-sm';
    document.getElementById('btn-tab-all').className = 'btn btn-secondary btn-sm';
    load();
  });
  document.getElementById('btn-refresh').addEventListener('click', load);
  document.getElementById('btn-mark-all').addEventListener('click', async function () {
    try { await EITSOM.api.post('/notifications/read-all', {}); EITSOM.toast('All marked as read', 'success'); load(); }
    catch (err) { EITSOM.toast(err.message, 'error'); }
  });
  load();
})();
