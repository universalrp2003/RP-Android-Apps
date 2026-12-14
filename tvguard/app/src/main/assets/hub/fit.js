/*
 * Keeps the hub readable on a phone whose browser is set to "Desktop site".
 *
 * That setting makes the browser lay every page out about 980 px wide and shrink it to the
 * screen, whatever the page asks for: the text ends up a third of its size, and after zooming
 * in to read it the page has to be dragged sideways. The page cannot switch the setting off,
 * so it enlarges itself by the same factor the browser shrank it. A phone in its normal mode,
 * a tablet and a laptop are left alone.
 *
 * Runs in the page head, before anything is drawn. window.hubFit is the factor in use (1 when
 * nothing was changed); the touch pad divides finger travel by it.
 */
(function () {
  'use strict';

  var PHONE_MAX = 600;   // screen width in CSS px below which the device is a phone held upright
  var WIDER_THAN = 1.3;  // the page is this many times wider than the screen before anything is done

  function factor(pageWidth, screenWidth) {
    if (!(screenWidth > 0) || !(pageWidth > 0)) { return 1; }
    if (screenWidth >= PHONE_MAX || pageWidth <= screenWidth * WIDER_THAN) { return 1; }
    return Math.round(pageWidth / screenWidth * 1000) / 1000;
  }

  function fit() {
    var root = document.documentElement;
    root.style.zoom = '';
    var f = factor(root.clientWidth, window.screen ? window.screen.width : 0);
    if (f !== 1) { root.style.zoom = String(f); }
    window.hubFit = f;
  }

  fit();
  window.addEventListener('resize', fit);
  window.addEventListener('orientationchange', fit);
})();
