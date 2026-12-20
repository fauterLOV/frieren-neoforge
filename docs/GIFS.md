# Гифки каста на сайте

На главной странице сайта (`docs/index.html`, секция `#cast-gifs` «Заклинания в кадрах») показываются стилизованные гифки каста заклинаний из аниме. У каждой гифки поверх кадра и в подписи обязательно указаны **номер и название эпизода**, откуда взят кадр, название заклинания и (если есть) английское название эпизода.

Всё устроено просто и настраивается без правки кода:

| Файл | Назначение |
| --- | --- |
| `docs/gifs.json` | Манифест: список гифок, их метаданные, настройки внешнего вида (`style`) и отображения на странице (`display`) |
| `docs/gifs/src/` | Исходники кадров/клипов (копии из `docs/spells/cast/`), из которых пересобираются гифки |
| `docs/gifs/*.gif` | Готовые стилизованные гифки |
| `tools/gifs.py` | Удобное управление: добавить, пересобрать, перекрасить, удалить, посмотреть список |
| `docs/assets/gifs.js`, `docs/assets/gifs.css` | Рендер галереи на странице и её оформление |

## Быстрый старт

Из корня репозитория (нужен Python с Pillow; в проекте он уже есть в `E:/Frieren/08_Temp/opencode/frieren-verify-deps`):

```powershell
# посмотреть, что уже есть
python tools/gifs.py list

# добавить новую гифку из кадра/клипа каста
python tools/gifs.py add docs/spells/cast/judradjim_ep25.webp `
  --id judradjim --title "Джудраджильм" --title-en "Judradjim" `
  --episode 25 --episode-title "Роковая уязвимость" --episode-title-en "A Fatal Vulnerability" `
  --accent "#c39bff" --tags "spell,judradjim" `
  --note "Веер фиолетовых молний: до 5 целей в конусе и цепочки по ближним."

# пересобрать все гифки под текущий стиль (или одну: --id judradjim)
python tools/gifs.py restyle

# удалить
python tools/gifs.py remove judradjim
```

`--episode` обязателен: без номера эпизода гифка не добавится — это гарантия, что у каждой гифки есть привязка к серии.

## Настройка внешнего вида гифок (`style`)

Стиль хранится в `docs/gifs.json` → `style` и «запекается» в гифки при `restyle`. Менять можно так:

```powershell
python tools/gifs.py style --set frame=glow --set accent=#c39bff --set radius=20 --set width=400
python tools/gifs.py style                 # показать текущий стиль
python tools/gifs.py restyle               # перерисовать все гифки
```

| Ключ | Что задаёт | Варианты / пример |
| --- | --- | --- |
| `width` | ширина гифки в пикселях | `400` |
| `padding` | поля вокруг кадра | `14` |
| `radius` | скругление кадра и рамки | `18` |
| `frame` | тип рамки | `none`, `thin`, `glow`, `double` |
| `frame_width` | толщина рамки | `2` |
| `theme` | тема оформления | `dark`, `light` |
| `accent` | акцентный цвет (рамка, бейдж, строка эпизода) | `#c39bff` |
| `background` | фон карточки | `#120f1c` |
| `caption` | подпись под кадром | `true` / `false` |
| `caption_position` | где подпись | `bottom` / `top` |
| `title_format` | шаблон названия заклинания | `{title}` |
| `episode_format` | шаблон строки эпизода (обязательная привязка к серии) | `Эпизод {episode} · «{episode_title}»` |
| `episode_format_en` | шаблон английского названия эпизода | `{episode_title_en}` |
| `badge` | показывать бейдж на кадре | `true` / `false` |
| `badge_format` | шаблон бейджа | `ЭП. {episode}` |
| `show_watermark` | подпись-водяной знак на кадре | `true` / `false` |
| `watermark` | текст водяного знака | `Frieren: The Last Journey` |
| `font` | шрифт | `Arial`, `Segoe UI` |
| `font_scale` | масштаб текста | `1.0` |
| `frame_ms` | длительность кадра, мс | `75` |
| `max_frames` | максимум кадров в гифке (меньше — легче файл) | `32` |
| `colors` | размер палитры GIF | `64` |
| `ken_burns` | плавный наезд для статичных кадров | `true` / `false` |
| `ken_burns_frames` | число кадров наезда | `18` |
| `ken_burns_zoom` | сила наезда | `0.08` |

В шаблонах доступны поля: `{id}`, `{title}`, `{title_en}`, `{episode}`, `{episode_title}`, `{episode_title_en}`, `{note}`.

**Индивидуальные переопределения.** У записи гифки в `gifs.json` можно задать свои `accent`, `badge`, `caption`, `frame`, `theme` (например, `"accent": "#ffc46a"` у Рейльзайдена) — они перекрывают глобальный стиль только для неё.

## Настройка отображения на странице (`display`)

```powershell
python tools/gifs.py display --set layout=grid --set columns=3 --set gap=18 --set hover=lift
```

| Ключ | Что задаёт | Варианты |
| --- | --- | --- |
| `layout` | раскладка | `grid` (сетка), `strip` (горизонтальная лента) |
| `columns` | колонок в сетке | `3` |
| `gap` | отступ между карточками, px | `18` |
| `hover` | эффект при наведении | `lift`, `zoom`, `glow`, `none` |
| `show_meta` | показывать строку эпизода, EN-название и примечание | `true` / `false` |
| `show_tags` | показывать теги | `true` / `false` |
| `limit` | сколько гифок показывать | `6` |
| `theme` | тема карточек | `dark`, `light` |

**Переопределения на конкретной странице или секции** — через `data-` атрибуты контейнера:

```html
<div class="gif-gallery" data-gif-gallery
     data-layout="grid" data-columns="3" data-gap="18" data-hover="lift"
     data-limit="6" data-theme="dark"
     data-tags="spell,reelseiden" data-ids="judradjim,sorganeil"
     data-show-meta="true" data-show-tags="true"></div>
```

Можно поставить несколько таких контейнеров на одну или разные страницы сайта: скрипт `assets/gifs.js` сам подхватит `docs/gifs.json` и отрисует каждую галерею по её атрибутам. Клик по гифке открывает её крупно (лайтбокс) с той же подписью и номером эпизода.

## Как это работает внутри

1. `tools/gifs.py add` копирует исходник в `docs/gifs/src/<id>.<ext>` и добавляет запись в `docs/gifs.json`.
2. Рендер берёт кадры клипа (или делает плавный Ken Burns-наезд для статичного кадра), обрезает под 16:9, рисует градиентный фон, свечение и рамку в акцентном цвете, бейдж «ЭП. N», подпись с названием заклинания и строкой «Эпизод N · «Название серии»», английское название и водяной знак, затем сохраняет оптимизированный GIF.
3. На сайте `assets/gifs.js` читает `gifs.json`, строит карточки и лайтбокс; `assets/gifs.css` отвечает за сетку/ленту, hover-эффекты и адаптивность.

## Текущие гифки

| id | Заклинание | Эпизод | Серия | Акцент |
| --- | --- | --- | --- | --- |
| `reelseiden` | Рейльзайден | 20 | Необходимое убийство / Necessary Killing | `#ffc46a` |
| `judradjim` | Джудраджильм | 25 | Роковая уязвимость / A Fatal Vulnerability | `#c39bff` |
| `sorganeil` | Сорганель | 20 | Необходимое убийство / Necessary Killing | `#f3e2a2` |
| `flying` | Магия полёта | 2 | Это могло быть и не волшебством… / It Didn't Have to Be Magic... | `#9fd8ff` |
| `defense` | Защитная магия | 3 | Магия убийства / Killing Magic | `#7fd4ff` |
| `flowers` | Цветочное поле | 2 | Это могло быть и не волшебством… / It Didn't Have to Be Magic... | `#ffb7d5` |
