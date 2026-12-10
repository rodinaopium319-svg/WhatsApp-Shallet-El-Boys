/* Same shell behaviour as شلة ذا بويز, pointed at WhatsApp Web's markup.
   The generic parts (Tab swallow, zoom lock, caret keeper, one send per press,
   adopting text that auto-typers write straight into the page) are unchanged.
   Only the selectors moved: WhatsApp's composer is a contenteditable with
   role=textbox inside <footer>, and its send control carries data-icon="send". */
(function () {
  if (window.__abdoWaShell) { return; }
  window.__abdoWaShell = 1;

  function visible(el) {
    if (!el || !el.getBoundingClientRect) { return false; }
    var r = el.getBoundingClientRect();
    return r.width > 1 && r.height > 1;
  }
  function editableish(t) {
    return !!t && (t.isContentEditable || t.tagName === 'TEXTAREA' || t.tagName === 'INPUT');
  }
  function isWaInput(el) {
    if (!el || !el.isContentEditable) { return false; }
    var role = el.getAttribute ? (el.getAttribute('role') || '') : '';
    if (role === 'textbox') { return true; }
    var al = el.getAttribute ? (el.getAttribute('aria-label') || '') : '';
    return /message|رسالة|mensaje|mensagem|nachricht|messaggio/i.test(al);
  }
  function textOf(el) {
    if (!el) { return ''; }
    var v = (el.value !== undefined && el.value !== null) ? el.value : el.innerText;
    if (!v) { v = el.textContent; }
    return (v || '').toString().replace(/\u200b/g, '').trim();
  }
  function isEmptyEditor(el) {
    if (!el) { return true; }
    return !textOf(el);
  }
  function inComposer(t) {
    if (!t || !t.closest) { return false; }
    return !!t.closest('footer');
  }

  var cachedEd = null;
  function composerEl() {
    if (cachedEd && document.contains(cachedEd) && visible(cachedEd)) { return cachedEd; }
    cachedEd = queryComposer();
    return cachedEd;
  }
  function queryComposer() {
    var eds = document.querySelectorAll(
      'footer div[contenteditable="true"], div[contenteditable="true"][role="textbox"], ' +
      'div[contenteditable="true"][data-tab]');
    var fallback = null, i, e;
    for (i = 0; i < eds.length; i++) {
      e = eds[i];
      if (!visible(e)) { continue; }
      if (isWaInput(e)) { return e; }
      if (!fallback) { fallback = e; }
    }
    return fallback;
  }
  function findSend(ed) {
    var root = (ed && ed.closest && ed.closest('footer')) || document.querySelector('footer');
    if (!root) { return null; }
    var ic = root.querySelector('[data-icon="send"], [data-icon="send-light"], [data-testid="send"]');
    if (ic) { return ic.closest('button') || ic.closest('[role="button"]') || ic; }
    var btns = root.querySelectorAll('button[aria-label], [role="button"][aria-label]');
    var i, al;
    for (i = 0; i < btns.length; i++) {
      al = btns[i].getAttribute('aria-label') || '';
      if (/^(send|إرسال|enviar|senden|envoyer|invia)/i.test(al)) { return btns[i]; }
    }
    return null;
  }

  /* ---------- emoji panel ----------
     WhatsApp opens an emoji panel over the composer. While it is on screen
     everything here stands down, so nothing fights it or loops. */
  var stripAt = 0, stripVal = false;
  function computeStrip() {
    var els = document.querySelectorAll('[data-testid="emoji-panel"], [data-testid="emoji-picker"], .emoji-panel');
    for (var i = 0; i < els.length; i++) {
      var e = els[i];
      if (visible(e) && e.getBoundingClientRect().height > 12) { return true; }
    }
    return false;
  }
  function stripOpen() {
    var t = Date.now();
    if (t - stripAt < 200) { return stripVal; }
    stripAt = t;
    stripVal = computeStrip();
    return stripVal;
  }

  /* ---------- caret keeper ---------- */
  var wantFocus = false;
  var lastKeyAt = 0, lastTouchAt = 0, lastEditAt = 0;

  document.addEventListener('keydown', function () { lastKeyAt = Date.now(); }, true);
  document.addEventListener('pointerdown', function () { lastTouchAt = Date.now(); }, true);
  document.addEventListener('input', function () { lastEditAt = Date.now(); }, true);

  function caretInside(el) {
    try {
      var s = window.getSelection();
      if (!s || !s.rangeCount) { return false; }
      var r = s.getRangeAt(0);
      return el.contains(r.startContainer) && el.contains(r.endContainer);
    } catch (e) { return false; }
  }
  function caretEnd(el) {
    try {
      if (!el.isContentEditable) { return; }
      var r = document.createRange();
      r.selectNodeContents(el);
      r.collapse(false);
      var s = window.getSelection();
      s.removeAllRanges();
      s.addRange(r);
    } catch (e) { }
  }
  function restore() {
    if (!wantFocus || stripOpen()) { return false; }
    /* never disturb an input stream that is running right now: an IME commit
       or a fast typist loses characters if the caret moves underneath it */
    if (Date.now() - lastEditAt < 250) { return false; }
    if (!document.hasFocus() || document.visibilityState === 'hidden') { return false; }
    var el = composerEl();
    if (!el || document.activeElement === el) { return false; }
    var keep = caretInside(el);
    try { el.focus(); } catch (e) { }
    if (!keep) { caretEnd(el); }
    return document.activeElement === el;
  }

  var guardBusy = false, guardCount = 0, guardAt = 0, guardEl = null;

  document.addEventListener('focusin', function (e) {
    var t = e.target;
    if (editableish(t)) {
      wantFocus = inComposer(t) || isWaInput(t);
      return;
    }
    if (!t || t === document.body || t === document.documentElement) { return; }
    if (guardBusy || stripOpen()) { return; }
    if (wantFocus && Date.now() - lastKeyAt < 400 && !inComposer(t)) {
      var now = Date.now();
      if (now - guardAt > 1000) { guardCount = 0; guardEl = null; }
      if (t === guardEl || guardCount >= 3) { return; }
      guardCount++;
      guardAt = now;
      guardEl = t;
      guardBusy = true;
      restore();
      setTimeout(function () { guardBusy = false; }, 60);
      return;
    }
    wantFocus = false;
  }, true);

  document.addEventListener('focusout', function (e) {
    var t = e.target;
    if (!editableish(t) || !isWaInput(t)) { return; }
    setTimeout(function () {
      var a = document.activeElement;
      if (a && a !== document.body && a !== document.documentElement) {
        if (inComposer(a)) { restore(); }
        return;
      }
      restore();
    }, 30);
  }, true);

  document.addEventListener('pointerdown', function (e) {
    if (!inComposer(e.target) && !editableish(e.target)) { wantFocus = false; }
  }, true);

  setInterval(function () {
    if (!wantFocus) { return; }
    if (stripOpen()) { return; }
    var a = document.activeElement;
    if (a && a !== document.body && a !== document.documentElement) { return; }
    restore();
  }, 300);

  try {
    var a0 = document.activeElement;
    if (a0 && editableish(a0) && inComposer(a0)) { wantFocus = true; }
  } catch (e) { }

  /* ---------- lossless input for auto-typers ----------
     Text written straight into the DOM is invisible to WhatsApp's editor
     state, and the next re-render eats it. Watch the composer itself and
     re-enter such text through the page's own editing pipeline. */
  var adopting = false, adoptCount = 0, adoptAt = 0, lastSeen = '';

  function adopt(el, text) {
    var now = Date.now();
    if (now - adoptAt > 4000) { adoptAt = now; adoptCount = 0; }
    if (adoptCount >= 6 || adopting) { return; }
    adoptCount++;
    adopting = true;
    try {
      if (el.isContentEditable) {
        try { el.focus(); } catch (e) { }
        var sel = window.getSelection();
        var r = document.createRange();
        r.selectNodeContents(el);
        if (sel) { sel.removeAllRanges(); sel.addRange(r); }
        document.execCommand('insertText', false, text);
        try {
          var r2 = document.createRange();
          r2.selectNodeContents(el);
          r2.collapse(false);
          sel.removeAllRanges();
          sel.addRange(r2);
        } catch (e) { }
      } else {
        el.value = text;
        el.dispatchEvent(new Event('input', { bubbles: true }));
      }
      lastSeen = textOf(el);
    } catch (e) { }
    setTimeout(function () { adopting = false; }, 40);
  }

  function checkExternalText() {
    if (adopting || stripOpen()) { return; }
    var el = composerEl();
    if (!el) { lastSeen = ''; return; }
    var t = textOf(el);
    if (!t) { lastSeen = ''; return; }
    if (t === lastSeen) { return; }
    lastSeen = t;
    if (Date.now() - lastEditAt < 60) { return; }
    adopt(el, t);
  }

  var mo = null, moTarget = null, lastRebuildAt = 0;
  function watchComposer() {
    var ed = composerEl();
    if (!ed || !ed.parentElement) { return; }
    if (ed === moTarget) { return; }
    if (mo) { try { mo.disconnect(); } catch (e) { } }
    moTarget = ed;
    try {
      mo = new MutationObserver(function () {
        if (adopting) { return; }
        if (Date.now() - lastEditAt < 60) { return; }
        setTimeout(checkExternalText, 40);
        if (!wantFocus || stripOpen()) { return; }
        if (cachedEd && !document.contains(cachedEd)) {
          var now = Date.now();
          if (now - lastRebuildAt < 400) { return; }
          lastRebuildAt = now;
          cachedEd = null;
          restore();
        }
      });
      mo.observe(ed, { childList: true, characterData: true, subtree: true });
    } catch (e) { }
  }

  setInterval(function () {
    watchComposer();
    checkExternalText();
  }, 400);

  /* ---------- one send per press ----------
     WhatsApp's composer sends on Enter itself, so Enter is never intercepted.
     A single check runs shortly after: if the same text is still sitting
     there, click send once. No chain, no retry, and a lock until the composer
     is empty. */
  var sending = false, lastEnterAt = 0;

  function ensureSent() {
    if (sending) { return; }
    var ed = composerEl();
    if (!ed || isEmptyEditor(ed)) { return; }
    sending = true;
    var snap = textOf(ed);
    var btn = findSend(ed);
    if (btn) { try { btn.click(); } catch (e) { } }
    setTimeout(function () {
      sending = false;
      restore();
    }, 400);
    return snap;
  }

  function enterFallback(delay) {
    var ed = composerEl();
    if (!ed) { return; }
    var snap = textOf(ed);
    if (!snap) { return; }
    setTimeout(function () {
      if (!document.contains(ed) || isEmptyEditor(ed)) { return; }
      if (textOf(ed) !== snap) { return; }
      ensureSent();
    }, delay || 350);
  }
  window.__abdoEnterFallback = function () { enterFallback(400); return 'armed'; };

  function isEnter(e) {
    if (!e) { return false; }
    return e.key === 'Enter' || e.code === 'Enter' || e.code === 'NumpadEnter'
      || e.keyCode === 13 || e.which === 13;
  }

  document.addEventListener('keydown', function (e) {
    if (e.key === 'Tab' || e.keyCode === 9) {
      e.preventDefault();
      e.stopPropagation();
      var t = e.target;
      if (editableish(t)) { try { t.focus(); } catch (err) { } } else { restore(); }
      return;
    }
    if (!isEnter(e)) { return; }
    if (e.shiftKey) { return; }
    if (e.ctrlKey || e.altKey || e.metaKey) { return; }
    if (e.repeat) { return; }
    var now = Date.now();
    if (now - lastEnterAt < 250) { return; }
    lastEnterAt = now;
    var ed = editableish(e.target) ? e.target : composerEl();
    if (!ed) { return; }
    wantFocus = true;
    enterFallback(350);
  }, true);

  document.addEventListener('beforeinput', function (e) {
    var type = e.inputType || '';
    if (type !== 'insertParagraph' && type !== 'insertLineBreak') { return; }
    var ed = e.target;
    if (!editableish(ed) || !isWaInput(ed)) { return; }
    wantFocus = true;
    enterFallback(350);
  }, true);

  /* no zoom: no pinch, no double tap, no ctrl wheel */
  try {
    var st = document.createElement('style');
    st.textContent = 'html,body{touch-action:pan-x pan-y !important}';
    (document.head || document.documentElement).appendChild(st);
  } catch (e) { }
  document.addEventListener('wheel', function (e) {
    if (e.ctrlKey) { e.preventDefault(); }
  }, { passive: false });
  document.addEventListener('gesturestart', function (e) { e.preventDefault(); }, { passive: false });
})();
