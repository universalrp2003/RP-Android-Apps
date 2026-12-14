/*
 * The browser remote for one TV. Everything here talks to the TV that served this page:
 * the addresses are relative, so a page loaded from another TV controls that other TV.
 *
 * Requests are sent one after another, in the order the fingers made them. A TV box needs up
 * to half a second to act on one key, so a second request sent before the first has finished
 * could overtake it; and a queue that grew without limit would keep the TV moving long after
 * the finger stopped.
 */
(function () {
  'use strict';

  var card = document.getElementById('remoteCard');
  if (!card) { return; }

  var KEY = { UP: 19, DOWN: 20, LEFT: 21, RIGHT: 22, OK: 23, BACK: 4 };
  var KEY_NAMES = {
    3: 'Home', 4: 'Back', 19: 'Up', 20: 'Down', 21: 'Left', 22: 'Right', 23: 'OK',
    24: 'Volume up', 25: 'Volume down', 26: 'Sleep / Wake', 66: 'Enter', 67: 'Delete',
    82: 'Menu', 85: 'Play / Pause', 89: 'Rewind', 90: 'Forward', 164: 'Mute'
  };
  var ERRORS = {
    'root': 'Android does not allow this for an ordinary app. It needs a rooted TV, or Shizuku running on the TV with TV Guard allowed in it.',
    'overlay': 'To show the pointer, allow "Display over other apps" for TV Guard on the TV.',
    'blocked': 'Android blocked it because another app is in front. Allow "Display over other apps" for TV Guard on the TV, or open TV Guard there first.',
    'not-found': 'That app is no longer on this TV. Reload the page.',
    'ascii': 'Only English letters, numbers and symbols can be typed this way.',
    'input': 'The TV did not accept it. Without root or Shizuku, Android lets the remote work only while TV Guard itself is on screen.',
    'cross-site': 'Open this page by the address shown on the TV, then try again.',
    'post': 'Reload this page, then try again.',
    'bad-request': 'The TV did not understand that. Reload this page.',
    'network': 'Cannot reach the TV. Is it on, and is the Wi-Fi file hub still switched on?',
    'Feature disabled': 'Browser remote controls are switched off on the TV.'
  };

  // ---- feedback line -------------------------------------------------------------------
  var feedback = document.getElementById('remoteFeedback');
  var feedbackTimer = null;
  function say(text, bad, keep) {
    if (!feedback) { return; }
    feedback.textContent = text;
    feedback.className = bad ? 'rc-feedback bad' : 'rc-feedback';
    if (feedbackTimer) { clearTimeout(feedbackTimer); }
    feedbackTimer = keep ? null : setTimeout(function () { feedback.textContent = ''; }, bad ? 6000 : 1800);
  }
  function explain(reply, fallback) {
    return (reply && reply.error && ERRORS[reply.error]) || fallback;
  }

  // ---- one request at a time -----------------------------------------------------------
  var MAX_WAITING = 4;
  var chain = Promise.resolve();
  var waiting = 0;

  function call(url) {
    var options = { method: 'POST' };
    var timer = null;
    if (typeof AbortController === 'function') {
      var abort = new AbortController();
      options.signal = abort.signal;
      timer = setTimeout(function () { abort.abort(); }, 12000);
    }
    return fetch(url, options)
      .then(function (response) { return response.json(); })
      .catch(function () { return { success: false, error: 'network' }; })
      .then(function (reply) { if (timer) { clearTimeout(timer); } return reply || { success: false }; });
  }

  /** Runs [job] after everything already asked for. A droppable job is skipped when the TV is behind. */
  function enqueue(job, droppable) {
    if (droppable && waiting >= MAX_WAITING) { return false; }
    waiting++;
    chain = chain.then(job).catch(function () {}).then(function () { waiting--; });
    return true;
  }

  // ---- keys ----------------------------------------------------------------------------
  function sendKey(code, longPress, droppable) {
    var name = KEY_NAMES[code] || ('key ' + code);
    return enqueue(function () {
      return call('/api/key?code=' + code + (longPress ? '&long=1' : '')).then(function (reply) {
        if (reply.success) { say((longPress ? 'Long press: ' : '') + name); }
        else { say(explain(reply, ERRORS.input), true); }
      });
    }, droppable);
  }

  // A phone sends a pretend mouse press after every touch; it must not count as a second press.
  var lastTouchAt = 0;

  function bindKeyButton(button) {
    var code = parseInt(button.getAttribute('data-key'), 10);
    if (!code) { return; }
    var repeats = button.getAttribute('data-repeat') === '1';
    var startTimer = null, repeatTimer = null, repeated = false, ignoreClickUntil = 0;
    function stop() {
      if (startTimer) { clearTimeout(startTimer); startTimer = null; }
      if (repeatTimer) { clearInterval(repeatTimer); repeatTimer = null; }
      // A held button has already sent its keys; the click that follows the release is not one more.
      if (repeated) { repeated = false; ignoreClickUntil = now() + 600; }
    }
    function start() {
      stop();
      if (!repeats) { return; }
      startTimer = setTimeout(function () {
        startTimer = null;
        repeated = true;
        sendKey(code, false, true);
        repeatTimer = setInterval(function () { sendKey(code, false, true); }, 260);
      }, 480);
    }
    button.addEventListener('touchstart', function () { lastTouchAt = now(); start(); }, { passive: true });
    button.addEventListener('mousedown', function () {
      if (now() - lastTouchAt < 1200) { return; }
      start();
    });
    ['touchend', 'touchcancel', 'mouseup', 'mouseleave'].forEach(function (type) {
      button.addEventListener(type, stop);
    });
    button.addEventListener('click', function () {
      stop();
      if (now() < ignoreClickUntil) { ignoreClickUntil = 0; return; }
      sendKey(code, false, false);
    });
  }
  Array.prototype.forEach.call(card.querySelectorAll('[data-key]'), bindKeyButton);

  // ---- touch pad -----------------------------------------------------------------------
  var pad = document.getElementById('touchPad');
  var padHint = document.getElementById('padHint');
  var padNote = document.getElementById('padNote');
  var modeArrows = document.getElementById('padModeArrows');
  var modeMouse = document.getElementById('padModeMouse');

  var STEP_PX = 38;        // finger travel for one arrow key
  var TAP_MS = 300;        // a touch shorter than this, that did not travel, is a tap
  var TAP_TRAVEL = 12;
  var HOLD_MS = 650;       // a still finger for this long is a long press
  var POINTER_SPEED = 2.4; // TV pixels per pixel of finger travel
  var SCROLL_SPEED = 3;

  var mode = 'arrows';
  var gesture = null;
  var holdTimer = null;
  var pending = { dx: 0, dy: 0 };
  var moveScheduled = false;
  var wheelTimer = null, wheelTotal = 0;

  var HINTS = {
    arrows: 'Swipe to move · Tap = OK · Hold = long press · Two-finger tap = Back',
    mouse: 'Drag to move the pointer · Tap = click · Hold = long click · Two fingers = scroll · Two-finger tap = Back'
  };
  var NOTES = {
    arrows: 'Works wherever the buttons above work.',
    mouse: 'Shows a pointer on the TV. It needs "Display over other apps" for TV Guard; clicking in other apps needs root or Shizuku.'
  };

  function setMode(next, quiet) {
    mode = next === 'mouse' ? 'mouse' : 'arrows';
    if (modeArrows) { modeArrows.className = mode === 'arrows' ? 'rc-mode on' : 'rc-mode'; }
    if (modeMouse) { modeMouse.className = mode === 'mouse' ? 'rc-mode on' : 'rc-mode'; }
    if (padHint) { padHint.textContent = HINTS[mode]; }
    if (padNote) { padNote.textContent = NOTES[mode]; }
    pending.dx = 0; pending.dy = 0;
    try { window.localStorage.setItem('tvguard-pad-mode', mode); } catch (ignored) {}
    if (mode === 'mouse' && !quiet) { pointerAction(''); } // show the pointer where it is
  }

  function pointerReply(reply) {
    if (!reply.success) { say(explain(reply, 'The pointer did not respond.'), true); }
    return reply;
  }

  /** Moves the pointer by whatever the finger has travelled since the last answer from the TV. */
  function scheduleMove() {
    if (moveScheduled) { return; }
    moveScheduled = true;
    enqueue(function () {
      moveScheduled = false;
      var dx = Math.round(pending.dx), dy = Math.round(pending.dy);
      pending.dx -= dx; pending.dy -= dy;
      if (!dx && !dy) { return null; }
      return call('/api/pointer?dx=' + dx + '&dy=' + dy).then(pointerReply);
    }, false);
  }

  /** A click, long click or scroll. Any movement not yet sent travels with it, so the click lands where the finger left the pointer. */
  function pointerAction(action, label) {
    enqueue(function () {
      var dx = Math.round(pending.dx), dy = Math.round(pending.dy);
      pending.dx -= dx; pending.dy -= dy;
      var query = 'dx=' + dx + '&dy=' + dy + (action ? '&' + action : '');
      return call('/api/pointer?' + query).then(function (reply) {
        pointerReply(reply);
        if (reply.success && label) { say(label); }
      });
    }, false);
  }

  function emitArrows(g) {
    while (Math.abs(g.accX) >= STEP_PX || Math.abs(g.accY) >= STEP_PX) {
      if (Math.abs(g.accX) >= Math.abs(g.accY)) {
        sendKey(g.accX > 0 ? KEY.RIGHT : KEY.LEFT, false, true);
        g.accX -= (g.accX > 0 ? STEP_PX : -STEP_PX);
        g.accY = 0; // a sideways swipe is not also a little bit of up or down
      } else {
        sendKey(g.accY > 0 ? KEY.DOWN : KEY.UP, false, true);
        g.accY -= (g.accY > 0 ? STEP_PX : -STEP_PX);
        g.accX = 0;
      }
    }
  }

  function cancelHold() {
    if (holdTimer) { clearTimeout(holdTimer); holdTimer = null; }
  }

  function padStart(x, y, fingers, now) {
    if (gesture) {
      // A second finger joined: from here on it is a two-finger gesture.
      gesture.fingers = Math.max(gesture.fingers, fingers);
      gesture.lastX = x; gesture.lastY = y;
      cancelHold();
      return;
    }
    gesture = { lastX: x, lastY: y, t0: now, travel: 0, fingers: fingers, accX: 0, accY: 0, scroll: 0, held: false };
    if (pad) { pad.className = 'rc-pad active'; }
    cancelHold();
    if (fingers === 1) {
      holdTimer = setTimeout(function () {
        holdTimer = null;
        if (!gesture || gesture.fingers !== 1 || gesture.travel > TAP_TRAVEL) { return; }
        gesture.held = true;
        if (navigator.vibrate) { try { navigator.vibrate(20); } catch (ignored) {} }
        if (mode === 'arrows') { sendKey(KEY.OK, true, false); } else { pointerAction('hold=1', 'Long click'); }
      }, HOLD_MS);
    }
  }

  function padMove(x, y) {
    var g = gesture;
    if (!g) { return; }
    var dx = x - g.lastX, dy = y - g.lastY;
    g.lastX = x; g.lastY = y;
    g.travel += Math.abs(dx) + Math.abs(dy);
    if (g.travel > TAP_TRAVEL) { cancelHold(); }
    if (g.held) { return; }
    if (g.fingers >= 2) { g.scroll += dy; return; }
    if (mode === 'arrows') {
      g.accX += dx; g.accY += dy;
      emitArrows(g);
    } else {
      pending.dx += dx * POINTER_SPEED; pending.dy += dy * POINTER_SPEED;
      scheduleMove();
    }
  }

  /** One finger was lifted but another is still down: carry on from the finger that remains. */
  function padContinue(x, y) {
    if (gesture) { gesture.lastX = x; gesture.lastY = y; }
  }

  function padEnd(now) {
    cancelHold();
    var g = gesture;
    gesture = null;
    if (pad) { pad.className = 'rc-pad'; }
    if (!g || g.held) { return; }
    var still = g.travel <= TAP_TRAVEL;
    if (g.fingers >= 2) {
      if (g.travel <= TAP_TRAVEL * 2) { sendKey(KEY.BACK, false, false); }
      else if (mode === 'mouse' && Math.abs(g.scroll) > TAP_TRAVEL) { pointerAction('scroll=' + Math.round(g.scroll * SCROLL_SPEED)); }
      else if (mode === 'arrows' && Math.abs(g.scroll) > STEP_PX) { sendKey(g.scroll > 0 ? KEY.DOWN : KEY.UP, false, false); }
      return;
    }
    if (still && now - g.t0 < TAP_MS) {
      if (mode === 'arrows') { sendKey(KEY.OK, false, false); } else { pointerAction('tap=1', 'Click'); }
    }
  }

  function now() { return Date.now(); }

  // Finger travel in the phone's own units. A page that fit.js enlarged (a phone browser in
  // "Desktop site" mode) reports every movement about two and a half times too long, which
  // would turn a tap into a swipe and make the pointer race.
  function finger(value) { return value / (window.hubFit > 1 ? window.hubFit : 1); }

  if (pad) {
    pad.addEventListener('touchstart', function (event) {
      event.preventDefault();
      var t = event.touches[0];
      if (t) { padStart(finger(t.clientX), finger(t.clientY), event.touches.length, now()); }
    }, { passive: false });
    pad.addEventListener('touchmove', function (event) {
      event.preventDefault();
      var t = event.touches[0];
      if (t) { padMove(finger(t.clientX), finger(t.clientY)); }
    }, { passive: false });
    var touchEnd = function (event) {
      event.preventDefault();
      if (event.touches.length > 0) { padContinue(finger(event.touches[0].clientX), finger(event.touches[0].clientY)); }
      else { padEnd(now()); }
    };
    pad.addEventListener('touchend', touchEnd, { passive: false });
    pad.addEventListener('touchcancel', function (event) {
      event.preventDefault();
      cancelHold(); gesture = null; pad.className = 'rc-pad';
    }, { passive: false });

    // A laptop: the mouse drags, the wheel scrolls, the right button is Back.
    var mouseDown = false;
    pad.addEventListener('mousedown', function (event) {
      if (event.button !== 0) { return; }
      event.preventDefault();
      mouseDown = true;
      padStart(event.clientX, event.clientY, 1, now());
    });
    document.addEventListener('mousemove', function (event) {
      if (mouseDown) { padMove(event.clientX, event.clientY); }
    });
    document.addEventListener('mouseup', function () {
      if (mouseDown) { mouseDown = false; padEnd(now()); }
    });
    pad.addEventListener('contextmenu', function (event) {
      event.preventDefault();
      sendKey(KEY.BACK, false, false);
    });
    pad.addEventListener('wheel', function (event) {
      event.preventDefault();
      wheelTotal += event.deltaY;
      if (wheelTimer) { clearTimeout(wheelTimer); }
      wheelTimer = setTimeout(function () {
        var total = wheelTotal; wheelTotal = 0; wheelTimer = null;
        if (!total) { return; }
        // Wheel down means "show me what is further down", the opposite of dragging the page down.
        if (mode === 'mouse') { pointerAction('scroll=' + Math.round(-total * 2)); }
        else { sendKey(total > 0 ? KEY.DOWN : KEY.UP, false, true); }
      }, 140);
    }, { passive: false });
  }

  if (modeArrows) { modeArrows.addEventListener('click', function () { setMode('arrows'); }); }
  if (modeMouse) { modeMouse.addEventListener('click', function () { setMode('mouse'); }); }
  var savedMode = null;
  try { savedMode = window.localStorage.getItem('tvguard-pad-mode'); } catch (ignored) {}
  setMode(savedMode === 'mouse' ? 'mouse' : 'arrows', true);

  // ---- a real keyboard -----------------------------------------------------------------
  var KEYBOARD = { ArrowUp: KEY.UP, ArrowDown: KEY.DOWN, ArrowLeft: KEY.LEFT, ArrowRight: KEY.RIGHT, Enter: KEY.OK, Escape: KEY.BACK };
  document.addEventListener('keydown', function (event) {
    var target = event.target;
    var tag = target && target.tagName ? target.tagName.toUpperCase() : '';
    if (tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT' || tag === 'BUTTON' || tag === 'A') { return; }
    if (event.ctrlKey || event.altKey || event.metaKey) { return; }
    var code = KEYBOARD[event.key];
    if (!code) { return; }
    event.preventDefault();
    sendKey(code, false, true);
  });

  // ---- typing --------------------------------------------------------------------------
  var textInput = document.getElementById('tvTextInput');
  var textSend = document.getElementById('tvTextSend');
  function sendText() {
    if (!textInput) { return; }
    var text = textInput.value;
    if (!text) { return; }
    enqueue(function () {
      return call('/api/text?text=' + encodeURIComponent(text)).then(function (reply) {
        if (reply.success) { say('Typed on the TV.'); textInput.value = ''; }
        else { say(explain(reply, ERRORS.input), true); }
      });
    }, false);
  }
  if (textSend) { textSend.addEventListener('click', sendText); }
  if (textInput) {
    textInput.addEventListener('keydown', function (event) {
      if (event.key === 'Enter') { event.preventDefault(); sendText(); }
    });
  }

  // ---- apps on this TV -----------------------------------------------------------------
  var appGrid = document.getElementById('appGrid');
  var appFilter = document.getElementById('appFilter');
  var appCount = document.getElementById('appCount');
  var appButtons = appGrid ? Array.prototype.slice.call(appGrid.querySelectorAll('[data-app]')) : [];

  function appName(button) {
    return button.getAttribute('data-name') || button.getAttribute('data-app') || '';
  }
  appButtons.forEach(function (button) {
    button.addEventListener('click', function () {
      var id = button.getAttribute('data-app');
      var name = appName(button);
      enqueue(function () {
        return call('/api/launch?app=' + encodeURIComponent(id)).then(function (reply) {
          if (reply.success) { say('Opening ' + name); }
          else { say(explain(reply, 'Could not open ' + name + '.'), true); }
        });
      }, false);
    });
  });
  function showCount(shown) {
    if (!appCount) { return; }
    var installed = appButtons.filter(function (b) { return b.getAttribute('data-app') !== 'settings'; }).length;
    appCount.textContent = shown === null ? '(' + installed + ')' : '(' + shown + ' of ' + installed + ')';
  }
  if (appFilter) {
    appFilter.addEventListener('input', function () {
      var wanted = appFilter.value.trim().toLowerCase();
      var shown = 0;
      appButtons.forEach(function (button) {
        var match = !wanted || appName(button).toLowerCase().indexOf(wanted) !== -1 ||
          (button.getAttribute('data-app') || '').toLowerCase().indexOf(wanted) !== -1;
        button.hidden = !match;
        if (match && button.getAttribute('data-app') !== 'settings') { shown++; }
      });
      showCount(wanted ? shown : null);
    });
  }
  showCount(null);

  // ---- power ---------------------------------------------------------------------------
  var POWER = {
    restart: { ask: 'Restart this TV now?', done: 'The TV is restarting. This page works again once the TV is back and TV Guard is open.' },
    off: { ask: 'Switch this TV off completely? It can then only be switched on with its own remote or power button.', done: 'The TV is switching off.' }
  };
  Array.prototype.forEach.call(card.querySelectorAll('[data-power]'), function (button) {
    button.addEventListener('click', function () {
      var action = button.getAttribute('data-power');
      var words = POWER[action];
      if (!words || !window.confirm(words.ask)) { return; }
      say('Asking the TV…', false, true);
      enqueue(function () {
        return call('/api/power?action=' + action).then(function (reply) {
          if (reply.success) { say(words.done, false, true); }
          else { say(explain(reply, 'The TV refused.'), true); }
        });
      }, false);
    });
  });
})();
