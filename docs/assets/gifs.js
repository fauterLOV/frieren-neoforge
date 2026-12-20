/* ==========================================================================
   Гифки каста: рендер галереи из docs/gifs.json.
   Контейнер: <div data-gif-gallery data-tags="spell" data-limit="6"></div>
   Переопределения на странице: data-layout, data-columns, data-gap, data-hover,
   data-limit, data-theme, data-tags, data-ids, data-show-meta, data-show-tags.
   ========================================================================== */
(function () {
  'use strict';

  var script = document.currentScript || document.querySelector('script[src*="gifs.js"]');
  var base = script && script.src ? script.src.replace(/assets\/gifs\.js.*$/, '') : '';
  var manifestUrl = base + 'gifs.json';
  var manifest = null;
  var loading = null;

  function esc(value) {
    return String(value == null ? '' : value).replace(/[&<>"']/g, function (c) {
      return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c];
    });
  }

  function fmt(template, gif) {
    return String(template || '').replace(/\{(\w+)\}/g, function (_, key) {
      return gif[key] == null ? '' : gif[key];
    });
  }

  function attrBool(value) {
    return value === true || value === 'true' || value === '1' || value === '';
  }

  function load() {
    if (loading) return loading;
    loading = fetch(manifestUrl, { cache: 'no-cache' })
      .then(function (response) {
        if (!response.ok) throw new Error('gifs.json: HTTP ' + response.status);
        return response.json();
      })
      .then(function (data) {
        manifest = data;
        renderAll();
        return data;
      })
      .catch(function (error) {
        console.warn('[gifs]', error);
        document.querySelectorAll('[data-gif-gallery]').forEach(function (el) {
          el.classList.add('gif-gallery');
          el.innerHTML = '<p class="gif-gallery__error">Не удалось загрузить гифки каста: ' + esc(error.message) + '</p>';
        });
      });
    return loading;
  }

  function renderAll() {
    document.querySelectorAll('[data-gif-gallery]').forEach(renderGallery);
  }

  function renderGallery(el) {
    if (!manifest) return;
    var style = manifest.style || {};
    var display = Object.assign({}, manifest.display || {});
    var map = {
      layout: 'layout', columns: 'columns', gap: 'gap', hover: 'hover',
      limit: 'limit', theme: 'theme', showMeta: 'showMeta', showTags: 'showTags'
    };
    Object.keys(map).forEach(function (dataKey) {
      if (el.dataset[dataKey] == null || el.dataset[dataKey] === '') return;
      var raw = el.dataset[dataKey];
      var value = raw === 'true' ? true : raw === 'false' ? false : (raw !== '' && !isNaN(raw) ? Number(raw) : raw);
      display[map[dataKey]] = value;
    });

    var items = (manifest.gifs || []).slice();
    if (el.dataset.tags) {
      var tags = el.dataset.tags.split(',').map(function (t) { return t.trim(); }).filter(Boolean);
      items = items.filter(function (g) {
        return (g.tags || []).some(function (t) { return tags.indexOf(t) >= 0; });
      });
    }
    if (el.dataset.ids) {
      var ids = el.dataset.ids.split(',').map(function (t) { return t.trim(); }).filter(Boolean);
      items = items.filter(function (g) { return ids.indexOf(g.id) >= 0; });
    }
    if (display.limit > 0) items = items.slice(0, display.limit);

    var theme = display.theme || 'dark';
    var layout = display.layout || 'grid';
    el.className = 'gif-gallery gif-gallery--' + layout + ' gif-gallery--' + theme +
      ' gif-gallery--hover-' + (display.hover || 'lift');
    el.style.setProperty('--gif-cols', display.columns || 3);
    el.style.setProperty('--gif-gap', (display.gap != null ? display.gap : 18) + 'px');

    if (!items.length) {
      el.innerHTML = '<p class="gif-gallery__error">Пока нет гифок по выбранному фильтру.</p>';
      return;
    }

    el.innerHTML = items.map(function (g) {
      var epLine = fmt(style.episode_format || 'Эпизод {episode} · «{episode_title}»', g);
      var badge = style.badge !== false ? fmt(style.badge_format || 'ЭП. {episode}', g) : '';
      var accent = g.accent || style.accent || '#c39bff';
      var meta = '';
      if (display.showMeta !== false) {
        meta = '<span class="gif-card__episode">' + esc(epLine) + '</span>' +
          (g.episode_title_en ? '<span class="gif-card__episode-en">' + esc(g.episode_title_en) + '</span>' : '') +
          (g.note ? '<p class="gif-card__note">' + esc(g.note) + '</p>' : '');
      }
      var tagsHtml = '';
      if (display.showTags && (g.tags || []).length) {
        tagsHtml = '<span class="gif-card__tags">' + g.tags.map(function (t) {
          return '<span>#' + esc(t) + '</span>';
        }).join('') + '</span>';
      }
      var alt = g.title + ' — ' + epLine;
      return '<figure class="gif-card" style="--gif-accent:' + esc(accent) + '" data-gif-id="' + esc(g.id) + '">' +
        '<button class="gif-card__media" type="button" aria-label="Открыть крупно: ' + esc(alt) + '">' +
        '<img src="' + esc(g.file) + '" alt="' + esc(alt) + '" loading="lazy" decoding="async" width="' +
        (g.width || 400) + '" height="' + (g.height || 291) + '">' +
        (badge ? '<span class="gif-card__badge">' + esc(badge) + '</span>' : '') +
        '</button>' +
        '<figcaption class="gif-card__caption">' +
        '<strong class="gif-card__title">' + esc(g.title) + '</strong>' + meta + tagsHtml +
        '</figcaption></figure>';
    }).join('');

    el.querySelectorAll('.gif-card__media').forEach(function (button) {
      button.addEventListener('click', function () {
        var card = button.closest('.gif-card');
        var gif = items.filter(function (g) { return g.id === card.dataset.gifId; })[0];
        if (gif) openLightbox(gif, style);
      });
    });
  }

  function openLightbox(gif, style) {
    closeLightbox();
    var epLine = fmt(style.episode_format || 'Эпизод {episode} · «{episode_title}»', gif);
    var overlay = document.createElement('div');
    overlay.className = 'gif-lightbox';
    overlay.setAttribute('role', 'dialog');
    overlay.setAttribute('aria-modal', 'true');
    overlay.style.setProperty('--gif-accent', gif.accent || style.accent || '#c39bff');
    overlay.innerHTML =
      '<button class="gif-lightbox__close" type="button" aria-label="Закрыть">×</button>' +
      '<div class="gif-lightbox__box">' +
      '<img src="' + esc(gif.file) + '" alt="' + esc(gif.title + ' — ' + epLine) + '">' +
      '<div class="gif-lightbox__cap"><strong>' + esc(gif.title) + '</strong><span>' + esc(epLine) + '</span>' +
      (gif.episode_title_en ? '<em>' + esc(gif.episode_title_en) + '</em>' : '') +
      (gif.note ? '<em>' + esc(gif.note) + '</em>' : '') +
      '</div></div>';
    overlay.addEventListener('click', function (event) {
      if (event.target === overlay || event.target.classList.contains('gif-lightbox__close')) closeLightbox();
    });
    document.body.appendChild(overlay);
    document.addEventListener('keydown', onKey);
  }

  function onKey(event) {
    if (event.key === 'Escape') closeLightbox();
  }

  function closeLightbox() {
    var old = document.querySelector('.gif-lightbox');
    if (old) old.remove();
    document.removeEventListener('keydown', onKey);
  }

  window.FrierenGifs = {
    load: load,
    render: renderAll,
    open: function (id) {
      if (!manifest) return;
      var gif = (manifest.gifs || []).filter(function (g) { return g.id === id; })[0];
      if (gif) openLightbox(gif, manifest.style || {});
    },
    get manifest() { return manifest; }
  };

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', load);
  else load();
})();
