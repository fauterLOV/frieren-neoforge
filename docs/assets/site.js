/* Провожающая в последний путь — интерактив сайта */
(() => {
  'use strict';

  const $ = (sel, root = document) => root.querySelector(sel);
  const $$ = (sel, root = document) => Array.from(root.querySelectorAll(sel));
  const reduceMotion = window.matchMedia('(prefers-reduced-motion: reduce)');

  /* ---------------------------------------------------------------------
     Шапка: фон при прокрутке, мобильное меню
     --------------------------------------------------------------------- */
  const header = $('.site-header');
  const navToggle = $('.nav-toggle');
  const nav = $('#primary-nav');

  const setHeader = () => header.classList.toggle('is-scrolled', window.scrollY > 24);
  setHeader();
  window.addEventListener('scroll', setHeader, { passive: true });

  const closeNav = () => {
    header.classList.remove('nav-open');
    navToggle.setAttribute('aria-expanded', 'false');
    navToggle.setAttribute('aria-label', 'Открыть меню');
  };

  navToggle.addEventListener('click', () => {
    const open = !header.classList.contains('nav-open');
    header.classList.toggle('nav-open', open);
    navToggle.setAttribute('aria-expanded', String(open));
    navToggle.setAttribute('aria-label', open ? 'Закрыть меню' : 'Открыть меню');
  });
  nav.addEventListener('click', (e) => { if (e.target.closest('a')) closeNav(); });
  document.addEventListener('click', (e) => {
    if (header.classList.contains('nav-open') && !header.contains(e.target)) closeNav();
  });
  document.addEventListener('keydown', (e) => {
    if (e.key === 'Escape' && header.classList.contains('nav-open')) { closeNav(); navToggle.focus(); }
  });
  // Если меню было открыто на узком экране, а окно расширили — сбрасываем состояние
  const desktopMQ = window.matchMedia('(min-width: 1041px)');
  const onDesktopMQ = () => { if (desktopMQ.matches && header.classList.contains('nav-open')) closeNav(); };
  if (desktopMQ.addEventListener) desktopMQ.addEventListener('change', onDesktopMQ);
  else if (desktopMQ.addListener) desktopMQ.addListener(onDesktopMQ);

  /* Активный пункт меню */
  const navLinks = $$('a', nav);
  const linkById = new Map(navLinks.map((a) => [a.getAttribute('href').slice(1), a]));
  const spySections = ['hero', 'features', 'seasons', 'magic', 'model', 'chests', 'commands', 'install']
    .map((id) => document.getElementById(id)).filter(Boolean);

  if ('IntersectionObserver' in window) {
    const spy = new IntersectionObserver((entries) => {
      entries.forEach((entry) => {
        if (!entry.isIntersecting) return;
        navLinks.forEach((a) => a.classList.remove('is-active'));
        const link = linkById.get(entry.target.id);
        if (link) link.classList.add('is-active');
      });
    }, { rootMargin: '-42% 0px -52% 0px', threshold: 0 });
    spySections.forEach((s) => spy.observe(s));
  }

  /* ---------------------------------------------------------------------
     Появление блоков при прокрутке
     --------------------------------------------------------------------- */
  const revealEls = $$('[data-reveal]');
  if (!('IntersectionObserver' in window) || reduceMotion.matches) {
    revealEls.forEach((el) => el.classList.add('is-visible'));
  } else {
    const reveal = new IntersectionObserver((entries, obs) => {
      entries.forEach((entry) => {
        if (entry.isIntersecting) { entry.target.classList.add('is-visible'); obs.unobserve(entry.target); }
      });
    }, { threshold: 0.12, rootMargin: '0px 0px -6% 0px' });
    revealEls.forEach((el) => reveal.observe(el));
  }

  /* ---------------------------------------------------------------------
     Лепестки сакуры в герое
     --------------------------------------------------------------------- */
  const canvas = $('#petals');
  if (canvas && canvas.getContext && !reduceMotion.matches) {
    const ctx = canvas.getContext('2d');
    const palette = ['#f6b7cf', '#f9d2e0', '#f3a3c0', '#ffe9f1', '#f6b7cf', '#ffffff'];
    let w = 0, h = 0, petals = [], raf = 0, last = 0, running = false, inView = true;
    const rand = (a, b) => a + Math.random() * (b - a);

    const makePetal = (initial) => ({
      x: rand(-20, Math.max(w, 1) + 20),
      y: initial ? rand(-h * 0.1, h) : rand(-70, -15),
      size: rand(5, 10.5),
      vy: rand(16, 40),
      vx: rand(-9, 13),
      swayAmp: rand(14, 36),
      swaySpeed: rand(0.5, 1.1),
      phase: rand(0, Math.PI * 2),
      rot: rand(0, Math.PI * 2),
      rotSpeed: rand(-0.9, 0.9),
      tilt: rand(0.45, 0.9),
      flip: rand(0, Math.PI * 2),
      flipSpeed: rand(0.6, 1.5),
      color: palette[Math.floor(rand(0, palette.length))],
      alpha: rand(0.5, 0.92),
      flipCos: 1
    });

    const resize = () => {
      const rect = canvas.getBoundingClientRect();
      w = rect.width; h = rect.height;
      if (!w || !h) return;
      const dpr = Math.min(window.devicePixelRatio || 1, 2);
      canvas.width = Math.round(w * dpr);
      canvas.height = Math.round(h * dpr);
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      const count = Math.max(12, Math.min(34, Math.round(w / 42)));
      if (petals.length !== count) petals = Array.from({ length: count }, () => makePetal(true));
    };

    const drawPetal = (p) => {
      const s = p.size;
      ctx.save();
      ctx.translate(p.x, p.y);
      ctx.rotate(p.rot);
      ctx.scale(1, Math.max(0.22, p.tilt * (0.62 + 0.38 * p.flipCos)));
      ctx.globalAlpha = p.alpha;
      ctx.fillStyle = p.color;
      ctx.beginPath();
      ctx.moveTo(0, -s);
      ctx.bezierCurveTo(s * 0.95, -s * 0.75, s * 0.85, s * 0.45, 0, s);
      ctx.bezierCurveTo(-s * 0.85, s * 0.45, -s * 0.95, -s * 0.75, 0, -s);
      ctx.fill();
      ctx.globalAlpha = p.alpha * 0.5;
      ctx.strokeStyle = '#ffffff';
      ctx.lineWidth = Math.max(0.6, s * 0.12);
      ctx.beginPath();
      ctx.moveTo(0, -s * 0.4);
      ctx.quadraticCurveTo(s * 0.14, 0, 0, s * 0.55);
      ctx.stroke();
      ctx.restore();
    };

    const step = (now) => {
      raf = 0;
      if (!running) return;
      if (!last) last = now;
      const dt = Math.min((now - last) / 1000, 0.05);
      last = now;
      ctx.clearRect(0, 0, w, h);
      for (const p of petals) {
        p.phase += p.swaySpeed * dt;
        p.flip += p.flipSpeed * dt;
        p.flipCos = Math.cos(p.flip);
        p.y += p.vy * dt;
        p.x += (p.vx + Math.cos(p.phase) * p.swayAmp * 0.6) * dt;
        p.rot += p.rotSpeed * dt;
        if (p.y > h + 30) Object.assign(p, makePetal(false));
        if (p.x < -40) p.x = w + 30; else if (p.x > w + 40) p.x = -30;
        drawPetal(p);
      }
      raf = requestAnimationFrame(step);
    };

    const start = () => {
      if (running || reduceMotion.matches || document.hidden || !inView) return;
      running = true; last = 0; raf = requestAnimationFrame(step);
    };
    const stop = () => {
      running = false;
      if (raf) cancelAnimationFrame(raf);
      raf = 0;
    };

    resize();
    window.addEventListener('resize', () => { resize(); }, { passive: true });
    if ('ResizeObserver' in window) new ResizeObserver(() => resize()).observe(canvas);

    const hero = $('.hero');
    if (hero && 'IntersectionObserver' in window) {
      new IntersectionObserver((entries) => {
        inView = entries[0].isIntersecting;
        if (inView) start(); else stop();
      }, { threshold: 0.02 }).observe(hero);
    } else {
      start();
    }
    document.addEventListener('visibilitychange', () => { if (document.hidden) stop(); else start(); });
    if (reduceMotion.addEventListener) {
      reduceMotion.addEventListener('change', () => {
        if (reduceMotion.matches) { stop(); ctx.clearRect(0, 0, w, h); } else start();
      });
    }
  }

  /* ---------------------------------------------------------------------
     Сезоны
     --------------------------------------------------------------------- */
  const seasonPanel = $('[data-season-panel]');
  if (seasonPanel) {
    const SEASONS = {
      spring: {
        pos: '0%', kicker: 'Весна · оригинальный образ', title: 'Дорожный наряд',
        text: 'Тот самый образ, в котором Фрирен отправилась в путь: светлая туника с золотой отделкой и тёмные брюки. Весной она возвращается к нему автоматически.',
        cmd: '/frieren outfit spring', alt: 'Фрирен в весеннем дорожном наряде'
      },
      summer: {
        pos: '33.333%', kicker: 'Лето · белое платье', title: 'Белое платье',
        text: 'Самый светлый образ путешественницы. Летом Фрирен меняет дорожный наряд на белое платье — когда найдёт спокойный момент на земле.',
        cmd: '/frieren outfit summer', alt: 'Фрирен в белом летнем платье'
      },
      autumn: {
        pos: '66.667%', kicker: 'Осень · пальто и шарф', title: 'Пальто и шарф',
        text: 'С приходом холодов Фрирен надевает тёплое пальто и шарф. Вихрь лепестков скрывает смену образа и плавно рассеивается.',
        cmd: '/frieren outfit autumn', alt: 'Фрирен в осеннем пальто и шарфе'
      },
      winter: {
        pos: '100%', kicker: 'Зима · пальто и шарф', title: 'Тёплый зимний образ',
        text: 'Пальто и шарф остаются с осени: при переходе с осени на зиму Фрирен не переодевается повторно. Тот же тёплый образ — на всю зиму.',
        cmd: '/frieren outfit winter', alt: 'Фрирен в зимнем пальто и шарфе'
      }
    };
    const order = ['spring', 'summer', 'autumn', 'winter'];
    const tabs = $$('[data-season-btn]', seasonPanel);
    const crop = $('[data-season-crop]', seasonPanel);
    const body = $('[data-season-body]', seasonPanel);
    const kicker = $('[data-season-kicker]', seasonPanel);
    const title = $('[data-season-title]', seasonPanel);
    const text = $('[data-season-text]', seasonPanel);
    const cmd = $('[data-season-cmd]', seasonPanel);
    const copyBtn = $('[data-copy]', body);
    let current = 'spring';
    let userTouched = false, paused = false, timer = 0, inView = false;

    const stopAuto = () => { if (timer) { clearInterval(timer); timer = 0; } };
    const startAuto = () => {
      stopAuto();
      if (userTouched || paused || !inView || document.hidden || reduceMotion.matches) return;
      timer = setInterval(() => {
        const next = order[(order.indexOf(current) + 1) % order.length];
        setSeason(next, false, true);
      }, 6500);
    };

    const setSeason = (key, focus, fromAuto) => {
      const data = SEASONS[key];
      if (!data) return;
      current = key;
      seasonPanel.dataset.season = key;
      seasonPanel.style.setProperty('--season-pos', data.pos);
      tabs.forEach((tab) => {
        const on = tab.dataset.seasonBtn === key;
        tab.setAttribute('aria-selected', String(on));
        tab.tabIndex = on ? 0 : -1;
        if (on) {
          body.setAttribute('aria-labelledby', tab.id);
          if (focus) tab.focus();
        }
      });
      crop.style.backgroundPosition = data.pos + ' 50%';
      crop.setAttribute('aria-label', data.alt);
      kicker.textContent = data.kicker;
      title.textContent = data.title;
      text.textContent = data.text;
      cmd.textContent = data.cmd;
      if (copyBtn) {
        copyBtn.dataset.copy = data.cmd;
        copyBtn.classList.remove('is-done');
        const use = copyBtn.querySelector('use');
        if (use) use.setAttribute('href', '#i-copy');
      }
      body.classList.remove('is-anim');
      void body.offsetWidth;
      body.classList.add('is-anim');
      if (!fromAuto) startAuto();
    };

    tabs.forEach((tab, i) => {
      tab.addEventListener('click', () => { userTouched = true; stopAuto(); setSeason(tab.dataset.seasonBtn, false); });
      tab.addEventListener('keydown', (e) => {
        let ni = null;
        if (e.key === 'ArrowRight') ni = (i + 1) % tabs.length;
        else if (e.key === 'ArrowLeft') ni = (i - 1 + tabs.length) % tabs.length;
        else if (e.key === 'Home') ni = 0;
        else if (e.key === 'End') ni = tabs.length - 1;
        if (ni !== null) { e.preventDefault(); userTouched = true; stopAuto(); setSeason(tabs[ni].dataset.seasonBtn, true); }
      });
    });

    seasonPanel.addEventListener('pointerenter', () => { paused = true; stopAuto(); });
    seasonPanel.addEventListener('pointerleave', () => { paused = false; startAuto(); });
    seasonPanel.addEventListener('focusin', () => { paused = true; stopAuto(); });
    seasonPanel.addEventListener('focusout', (e) => {
      if (!seasonPanel.contains(e.relatedTarget)) { paused = false; startAuto(); }
    });
    document.addEventListener('visibilitychange', () => { if (document.hidden) stopAuto(); else startAuto(); });
    if (reduceMotion.addEventListener) {
      reduceMotion.addEventListener('change', () => { if (reduceMotion.matches) stopAuto(); else startAuto(); });
    }

    if ('IntersectionObserver' in window) {
      new IntersectionObserver((entries) => {
        inView = entries[0].isIntersecting;
        if (inView) startAuto(); else stopAuto();
      }, { threshold: 0.25 }).observe(seasonPanel);
    }
  }

  /* ---------------------------------------------------------------------
     Табы заклинаний
     --------------------------------------------------------------------- */
  const bindTabs = (root, tabAttr, panelSelector, idPrefix) => {
    const tabs = $$('[' + tabAttr + ']', root);
    const panels = $$(panelSelector, root);
    if (!tabs.length) return;
    const activate = (key, focus) => {
      tabs.forEach((tab) => {
        const on = tab.getAttribute(tabAttr) === key;
        tab.setAttribute('aria-selected', String(on));
        tab.tabIndex = on ? 0 : -1;
        if (on && focus) tab.focus();
      });
      panels.forEach((panel) => { panel.hidden = panel.id !== idPrefix + key; });
    };
    tabs.forEach((tab, i) => {
      tab.addEventListener('click', () => activate(tab.getAttribute(tabAttr), false));
      tab.addEventListener('keydown', (e) => {
        let ni = null;
        if (e.key === 'ArrowRight') ni = (i + 1) % tabs.length;
        else if (e.key === 'ArrowLeft') ni = (i - 1 + tabs.length) % tabs.length;
        else if (e.key === 'Home') ni = 0;
        else if (e.key === 'End') ni = tabs.length - 1;
        if (ni !== null) { e.preventDefault(); activate(tabs[ni].getAttribute(tabAttr), true); }
      });
    });
  };

  const spellbook = $('[data-spellbook]');
  if (spellbook) bindTabs(spellbook, 'data-spell-tab', '.spell-panel', 'spell-');

  const cmdbook = $('[data-cmdbook]');
  if (cmdbook) bindTabs(cmdbook, 'data-cmd-tab', '.cmdbook__panel', 'cmd-');

  /* ---------------------------------------------------------------------
     Галереи заклинаний
     --------------------------------------------------------------------- */
  $$('[data-gallery]').forEach((gallery) => {
    const main = $('[data-gallery-main]', gallery);
    const caption = $('[data-gallery-caption]', gallery);
    const mainBtn = main ? main.closest('.spell-gallery__main') : null;
    const shots = $$('[data-shot]', gallery);
    if (!main) return;
    shots.forEach((shot) => {
      shot.addEventListener('click', () => {
        shots.forEach((s) => s.setAttribute('aria-pressed', String(s === shot)));
        const src = shot.dataset.src;
        const text = shot.dataset.caption || '';
        main.src = src;
        main.alt = shot.dataset.alt || text;
        if (caption) caption.textContent = text;
        if (mainBtn) mainBtn.setAttribute('aria-label', 'Открыть снимок крупнее: ' + text);
      });
    });
  });

  /* ---------------------------------------------------------------------
     Копирование команд и уведомление
     --------------------------------------------------------------------- */
  const toast = $('#toast');
  let toastTimer = 0;

  const showToast = (message) => {
    if (!toast) return;
    toast.textContent = '';
    const icon = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
    icon.setAttribute('class', 'icon');
    icon.setAttribute('aria-hidden', 'true');
    const use = document.createElementNS('http://www.w3.org/2000/svg', 'use');
    use.setAttribute('href', '#i-check');
    icon.appendChild(use);
    toast.appendChild(icon);
    toast.appendChild(document.createTextNode(message));
    toast.classList.add('is-visible');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => toast.classList.remove('is-visible'), 1900);
  };

  const copyText = async (text) => {
    try {
      if (navigator.clipboard && window.isSecureContext) {
        await navigator.clipboard.writeText(text);
        return true;
      }
    } catch (err) { /* переходим к запасному способу */ }
    try {
      const ta = document.createElement('textarea');
      ta.value = text;
      ta.setAttribute('readonly', '');
      ta.style.position = 'fixed';
      ta.style.top = '-1000px';
      ta.style.opacity = '0';
      document.body.appendChild(ta);
      ta.select();
      ta.setSelectionRange(0, text.length);
      const ok = document.execCommand('copy');
      ta.remove();
      return ok;
    } catch (err) { return false; }
  };

  const flashCopied = (btn) => {
    const use = btn.querySelector('use');
    // Запоминаем исходную иконку один раз: при повторном клике «prev» уже был бы галочкой
    if (use && !btn._copyIcon) btn._copyIcon = use.getAttribute('href') || '#i-copy';
    btn.classList.add('is-done');
    if (use) use.setAttribute('href', '#i-check');
    clearTimeout(btn._copyTimer);
    btn._copyTimer = setTimeout(() => {
      btn.classList.remove('is-done');
      if (use) use.setAttribute('href', btn._copyIcon);
    }, 1600);
  };

  document.addEventListener('click', async (e) => {
    const btn = e.target.closest('[data-copy]');
    if (!btn) return;
    const text = btn.dataset.copy || '';
    const ok = await copyText(text);
    if (ok) { flashCopied(btn); showToast('Скопировано: ' + text.trim()); }
    else showToast('Не удалось скопировать — выделите команду вручную');
  });

  /* ---------------------------------------------------------------------
     Просмотр изображений
     --------------------------------------------------------------------- */
  const lightbox = $('#lightbox');
  const lbImg = $('#lightbox-img');
  const lbCap = $('#lightbox-caption');
  if (lightbox && lbImg && typeof lightbox.showModal === 'function') {
    document.addEventListener('click', (e) => {
      const trigger = e.target.closest('[data-lightbox]');
      if (!trigger) return;
      const img = trigger.matches('img') ? trigger : trigger.querySelector('img');
      if (!img) return;
      const gallery = trigger.closest('[data-gallery]');
      const capEl = gallery ? gallery.querySelector('[data-gallery-caption]') : null;
      const caption = trigger.dataset.caption || (capEl ? capEl.textContent : '') || img.alt || '';
      lbImg.src = img.currentSrc || img.src;
      lbImg.alt = img.alt || caption;
      lbCap.textContent = caption;
      lightbox.showModal();
      document.body.style.overflow = 'hidden';
    });
    // Картинки с data-lightbox (не кнопки) открываются с клавиатуры по Enter и пробелу
    document.addEventListener('keydown', (e) => {
      if (e.key !== 'Enter' && e.key !== ' ') return;
      const target = e.target;
      if (!target || !target.closest) return;
      const trigger = target.closest('[data-lightbox]');
      if (!trigger || trigger.matches('button, a')) return;
      e.preventDefault();
      trigger.click();
    });
    lightbox.addEventListener('click', (e) => { if (e.target === lightbox) lightbox.close(); });
    lightbox.addEventListener('close', () => {
      document.body.style.overflow = '';
      lbImg.removeAttribute('src');
    });
  }

  /* ---------------------------------------------------------------------
     FAQ: открыт только один вопрос за раз
     --------------------------------------------------------------------- */
  const faqItems = $$('.faq__item');
  faqItems.forEach((item) => {
    item.addEventListener('toggle', () => {
      if (!item.open) return;
      faqItems.forEach((other) => { if (other !== item && other.open) other.open = false; });
    });
  });
})();
