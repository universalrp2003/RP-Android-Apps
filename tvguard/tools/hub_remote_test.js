// Drives the browser remote (app/src/main/assets/hub/remote.js) without a browser: a small
// stand-in page built from the real remote.html, a clock the test moves by hand, and a fetch
// that records what would have been sent to the TV. Run by test_hub_remote_js.py.
'use strict';
const fs = require('fs');
const path = require('path');
const vm = require('vm');
const assert = require('assert');

const hub = path.join(__dirname, '..', 'app', 'src', 'main', 'assets', 'hub');
const script = fs.readFileSync(path.join(hub, 'remote.js'), 'utf8');
const template = fs.readFileSync(path.join(hub, 'remote.html'), 'utf8');
const fitScript = fs.readFileSync(path.join(hub, 'fit.js'), 'utf8');
const APPS =
  '<button type="button" class="rc-app" data-app="settings" data-name="TV Settings"><span>TV Settings</span></button>' +
  '<button type="button" class="rc-app" data-app="com.example.one" data-name="First App"><span>First App</span></button>' +
  '<button type="button" class="rc-app" data-app="org.sample.two" data-name="Second Player"><span>Second Player</span></button>';

function makePage(options) {
  options = options || {};
  let clock = 1000000;
  let timers = [];
  let nextTimer = 1;
  const sent = [];
  const held = [];
  const replies = options.replies || {};

  class Element {
    constructor(tag, attrs) {
      this.tagName = tag.toUpperCase();
      this.attrs = attrs;
      this.className = attrs.class || '';
      this.textContent = '';
      this.value = '';
      this.hidden = false;
      this.listeners = {};
    }
    getAttribute(name) { return Object.prototype.hasOwnProperty.call(this.attrs, name) ? this.attrs[name] : null; }
    addEventListener(type, listener) { (this.listeners[type] = this.listeners[type] || []).push(listener); }
    querySelectorAll(selector) { return select(selector); }
    fire(type, event) {
      event = event || {};
      if (!event.target) { event.target = this; }
      event.preventDefault = function () { event.defaultPrevented = true; };
      (this.listeners[type] || []).forEach(function (listener) { listener(event); });
      return event;
    }
  }

  const elements = [];
  const html = template.replace('<!--APPS-->', APPS).replace('<!--TV-->', 'Test TV');
  const tagPattern = /<(button|div|input|span|section|h3)\b([^>]*)>/g;
  let match;
  while ((match = tagPattern.exec(html)) !== null) {
    const attrs = {};
    const attrPattern = /([\w-]+)(?:="([^"]*)")?/g;
    let attr;
    while ((attr = attrPattern.exec(match[2])) !== null) { attrs[attr[1]] = attr[2] === undefined ? '' : attr[2]; }
    elements.push(new Element(match[1], attrs));
  }
  function select(selector) {
    const wanted = /^\[([\w-]+)\]$/.exec(selector);
    assert.ok(wanted, 'unsupported selector ' + selector);
    return elements.filter(function (element) { return element.getAttribute(wanted[1]) !== null; });
  }
  const byId = function (id) { return elements.find(function (element) { return element.attrs.id === id; }) || null; };

  const documentElement = new Element('html', {});
  const document = {
    getElementById: byId,
    addEventListener: documentElement.addEventListener.bind(documentElement),
    fire: documentElement.fire.bind(documentElement),
  };

  const storage = options.storage || {};
  const context = {
    document: document,
    window: {
      localStorage: { getItem: function (k) { return k in storage ? storage[k] : null; }, setItem: function (k, v) { storage[k] = String(v); } },
      confirm: function () { return options.confirm !== false; },
      hubFit: options.fit,
    },
    navigator: {},
    Date: { now: function () { return clock; } },
    setTimeout: function (fn, ms) { const id = nextTimer++; timers.push({ id: id, at: clock + ms, fn: fn }); return id; },
    clearTimeout: function (id) { timers = timers.filter(function (t) { return t.id !== id; }); },
    setInterval: function (fn, ms) { const id = nextTimer++; timers.push({ id: id, at: clock + ms, fn: fn, every: ms }); return id; },
    clearInterval: function (id) { timers = timers.filter(function (t) { return t.id !== id; }); },
    fetch: function (url, init) {
      assert.strictEqual(init && init.method, 'POST', url + ' must be sent as POST');
      sent.push(url);
      const reply = function () {
        const key = Object.keys(replies).find(function (prefix) { return url.indexOf(prefix) === 0; });
        return { json: function () { return Promise.resolve(key ? replies[key] : { success: true }); } };
      };
      if (options.holdReplies) { return new Promise(function (resolve) { held.push(function () { resolve(reply()); }); }); }
      return Promise.resolve(reply());
    },
    encodeURIComponent: encodeURIComponent, parseInt: parseInt, Math: Math, Promise: Promise, Array: Array, Object: Object, String: String,
  };
  vm.createContext(context);
  vm.runInContext(script, context, { filename: 'remote.js' });

  const settle = async function () { for (let i = 0; i < 12; i++) { await new Promise(function (r) { setImmediate(r); }); } };
  return {
    sent: sent, storage: storage, byId: byId, select: select, document: document, settle: settle,
    keyButton: function (code) { return elements.find(function (e) { return e.getAttribute('data-key') === String(code); }); },
    release: async function () { await settle(); while (held.length) { held.shift()(); await settle(); } },
    advance: async function (ms) {
      const end = clock + ms;
      for (;;) {
        timers.sort(function (a, b) { return a.at - b.at; });
        const due = timers[0];
        if (!due || due.at > end) { break; }
        clock = due.at;
        if (due.every) { due.at += due.every; } else { timers.shift(); }
        due.fn();
        await settle();
      }
      clock = end;
      await settle();
    },
    touches: function (points) { return { touches: points.map(function (p) { return { clientX: p[0], clientY: p[1] }; }) }; },
  };
}

const tests = [];
function test(name, body) { tests.push({ name: name, body: body }); }

async function swipe(page, from, to, steps) {
  const pad = page.byId('touchPad');
  pad.fire('touchstart', page.touches([from]));
  for (let i = 1; i <= steps; i++) {
    pad.fire('touchmove', page.touches([[from[0] + (to[0] - from[0]) * i / steps, from[1] + (to[1] - from[1]) * i / steps]]));
  }
  await page.advance(400);
  pad.fire('touchend', page.touches([]));
  await page.settle();
}

test('every part of the page the script needs is in remote.html', async function () {
  const page = makePage();
  ['remoteCard', 'remoteFeedback', 'touchPad', 'padHint', 'padNote', 'padModeArrows', 'padModeMouse',
    'tvTextInput', 'tvTextSend', 'appGrid', 'appFilter', 'appCount'].forEach(function (id) {
    assert.ok(page.byId(id), 'missing #' + id);
  });
  [19, 20, 21, 22, 23, 4, 3, 82, 24, 25, 164, 26, 85, 89, 90, 67, 66].forEach(function (code) {
    assert.ok(page.keyButton(code), 'no button for key ' + code);
  });
  assert.deepStrictEqual(page.select('[data-power]').map(function (b) { return b.getAttribute('data-power'); }), ['restart', 'off']);
  assert.ok(!/smarttube|youtube|duckduckgo/i.test(template), 'the page must not name apps of one particular TV');
  assert.ok(!/<\/script/i.test(script), 'the script is placed inside a script tag, so it cannot contain a closing one');
  assert.ok(!/<\/style/i.test(fs.readFileSync(path.join(hub, 'remote.css'), 'utf8')));
  assert.ok(!/\son[a-z]+=/i.test(template), 'no inline handlers: the script wires the page');
});

test('a button press sends its key once, as POST', async function () {
  const page = makePage();
  page.keyButton(19).fire('click');
  await page.settle();
  assert.deepStrictEqual(page.sent, ['/api/key?code=19']);
  assert.strictEqual(page.byId('remoteFeedback').textContent, 'Up');
});

test('holding an arrow repeats it, and letting go does not add one more', async function () {
  const page = makePage();
  const right = page.keyButton(22);
  right.fire('touchstart');
  await page.advance(480 + 260 + 260 + 10);
  right.fire('touchend');
  // What a phone's browser sends after the finger lifts: a pretend mouse press, then the click.
  right.fire('mousedown');
  right.fire('mouseup');
  right.fire('click');
  await page.advance(2000);
  assert.deepStrictEqual(page.sent, ['/api/key?code=22', '/api/key?code=22', '/api/key?code=22']);
  // An ordinary tap afterwards is one key, with the same pretend mouse press around it.
  right.fire('touchstart');
  right.fire('touchend');
  right.fire('mousedown');
  right.fire('mouseup');
  right.fire('click');
  await page.advance(2000);
  assert.strictEqual(page.sent.length, 4);
  page.sent.length = 3;
  // A mouse on a laptop: hold repeats, release adds nothing.
  right.fire('mousedown');
  await page.advance(480 + 10);
  right.fire('mouseup');
  right.fire('click');
  await page.advance(2000);
  assert.strictEqual(page.sent.length, 4);
  page.sent.length = 3;
  // OK does not repeat: holding it is one press.
  const ok = page.keyButton(23);
  ok.fire('touchstart');
  await page.advance(3000);
  ok.fire('touchend');
  ok.fire('click');
  await page.settle();
  assert.strictEqual(page.sent.length, 4);
  assert.strictEqual(page.sent[3], '/api/key?code=23');
});

test('touch pad, arrows: a swipe is arrow keys, a tap is OK, a hold is a long OK', async function () {
  const page = makePage();
  const pad = page.byId('touchPad');
  await swipe(page, [100, 100], [220, 104], 12);
  assert.deepStrictEqual(page.sent, ['/api/key?code=22', '/api/key?code=22', '/api/key?code=22']);
  page.sent.length = 0;
  await swipe(page, [100, 200], [96, 120], 8);
  assert.deepStrictEqual(page.sent, ['/api/key?code=19', '/api/key?code=19']);
  page.sent.length = 0;

  pad.fire('touchstart', page.touches([[50, 50]]));
  await page.advance(120);
  pad.fire('touchend', page.touches([]));
  await page.settle();
  assert.deepStrictEqual(page.sent, ['/api/key?code=23']);
  page.sent.length = 0;

  pad.fire('touchstart', page.touches([[50, 50]]));
  await page.advance(700);
  pad.fire('touchend', page.touches([]));
  await page.settle();
  assert.deepStrictEqual(page.sent, ['/api/key?code=23&long=1']);
});

test('touch pad: a two-finger tap is Back, in both modes', async function () {
  const page = makePage();
  const pad = page.byId('touchPad');
  const twoFingerTap = async function () {
    pad.fire('touchstart', page.touches([[50, 50]]));
    pad.fire('touchstart', page.touches([[50, 50], [90, 52]]));
    await page.advance(150);
    pad.fire('touchend', page.touches([[90, 52]]));
    pad.fire('touchend', page.touches([]));
    await page.settle();
  };
  await twoFingerTap();
  assert.deepStrictEqual(page.sent, ['/api/key?code=4']);
  page.byId('padModeMouse').fire('click');
  await page.settle();
  page.sent.length = 0;
  await twoFingerTap();
  assert.deepStrictEqual(page.sent, ['/api/key?code=4']);
});

test('a TV that is behind is not sent a backlog of keys', async function () {
  const page = makePage({ holdReplies: true });
  await swipe(page, [0, 100], [800, 100], 80);
  assert.strictEqual(page.sent.length, 1, 'only one request may be on its way at a time');
  await page.release();
  assert.ok(page.sent.length <= 4, 'sent ' + page.sent.length + ' keys for one long swipe');
  assert.ok(page.sent.every(function (url) { return url === '/api/key?code=22'; }));
});

test('touch pad, mouse: dragging moves the pointer and a tap clicks where it stopped', async function () {
  const page = makePage({ holdReplies: true });
  const pad = page.byId('touchPad');
  page.byId('padModeMouse').fire('click');
  await page.release();
  assert.deepStrictEqual(page.sent, ['/api/pointer?dx=0&dy=0']);
  assert.strictEqual(page.storage['tvguard-pad-mode'], 'mouse');
  page.sent.length = 0;

  pad.fire('touchstart', page.touches([[100, 100]]));
  pad.fire('touchmove', page.touches([[110, 105]]));
  await page.settle();
  pad.fire('touchmove', page.touches([[120, 105]]));
  pad.fire('touchmove', page.touches([[130, 115]]));
  await page.advance(400);
  pad.fire('touchend', page.touches([]));
  // A quick tap straight after, before the TV has answered the first move.
  pad.fire('touchstart', page.touches([[130, 115]]));
  await page.advance(100);
  pad.fire('touchend', page.touches([]));
  await page.release();
  assert.strictEqual(page.sent[0], '/api/pointer?dx=24&dy=12');
  assert.strictEqual(page.sent[page.sent.length - 1], '/api/pointer?dx=0&dy=0&tap=1');
  const total = page.sent.reduce(function (sum, url) {
    const m = /dx=(-?\d+)&dy=(-?\d+)/.exec(url);
    return [sum[0] + Number(m[1]), sum[1] + Number(m[2])];
  }, [0, 0]);
  assert.deepStrictEqual(total, [72, 36], 'every pixel of travel reaches the TV exactly once, before the click');
});

test('touch pad, mouse: hold is a long click, two fingers scroll', async function () {
  const page = makePage({ storage: { 'tvguard-pad-mode': 'mouse' } });
  const pad = page.byId('touchPad');
  assert.strictEqual(page.sent.length, 0, 'opening the page must not move anything on the TV');
  assert.strictEqual(page.byId('padModeMouse').className, 'rc-mode on');
  pad.fire('touchstart', page.touches([[50, 50]]));
  await page.advance(700);
  pad.fire('touchend', page.touches([]));
  await page.settle();
  assert.deepStrictEqual(page.sent, ['/api/pointer?dx=0&dy=0&hold=1']);
  page.sent.length = 0;

  pad.fire('touchstart', page.touches([[50, 50], [90, 50]]));
  pad.fire('touchmove', page.touches([[50, 80], [90, 80]]));
  pad.fire('touchmove', page.touches([[50, 110], [90, 110]]));
  await page.advance(300);
  pad.fire('touchend', page.touches([]));
  await page.settle();
  assert.deepStrictEqual(page.sent, ['/api/pointer?dx=0&dy=0&scroll=180']);
});

test('the pointer explains what the TV is missing', async function () {
  const page = makePage({ replies: { '/api/pointer': { success: false, error: 'overlay' } } });
  page.byId('padModeMouse').fire('click');
  await page.settle();
  assert.ok(/Display over other apps/.test(page.byId('remoteFeedback').textContent));
  assert.strictEqual(page.byId('remoteFeedback').className, 'rc-feedback bad');
});

test('apps: a press opens that package on this TV, and the filter narrows the list', async function () {
  const page = makePage();
  const apps = page.select('[data-app]');
  assert.strictEqual(page.byId('appCount').textContent, '(2)');
  apps[1].fire('click');
  await page.settle();
  assert.deepStrictEqual(page.sent, ['/api/launch?app=com.example.one']);
  assert.strictEqual(page.byId('remoteFeedback').textContent, 'Opening First App');

  const filter = page.byId('appFilter');
  filter.value = 'play';
  filter.fire('input');
  assert.deepStrictEqual(apps.map(function (a) { return a.hidden; }), [true, true, false]);
  assert.strictEqual(page.byId('appCount').textContent, '(1 of 2)');
  filter.value = '';
  filter.fire('input');
  assert.deepStrictEqual(apps.map(function (a) { return a.hidden; }), [false, false, false]);
});

test('apps: a launch Android blocked is explained, not reported as opened', async function () {
  const page = makePage({ replies: { '/api/launch': { success: false, error: 'blocked' } } });
  page.select('[data-app]')[2].fire('click');
  await page.settle();
  assert.ok(/Android blocked it/.test(page.byId('remoteFeedback').textContent));
});

test('power: nothing is sent unless the question is answered yes', async function () {
  const refused = makePage({ confirm: false });
  refused.select('[data-power]').forEach(function (button) { button.fire('click'); });
  await refused.settle();
  assert.deepStrictEqual(refused.sent, []);

  const page = makePage();
  page.select('[data-power]')[0].fire('click');
  await page.settle();
  assert.deepStrictEqual(page.sent, ['/api/power?action=restart']);
  assert.ok(/restarting/.test(page.byId('remoteFeedback').textContent));
  page.select('[data-power]')[1].fire('click');
  await page.settle();
  assert.strictEqual(page.sent[1], '/api/power?action=off');
});

test('power: a TV without root says so', async function () {
  const page = makePage({ replies: { '/api/power': { success: false, error: 'root' } } });
  page.select('[data-power]')[1].fire('click');
  await page.settle();
  assert.ok(/rooted TV, or Shizuku/.test(page.byId('remoteFeedback').textContent));
});

test('typing: the text is sent encoded, by the button or by Enter', async function () {
  const page = makePage();
  const input = page.byId('tvTextInput');
  input.value = 'tamil songs & more?';
  page.byId('tvTextSend').fire('click');
  await page.settle();
  assert.deepStrictEqual(page.sent, ['/api/text?text=tamil%20songs%20%26%20more%3F']);
  assert.strictEqual(input.value, '');
  input.value = 'x';
  const event = input.fire('keydown', { key: 'Enter' });
  await page.settle();
  assert.ok(event.defaultPrevented);
  assert.strictEqual(page.sent[1], '/api/text?text=x');
  page.byId('tvTextSend').fire('click');
  await page.settle();
  assert.strictEqual(page.sent.length, 2, 'an empty box sends nothing');
});

test('a laptop keyboard works as a remote, but not while typing in a box', async function () {
  const page = makePage();
  page.document.fire('keydown', { key: 'ArrowLeft', target: { tagName: 'DIV' } });
  page.document.fire('keydown', { key: 'Enter', target: { tagName: 'BODY' } });
  page.document.fire('keydown', { key: 'Escape', target: { tagName: 'DIV' } });
  page.document.fire('keydown', { key: 'ArrowLeft', target: { tagName: 'INPUT' } });
  page.document.fire('keydown', { key: 'Enter', target: { tagName: 'BUTTON' } });
  page.document.fire('keydown', { key: 'a', target: { tagName: 'DIV' } });
  await page.settle();
  assert.deepStrictEqual(page.sent, ['/api/key?code=21', '/api/key?code=23', '/api/key?code=4']);
});

test('a switched-off remote and an unreachable TV are told apart', async function () {
  const off = makePage({ replies: { '/api/key': { success: false, error: 'Feature disabled' } } });
  off.keyButton(3).fire('click');
  await off.settle();
  assert.ok(/switched off on the TV/.test(off.byId('remoteFeedback').textContent));
  const plain = makePage({ replies: { '/api/key': { success: false, error: 'input' } } });
  plain.keyButton(3).fire('click');
  await plain.settle();
  assert.ok(/Without root or Shizuku/.test(plain.byId('remoteFeedback').textContent));
});

// A stand-in for the page head: the width the browser laid the page out at, and the phone's own width.
function runFit(pageWidth, screenWidth) {
  const listeners = {};
  const root = { clientWidth: pageWidth, style: { zoom: 'left over' } };
  const window = { screen: { width: screenWidth }, addEventListener: function (type, fn) { listeners[type] = fn; } };
  vm.runInNewContext(fitScript, { document: { documentElement: root }, window: window, Math: Math, String: String }, { filename: 'fit.js' });
  return { root: root, window: window, listeners: listeners };
}

test('a phone browser in "Desktop site" mode gets the page at phone size', async function () {
  // The owner's phone: 1080 px wide, 393 in page units; Brave laid the page out 980 wide.
  const desktop = runFit(980, 393);
  assert.strictEqual(desktop.root.style.zoom, '2.494');
  assert.strictEqual(desktop.window.hubFit, 2.494);
  // Turned sideways the screen is wide enough for the page as it is: the enlargement is taken back.
  desktop.root.clientWidth = 980; desktop.window.screen.width = 873;
  desktop.listeners.resize();
  assert.strictEqual(desktop.root.style.zoom, '');
  assert.strictEqual(desktop.window.hubFit, 1);
  assert.ok(desktop.listeners.orientationchange, 'turning the phone must be noticed too');
});

test('a phone in its normal mode, a tablet and a laptop are left alone', async function () {
  [[393, 393], [360, 360], [320, 320], [196, 393], [980, 800], [1280, 1280], [1920, 1920], [980, 0]].forEach(function (pair) {
    const page = runFit(pair[0], pair[1]);
    assert.strictEqual(page.root.style.zoom, '', pair.join(' on '));
    assert.strictEqual(page.window.hubFit, 1, pair.join(' on '));
  });
});

test('touch pad on an enlarged page: a finger travels as far as on any other phone', async function () {
  const page = makePage({ fit: 2.494 });
  const pad = page.byId('touchPad');
  // 25 page units is 10 on the phone's glass: still a tap, not a swipe.
  pad.fire('touchstart', page.touches([[250, 250]]));
  pad.fire('touchmove', page.touches([[275, 250]]));
  await page.advance(120);
  pad.fire('touchend', page.touches([]));
  await page.settle();
  assert.deepStrictEqual(page.sent, ['/api/key?code=23']);
  page.sent.length = 0;
  // The same swipe as in the arrows test above, as the enlarged page reports it: three keys, not seven.
  await swipe(page, [100 * 2.494, 100 * 2.494], [220 * 2.494, 104 * 2.494], 12);
  assert.deepStrictEqual(page.sent, ['/api/key?code=22', '/api/key?code=22', '/api/key?code=22']);
});

test('no button depends on a sign that phones draw as an empty box', async function () {
  // U+23FB (power) was an empty box on the owner's phone; U+2B58 is as rare. Both are drawn as SVG now.
  ['\u23FB', '\u23FC', '\u2B58', '\u23FD', '\u23FE'].forEach(function (sign) {
    assert.strictEqual(template.indexOf(sign), -1, 'U+' + sign.charCodeAt(0).toString(16).toUpperCase());
  });
  const sleep = /<button[^>]*data-key="26"[^>]*>(.*?)<\/button>/.exec(template);
  const off = /<button[^>]*data-power="off"[^>]*>(.*?)<\/button>/.exec(template);
  assert.ok(sleep && /^<svg class="rc-icon"[^>]*aria-hidden="true">.*<\/svg>Sleep \/ Wake$/.test(sleep[1]), 'Sleep / Wake');
  assert.ok(off && /^<svg class="rc-icon"[^>]*aria-hidden="true">.*<\/svg>Power off$/.test(off[1]), 'Power off');
});

(async function () {
  let failed = 0;
  for (const t of tests) {
    try { await t.body(); console.log('ok   ' + t.name); }
    catch (error) { failed++; console.log('FAIL ' + t.name + '\n' + (error && error.stack || error)); }
  }
  console.log(tests.length - failed + ' of ' + tests.length + ' passed');
  process.exit(failed ? 1 : 0);
})();
