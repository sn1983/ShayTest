// מוזרק לאתר אחרי כל טעינה. בטלוויזיה: ניווט בשלט + מסגרת פוקוס. בנייד: משיכה לרענון.
(function () {
  if (window.__fam) return;
  var App = window.FamilyApp;
  var tv = !!(App && App.isTv());
  var ACC = '#B85629';

  // ---------- ווידאו ----------
  function currentVideo() {
    var fs = document.fullscreenElement;
    if (fs) {
      if (fs.tagName === 'VIDEO') return fs;
      var inFs = fs.querySelector && fs.querySelector('video');
      if (inFs) return inFs;
    }
    var vids = Array.prototype.slice.call(document.querySelectorAll('video'));
    for (var i = 0; i < vids.length; i++) if (!vids[i].paused) return vids[i];
    return vids[0] || null;
  }
  function media(cmd) {
    var v = currentVideo();
    if (!v) return;
    if (cmd === 'toggle') { if (v.paused) v.play(); else v.pause(); }
    else if (cmd === 'play') v.play();
    else if (cmd === 'pause') v.pause();
    else if (cmd === 'ff') v.currentTime = Math.min((v.duration || 1e9) - 0.5, v.currentTime + 10);
    else if (cmd === 'rw') v.currentTime = Math.max(0, v.currentTime - 10);
  }
  function report() {
    var any = Array.prototype.some.call(document.querySelectorAll('video'), function (v) { return !v.paused && !v.ended; });
    try { App && App.playing(any); } catch (e) {}
  }
  ['play', 'playing', 'pause', 'ended', 'emptied'].forEach(function (ev) {
    document.addEventListener(ev, report, true);
  });

  window.__fam = { media: media };

  if (tv) setupTv(); else setupPhone();

  // ---------- טלוויזיה ----------
  function setupTv() {
    var css = document.createElement('style');
    css.textContent =
      'a:focus,button:focus,input:focus,select:focus,textarea:focus,[tabindex]:focus,[data-fam]:focus{' +
      'outline:4px solid ' + ACC + '!important;outline-offset:3px!important;' +
      'box-shadow:0 0 0 9px rgba(184,86,41,.28)!important;border-radius:12px;}' +
      '[data-fam]:focus{transform:scale(1.04);transition:transform .12s ease;z-index:2;position:relative;}' +
      'html{scroll-behavior:smooth;}';
    (document.head || document.documentElement).appendChild(css);

    // אלמנטים לחיצים שאינם כפתור/קישור (div עם onClick וכו') - הופכים לניתנים לפוקוס
    function markClickables() {
      var all = document.body ? document.body.getElementsByTagName('*') : [];
      for (var i = 0; i < all.length; i++) {
        var el = all[i];
        if (el.hasAttribute('data-fam') || el.hasAttribute('tabindex')) continue;
        if (/^(A|BUTTON|INPUT|SELECT|TEXTAREA|VIDEO|HTML|BODY)$/.test(el.tagName)) continue;
        var clickable = el.hasAttribute('onclick') || /^(button|link|tab|menuitem|option)$/.test(el.getAttribute('role') || '');
        if (!clickable) {
          var cs = getComputedStyle(el);
          if (cs.cursor !== 'pointer') continue;
          var p = el.parentElement;
          if (p && getComputedStyle(p).cursor === 'pointer') continue; // רק האלמנט העליון
          if (el.closest('a,button')) continue;
        }
        el.setAttribute('tabindex', '0');
        el.setAttribute('data-fam', '1');
      }
    }
    var t = null;
    function schedule() { clearTimeout(t); t = setTimeout(markClickables, 150); }
    markClickables();
    new MutationObserver(schedule).observe(document.documentElement, { childList: true, subtree: true });

    function visible(el) {
      var r = el.getBoundingClientRect();
      if (r.width < 2 || r.height < 2) return false;
      var cs = getComputedStyle(el);
      return cs.visibility !== 'hidden' && cs.display !== 'none' && !el.disabled;
    }
    function candidates() {
      var sel = 'a[href],button,input:not([type=hidden]),select,textarea,[tabindex]:not([tabindex="-1"]),video[controls]';
      return Array.prototype.filter.call(document.querySelectorAll(sel), visible);
    }
    function center(r) { return { x: r.left + r.width / 2, y: r.top + r.height / 2 }; }

    // ניווט מרחבי בחיצים
    function move(dir) {
      var cur = document.activeElement;
      var list = candidates();
      if (!list.length) return false;
      if (!cur || cur === document.body || list.indexOf(cur) < 0) {
        var vh = window.innerHeight;
        var first = list.filter(function (e) { var r = e.getBoundingClientRect(); return r.top >= 0 && r.top < vh; })[0] || list[0];
        first.focus({ preventScroll: false });
        return true;
      }
      var a = cur.getBoundingClientRect(), ca = center(a);
      var best = null, bestScore = Infinity;
      list.forEach(function (el) {
        if (el === cur) return;
        var b = el.getBoundingClientRect(), cb = center(b);
        var dx = cb.x - ca.x, dy = cb.y - ca.y, main, cross;
        if (dir === 'down') { if (b.top < a.bottom - 4) return; main = b.top - a.bottom; cross = Math.abs(dx); }
        else if (dir === 'up') { if (b.bottom > a.top + 4) return; main = a.top - b.bottom; cross = Math.abs(dx); }
        else if (dir === 'right') { if (b.left < a.right - 4) return; main = b.left - a.right; cross = Math.abs(dy); }
        else { if (b.right > a.left + 4) return; main = a.left - b.right; cross = Math.abs(dy); }
        var score = Math.max(0, main) + cross * 2;
        if (score < bestScore) { bestScore = score; best = el; }
      });
      if (!best) return false;
      best.focus({ preventScroll: true });
      best.scrollIntoView({ block: 'center', inline: 'nearest', behavior: 'smooth' });
      return true;
    }

    var KEYS = { ArrowUp: 'up', ArrowDown: 'down', ArrowLeft: 'left', ArrowRight: 'right' };
    document.addEventListener('keydown', function (e) {
      var el = document.activeElement;
      if (e.key === 'Enter' && el && el.hasAttribute && el.hasAttribute('data-fam')) {
        e.preventDefault();
        el.click();
        return;
      }
      var dir = KEYS[e.key];
      if (!dir) return;
      var typing = el && (el.tagName === 'TEXTAREA' || (el.tagName === 'INPUT' && !/^(button|submit|checkbox|radio|range)$/.test(el.type)));
      if (typing && (dir === 'left' || dir === 'right')) return; // בתוך שדה טקסט - תזוזת סמן
      if (el && el.tagName === 'VIDEO' && (dir === 'left' || dir === 'right')) {
        e.preventDefault();
        media(dir === 'right' ? 'ff' : 'rw');
        return;
      }
      if (move(dir)) e.preventDefault();
    }, true);

    // פוקוס התחלתי
    setTimeout(function () {
      var a = document.activeElement;
      if (!a || a === document.body) move('down');
    }, 600);
  }

  // ---------- נייד: משיכה למטה לרענון ----------
  function setupPhone() {
    var startY = null, pulled = 0, ind = null;
    function atTop(target) {
      if ((document.scrollingElement || document.documentElement).scrollTop > 0) return false;
      for (var el = target; el && el !== document.body; el = el.parentElement) {
        if (el.scrollTop > 0) return false;
      }
      return true;
    }
    function indicator() {
      if (ind) return ind;
      ind = document.createElement('div');
      ind.style.cssText = 'position:fixed;top:0;left:50%;width:40px;height:40px;margin-left:-20px;border-radius:50%;' +
        'background:#fff;box-shadow:0 2px 10px rgba(0,0,0,.18);z-index:2147483647;display:flex;align-items:center;' +
        'justify-content:center;font:22px sans-serif;color:' + ACC + ';transform:translateY(-50px);pointer-events:none;transition:opacity .2s';
      ind.textContent = '↻';
      document.body.appendChild(ind);
      return ind;
    }
    document.addEventListener('touchstart', function (e) {
      if (e.touches.length !== 1 || document.fullscreenElement || !atTop(e.target)) { startY = null; return; }
      startY = e.touches[0].clientY; pulled = 0;
    }, { passive: true });
    document.addEventListener('touchmove', function (e) {
      if (startY === null) return;
      pulled = e.touches[0].clientY - startY;
      if (pulled <= 0) { if (ind) ind.style.opacity = '0'; return; }
      var i = indicator(), d = Math.min(pulled * 0.5, 80);
      i.style.opacity = '1';
      i.style.transform = 'translateY(' + (d - 40) + 'px) rotate(' + (pulled * 2) + 'deg)';
    }, { passive: true });
    document.addEventListener('touchend', function () {
      if (startY === null) return;
      startY = null;
      if (pulled > 140) {
        if (ind) ind.style.transform = 'translateY(30px)';
        try { App.reload(); } catch (e) { location.reload(); }
      } else if (ind) {
        ind.style.opacity = '0';
        ind.style.transform = 'translateY(-50px)';
      }
    }, { passive: true });
  }
})();
