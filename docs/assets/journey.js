'use strict';

const find = selector => document.querySelector(selector);
const { starter, chapters, spells } = window.grimoire;
const byCode = new Map(spells.map(spell => [spell.code, spell]));
const storageKey = 'frieren.staff.v1';
const slots = find('#slots');
const grid = find('#spells');
const statusLine = find('#status');
const command = find('#command');
const dialog = find('#detail');
const art = find('#spell-art');
const artLink = find('#art-link');
const artStatus = find('#art-status');
const destination = find('#destination');
const query = find('#query');
const chapter = find('#chapter');
const free = find('#free');
const menu = find('#menu');
const header = find('header');
const navigation = find('#navigation');
const palettes = document.querySelectorAll('[data-palette]');
const root = document.documentElement;

function setTheme(theme, save) {
  root.dataset.theme = theme;
  for (const button of palettes) button.setAttribute('aria-pressed', String(button.dataset.palette === theme));
  find('meta[name="theme-color"]').content = theme === 'dawn' ? '#fbf6ec' : '#091417';
  if (save) {
    try { localStorage.setItem('frieren.theme', theme); } catch {}
  }
}
setTheme(root.dataset.theme, false);
for (const button of palettes) button.onclick = () => setTheme(button.dataset.palette, true);
window.addEventListener('storage', event => {
  if (event.key === 'frieren.theme') setTheme(event.newValue === 'night' ? 'night' : 'dawn', false);
});
const pageSize = 12;
let pageIndex = 0;
let selected = 0;
let currentSpell;
let staff = [...starter];

function element(tag, text) {
  const node = document.createElement(tag);
  node.textContent = text;
  return node;
}

function toggleMenu(open) {
  navigation.classList.toggle('open', open);
  menu.setAttribute('aria-expanded', String(open));
  menu.setAttribute('aria-label', open ? 'Закрыть меню' : 'Открыть меню');
  if (open) navigation.querySelector('a').focus({ preventScroll: true });
}
menu.onclick = () => toggleMenu(menu.getAttribute('aria-expanded') !== 'true');
document.addEventListener('click', event => {
  if (navigation.classList.contains('open') && !menu.contains(event.target)) toggleMenu(false);
});
document.addEventListener('focusin', event => {
  if (navigation.classList.contains('open') && !header.contains(event.target)) toggleMenu(false);
});
matchMedia('(max-width: 850px)').addEventListener('change', () => toggleMenu(false));
document.addEventListener('keydown', event => {
  if (event.key === 'Escape' && menu.getAttribute('aria-expanded') === 'true') {
    toggleMenu(false);
    menu.focus();
  }
});

const sections = Array.from(navigation.querySelectorAll('a'), link => [link, find(link.hash)]);
let headerFrame = 0;
function markSection() {
  headerFrame = 0;
  header.classList.toggle('scrolled', scrollY > 20);
  const threshold = Math.max(header.offsetHeight + 36, innerHeight * .28);
  let current;
  for (const [link, section] of sections) {
    if (section.getBoundingClientRect().top <= threshold) current = link;
  }
  if (find('#install').getBoundingClientRect().top <= threshold && innerWidth <= 850) current = null;
  for (const [link] of sections) {
    if (link === current) link.setAttribute('aria-current', 'location');
    else link.removeAttribute('aria-current');
  }
}
function queueHeader() {
  if (!headerFrame) headerFrame = requestAnimationFrame(markSection);
}
window.addEventListener('scroll', queueHeader, { passive: true });
window.addEventListener('resize', queueHeader);
window.addEventListener('pageshow', queueHeader);
markSection();

const [frontView, backView] = document.querySelectorAll('.character img');
find('.turn-model').onclick = () => {
  frontView.hidden = !frontView.hidden;
  backView.hidden = !frontView.hidden;
  find('.turn-model span').textContent = frontView.hidden ? 'Вид спереди' : 'Вид со спины';
};

function readStaff() {
  try {
    const saved = JSON.parse(localStorage.getItem(storageKey));
    if (Array.isArray(saved) && saved.length === starter.length && new Set(saved).size === saved.length && saved.every(code => byCode.has(code))) {
      staff = saved;
    }
  } catch {}
}

function makeButton(spell, style) {
  const button = document.createElement('button');
  button.className = style;
  const icon = new Image();
  icon.alt = '';
  icon.src = spell.icon;
  button.append(icon);
  return button;
}

function renderStaff() {
  slots.replaceChildren();
  staff.forEach((code, index) => {
    const spell = byCode.get(code);
    const button = makeButton(spell, 'slot');
    button.setAttribute('aria-pressed', String(index === selected));
    button.append(element('small', index + 1), element('strong', spell.name));
    button.onclick = () => {
      selected = index;
      renderStaff();
      find('.filters').scrollIntoView({ block: 'start' });
      query.focus({ preventScroll: true });
      query.select();
      find('#count').textContent = 'Выбор для ячейки ' + (selected + 1);
    };
    slots.append(button);
  });
  command.value = '/frieren staff loadout ' + staff.join(' ');
}

function updateStaff(message) {
  statusLine.textContent = message;
  try {
    localStorage.setItem(storageKey, JSON.stringify(staff));
  } catch {
    statusLine.textContent += ' Набор сохранён только до закрытия страницы.';
  }
  renderStaff();
  renderGrid();
}
find('#reset').onclick = () => {
  selected = 0;
  staff = [...starter];
  updateStaff('Стартовый набор восстановлен.');
};
command.onclick = () => command.select();
find('#copy-command').onclick = async () => {
  try {
    await navigator.clipboard.writeText(command.value);
    statusLine.textContent = 'Команда скопирована. Вставьте её в чат игры.';
  } catch {
    command.focus();
    command.select();
    statusLine.textContent = 'Команда выделена. Скопируйте её вручную (Ctrl+C).';
  }
};

const normalized = text => text.toLowerCase().replaceAll('ё', 'е').trim();
const searchKeys = spells.map(spell => normalized([spell.code, spell.id, spell.name, spell.alias].join(' ')));
const cost = spell => spell.price ? 'Уровни опыта: ' + spell.price : 'Доступно сразу';
const seconds = value => value.toLocaleString('ru-RU') + ' с';

function renderGrid() {
  const term = normalized(query.value);
  const matches = spells.filter((spell, index) => (!free.checked || !spell.price) &&
    spell.code.startsWith(chapter.value) && searchKeys[index].includes(term));
  grid.replaceChildren();
  const start = pageIndex * pageSize;
  for (const spell of matches.slice(start, start + pageSize)) {
    const button = makeButton(spell, 'spell');
    const label = document.createElement('span');
    const info = element('small', spell.code + ' · ' + spell.mana + ' маны · ' + seconds(spell.cooldown));
    label.append(element('strong', spell.name), info);
    button.append(label);
    if (staff.includes(spell.code)) {
      const marker = element('b', staff.indexOf(spell.code) + 1);
      marker.title = 'Ячейка посоха';
      button.append(marker);
    }
    button.onclick = () => openSpell(spell);
    grid.append(button);
  }
  if (!matches.length) {
    const empty = element('p', 'Заклинаний не найдено. Измените запрос или сбросьте фильтры.');
    empty.className = 'empty';
    grid.append(empty);
  }
  find('#count').textContent = 'Найдено: ' + matches.length + ' из ' + spells.length;
  find('#clear').disabled = !term && !chapter.value && !free.checked;
  find('.pagination').hidden = matches.length <= pageSize;
  find('.pagination .previous').disabled = pageIndex === 0;
  find('.pagination .next').disabled = start + pageSize >= matches.length;
  find('#page').textContent = (pageIndex + 1) + ' / ' + Math.ceil(matches.length / pageSize);
}

function showPage(index) {
  pageIndex = index;
  renderGrid();
}
function turnPage(step) {
  showPage(pageIndex + step);
  find('.filters').scrollIntoView();
  grid.firstElementChild.focus({ preventScroll: true });
}
for (const [prefix, name] of Object.entries(chapters)) chapter.add(new Option(name, prefix));
query.oninput = chapter.onchange = free.onchange = () => showPage(0);
find('#clear').onclick = () => {
  query.value = chapter.value = '';
  free.checked = false;
  showPage(0);
  query.focus();
};
find('.pagination .previous').onclick = () => turnPage(-1);
find('.pagination .next').onclick = () => turnPage(1);

function showArt(spell) {
  // A new image isolates late load and error events when switching views or following a hash.
  const image = new Image();
  image.id = 'effect';
  image.hidden = true;
  image.decoding = 'async';
  find('#effect').replaceWith(image);
  artLink.removeAttribute('href');
  artLink.removeAttribute('aria-label');
  art.hidden = !spell.preview;
  if (art.hidden) return;

  image.alt = 'Рендер подготовки заклинания «' + spell.name + '»';
  artStatus.textContent = 'Загрузка…';
  image.onload = () => {
    if (!image.isConnected) return;
    artStatus.textContent = '';
    image.hidden = false;
    artLink.href = spell.preview;
    artLink.setAttribute('aria-label', image.alt + '. Открыть в новой вкладке');
  };
  image.onerror = () => {
    if (!image.isConnected) return;
    artStatus.textContent = 'Не удалось загрузить игровой рендер.';
  };
  image.src = spell.preview;
}

function openSpell(spell) {
  currentSpell = spell;
  find('#spell-icon').src = spell.icon;
  find('#spell-code').textContent = spell.code + ' · ' + chapters[spell.code[0]];
  find('#spell-name').textContent = spell.name;
  find('#description').textContent = spell.description;
  showArt(spell);
  const stats = find('#stats');
  stats.replaceChildren();
  for (const [title, value] of [['Мана', spell.mana], ['Подготовка', seconds(spell.cast)],
    ['Перезарядка', seconds(spell.cooldown)], ['Дальность в блоках', spell.reach || '—']]) {
    const pair = document.createElement('div');
    pair.append(element('dt', title), element('dd', value));
    stats.append(pair);
  }
  find('#price').textContent = cost(spell);
  destination.replaceChildren();
  staff.forEach((code, index) => destination.add(new Option((index + 1) + ' · ' + byCode.get(code).name, index)));
  destination.selectedIndex = selected;
  destination.onchange();
  if (!dialog.open) dialog.showModal();
  dialog.scrollTop = 0;
}
destination.onchange = () => {
  const index = destination.selectedIndex;
  const assigned = staff.indexOf(currentSpell.code);
  find('#equip').disabled = assigned === index;
  find('#equip').textContent = assigned === index ? 'Уже в этой ячейке' : assigned >= 0 ? 'Поменять местами' : 'Назначить на посох';
};
find('#equip').onclick = () => {
  const index = destination.selectedIndex;
  const previous = staff.indexOf(currentSpell.code);
  if (previous >= 0) staff[previous] = staff[index];
  staff[index] = currentSpell.code;
  selected = index;
  dialog.close();
  updateStaff('Ячейка ' + (index + 1) + ': ' + currentSpell.name + '. ' + cost(currentSpell) + '.');
  find('#staff').scrollIntoView({ block: 'center' });
  slots.children[index].focus({ preventScroll: true });
};
function openLink() {
  const spell = byCode.get(location.hash.slice(1));
  if (spell) openSpell(spell);
  else if (dialog.open) dialog.close();
}
dialog.onclose = () => {
  if (byCode.has(location.hash.slice(1))) history.replaceState(null, '', location.href.split('#')[0]);
};
window.addEventListener('hashchange', openLink);
readStaff();
renderStaff();
renderGrid();
openLink();
