// Smart File Manager: the page a computer opens over Wi-Fi.
// Every name that comes from the phone is put on the page as text (textContent), never as HTML.
(function () {
  'use strict';
  var T = {
    en: {
      lang: 'தமிழ்', signout: 'Sign out', codeLabel: 'Code shown on the phone', signin: 'Open',
      plain: 'This connection is not encrypted. Use it only on a Wi-Fi network you trust, and switch the transfer off on the phone when you have finished.',
      wrong: 'Wrong code. Tries left: ', locked: 'Too many wrong codes. Press "New code" on the phone, then reload this page.',
      upload: 'Send files to the phone', newFolder: 'New folder', drop: 'Or drop files here to send them into this folder.',
      name: 'Name', size: 'Size', date: 'Changed', empty: 'This folder is empty.', free: 'Free on the phone: ',
      download: 'Download', rename: 'Rename', del: 'Delete', folderName: 'Name of the new folder', newName: 'New name',
      confirmDelete: 'Move to the phone\'s recycle bin?', home: 'Shared folder', sent: 'Sent', failed: 'Failed',
      offline: 'The phone does not answer. Is the transfer still switched on?', signedOut: 'Signed out by the phone. Enter the code again.',
      uploadOff: 'Sending files to the phone is switched off on the phone.'
    },
    ta: {
      lang: 'English', signout: 'வெளியேறு', codeLabel: 'போனில் காட்டப்படும் குறியீடு', signin: 'திற',
      plain: 'இந்த இணைப்பு மறையாக்கம் செய்யப்படவில்லை. நீங்கள் நம்பும் வைஃபை வலையில் மட்டும் பயன்படுத்துங்கள்; முடிந்ததும் போனில் பரிமாற்றத்தை அணையுங்கள்.',
      wrong: 'தவறான குறியீடு. மீதமுள்ள முயற்சிகள்: ', locked: 'பல தவறான குறியீடுகள். போனில் "புதிய குறியீடு" அழுத்தி, இந்தப் பக்கத்தை மீண்டும் ஏற்றுங்கள்.',
      upload: 'கோப்புகளைப் போனுக்கு அனுப்பு', newFolder: 'புதிய கோப்புறை', drop: 'அல்லது இந்தக் கோப்புறைக்கு அனுப்ப, கோப்புகளை இங்கே இழுத்து விடுங்கள்.',
      name: 'பெயர்', size: 'அளவு', date: 'மாற்றியது', empty: 'இந்தக் கோப்புறை காலியாக உள்ளது.', free: 'போனில் காலி இடம்: ',
      download: 'பதிவிறக்கு', rename: 'பெயர் மாற்று', del: 'நீக்கு', folderName: 'புதிய கோப்புறையின் பெயர்', newName: 'புதிய பெயர்',
      confirmDelete: 'போனின் மறுசுழற்சித் தொட்டிக்கு நகர்த்தவா?', home: 'பகிர்ந்த கோப்புறை', sent: 'அனுப்பப்பட்டது', failed: 'தோல்வி',
      offline: 'போன் பதிலளிக்கவில்லை. பரிமாற்றம் இன்னும் இயக்கத்தில் உள்ளதா?', signedOut: 'போன் வெளியேற்றியது. குறியீட்டை மீண்டும் உள்ளிடுங்கள்.',
      uploadOff: 'போனுக்குக் கோப்பு அனுப்புவது போனில் அணைக்கப்பட்டுள்ளது.'
    }
  };
  var lang = 'en', token = '', state = {}, path = '/';
  function $(id) { return document.getElementById(id); }
  function t(key) { return T[lang][key]; }
  function el(tag, text, cls) { var e = document.createElement(tag); if (text != null) e.textContent = text; if (cls) e.className = cls; return e; }
  function size(n) {
    if (n < 1024) return n + ' B';
    var u = ['KB', 'MB', 'GB', 'TB'], v = n / 1024, i = 0;
    while (v >= 1024 && i < u.length - 1) { v /= 1024; i++; }
    return (v >= 100 ? v.toFixed(0) : v >= 10 ? v.toFixed(1) : v.toFixed(2)) + ' ' + u[i];
  }
  function when(ms) {
    if (!ms) return '';
    var d = new Date(ms);
    function p(x) { return (x < 10 ? '0' : '') + x; }
    return d.getFullYear() + '-' + p(d.getMonth() + 1) + '-' + p(d.getDate()) + ' ' + p(d.getHours()) + ':' + p(d.getMinutes());
  }
  function say(message) { $('msg').textContent = message || ''; }
  function join(dir, name) { return (dir === '/' ? '' : dir) + '/' + name; }

  function call(method, url, body, done) {
    var x = new XMLHttpRequest();
    x.open(method, url);
    if (method === 'POST') x.setRequestHeader('X-SFM-Token', token);
    x.onload = function () {
      var data = {};
      try { data = JSON.parse(x.responseText || '{}'); } catch (e) { }
      if (x.status === 401) { say(t('signedOut')); boot(); return; }
      done(x.status, data);
    };
    x.onerror = function () { say(t('offline')); };
    x.send(body == null ? null : body);
    return x;
  }

  function labels() {
    document.documentElement.lang = lang;
    $('lang').textContent = t('lang');
    $('signout').textContent = t('signout');
    $('codeLabel').textContent = t('codeLabel');
    $('signin').textContent = t('signin');
    $('plainNote').textContent = t('plain');
    $('uploadBtn').textContent = t('upload');
    $('newFolder').textContent = t('newFolder');
    $('drop').textContent = t('drop');
    $('thName').textContent = t('name');
    $('thSize').textContent = t('size');
    $('thDate').textContent = t('date');
    $('empty').textContent = t('empty');
  }

  function boot() {
    call('GET', '/api/state', null, function (status, data) {
      state = data;
      token = data.token || '';
      if (!boot.langChosen && (data.lang === 'ta' || data.lang === 'en')) lang = data.lang;
      labels();
      $('device').textContent = data.name || '';
      $('login').hidden = !!data.signedIn;
      $('files').hidden = !data.signedIn;
      $('signout').hidden = !data.signedIn;
      if (data.signedIn) {
        $('uploadBtn').hidden = $('newFolder').hidden = $('drop').hidden = !data.upload;
        load(path);
      } else {
        $('loginMsg').textContent = data.locked ? t('locked') : '';
        $('code').value = '';
        $('code').focus();
      }
    });
  }

  function crumbs() {
    var nav = $('crumbs');
    nav.textContent = '';
    var parts = path.split('/').filter(Boolean), at = '';
    function add(label, target) {
      var b = el('button', label);
      b.type = 'button';
      b.addEventListener('click', function () { load(target); });
      nav.appendChild(b);
    }
    add(t('home'), '/');
    parts.forEach(function (part) {
      at += '/' + part;
      nav.appendChild(el('span', '›'));
      add(part, at);
    });
  }

  function load(target) {
    say('');
    call('GET', '/api/list?path=' + encodeURIComponent(target), null, function (status, data) {
      if (status !== 200) { if (target !== '/') load('/'); return; }
      path = data.path;
      crumbs();
      $('free').textContent = t('free') + size(data.free);
      var rows = $('rows');
      rows.textContent = '';
      $('empty').hidden = data.items.length > 0;
      data.items.forEach(function (item) {
        var tr = el('tr'), full = join(path, item.n), name = el('td');
        name.appendChild(el('span', item.d ? '📁' : '📄', 'kind'));
        if (item.d) {
          var open = el('button', item.n, 'entry');
          open.type = 'button';
          open.addEventListener('click', function () { load(full); });
          name.appendChild(open);
        } else {
          var link = el('a', item.n, 'entry');
          link.href = '/dl?path=' + encodeURIComponent(full);
          link.setAttribute('download', item.n);
          name.appendChild(link);
        }
        tr.appendChild(name);
        tr.appendChild(el('td', item.d ? '' : size(item.s), 'num'));
        tr.appendChild(el('td', when(item.m), 'date'));
        var actions = el('td', null, 'actions');
        if (state.change) {
          var rn = el('button', t('rename'));
          rn.type = 'button';
          rn.addEventListener('click', function () {
            var next = window.prompt(t('newName'), item.n);
            if (!next || next === item.n) return;
            call('POST', '/api/rename?path=' + encodeURIComponent(full) + '&name=' + encodeURIComponent(next), null, function (s, d) {
              if (s !== 200) say(d.error || t('failed'));
              load(path);
            });
          });
          var rm = el('button', t('del'), 'danger');
          rm.type = 'button';
          rm.addEventListener('click', function () {
            if (!window.confirm(t('confirmDelete') + '\n' + item.n)) return;
            call('POST', '/api/delete?path=' + encodeURIComponent(full), null, function (s, d) {
              if (s !== 200) say(d.error || t('failed'));
              load(path);
            });
          });
          actions.appendChild(rn);
          actions.appendChild(rm);
        }
        tr.appendChild(actions);
        rows.appendChild(tr);
      });
    });
  }

  var queue = [], sending = false;
  function send(files) {
    if (!state.upload) { say(t('uploadOff')); return; }
    for (var i = 0; i < files.length; i++) {
      var row = el('li'), bar = document.createElement('progress');
      bar.max = 1; bar.value = 0;
      row.appendChild(el('span', files[i].name));
      row.appendChild(el('span', size(files[i].size), 'note'));
      row.appendChild(bar);
      $('uploads').appendChild(row);
      queue.push({ file: files[i], dir: path, row: row, bar: bar });
    }
    next();
  }
  function next() {
    if (sending || !queue.length) return;
    sending = true;
    var job = queue.shift();
    var x = new XMLHttpRequest();
    x.open('POST', '/api/upload?path=' + encodeURIComponent(job.dir) + '&name=' + encodeURIComponent(job.file.name));
    x.setRequestHeader('X-SFM-Token', token);
    x.upload.onprogress = function (e) { if (e.lengthComputable) job.bar.value = e.loaded / e.total; };
    function finish(ok, note) {
      job.bar.remove();
      job.row.lastChild.textContent = note;
      if (!ok) job.row.className = 'failed';
      else window.setTimeout(function () { job.row.remove(); }, 4000);
      sending = false;
      if (job.dir === path) load(path);
      next();
    }
    x.onload = function () {
      var data = {};
      try { data = JSON.parse(x.responseText || '{}'); } catch (e) { }
      if (x.status === 200) finish(true, t('sent') + (data.name && data.name !== job.file.name ? ': ' + data.name : ''));
      else finish(false, data.error || t('failed'));
    };
    x.onerror = function () { finish(false, t('failed')); };
    x.send(job.file);
  }

  $('loginForm').addEventListener('submit', function (e) {
    e.preventDefault();
    var x = new XMLHttpRequest();
    x.open('POST', '/api/login');
    x.onload = function () {
      var data = {};
      try { data = JSON.parse(x.responseText || '{}'); } catch (err) { }
      if (x.status === 200) { boot(); return; }
      $('loginMsg').textContent = x.status === 423 ? t('locked') : t('wrong') + (data.error || '');
      $('code').value = '';
      $('code').focus();
    };
    x.onerror = function () { $('loginMsg').textContent = t('offline'); };
    x.send($('code').value.trim());
  });
  $('lang').addEventListener('click', function () { lang = lang === 'en' ? 'ta' : 'en'; boot.langChosen = true; labels(); if (state.signedIn) load(path); });
  $('signout').addEventListener('click', function () { call('POST', '/api/logout', null, function () { boot(); }); });
  $('uploadBtn').addEventListener('click', function () { $('picker').click(); });
  $('picker').addEventListener('change', function () { send($('picker').files); $('picker').value = ''; });
  $('newFolder').addEventListener('click', function () {
    var name = window.prompt(t('folderName'), '');
    if (!name) return;
    call('POST', '/api/mkdir?path=' + encodeURIComponent(path) + '&name=' + encodeURIComponent(name), null, function (s, d) {
      if (s !== 200) say(d.error || t('failed'));
      load(path);
    });
  });
  var drop = $('drop');
  ['dragenter', 'dragover'].forEach(function (n) {
    document.addEventListener(n, function (e) { if (state.signedIn && state.upload) { e.preventDefault(); drop.className = 'note over'; } });
  });
  ['dragleave', 'drop'].forEach(function (n) {
    document.addEventListener(n, function (e) { if (state.signedIn && state.upload) { e.preventDefault(); drop.className = 'note'; } });
  });
  document.addEventListener('drop', function (e) { if (state.signedIn && e.dataTransfer && e.dataTransfer.files.length) send(e.dataTransfer.files); });
  labels();
  boot();
})();
