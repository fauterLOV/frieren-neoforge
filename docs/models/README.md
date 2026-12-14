# Фрирен и посох · 1.5.0-beta.5

**[Скачать просмотрщик с текстурами](https://github.com/fauterLOV/frieren-neoforge/raw/refs/heads/main/docs/models/Frieren-3D.html)**. Открой `Frieren-3D.html` в браузере. Перетаскивание или стрелки поворачивают модель, колесо меняет масштаб, двойной щелчок возвращает исходный вид. Работает без интернета.

| Модель | Вращать на GitHub | С текстурами | Редактировать |
| --- | --- | --- | --- |
| Фрирен с посохом | [STL](Frieren-with-staff.stl) | [GLB](Frieren-with-staff.glb) | [Персонаж в Blockbench](Frieren.bbmodel) |
| Посох | [STL](Staff.stl) | [GLB](Staff.glb) | [Посох в Blockbench](Staff.bbmodel) |

GitHub показывает STL без текстур. Для цветной модели скачай GLB кнопкой **Download raw file** и открой в Blender через **File → Import → glTF 2.0**, затем включи **Material Preview**. Текстуры упакованы в файл. Модели статические, для просмотра. В Blockbench 5 персонаж и посох редактируются раздельно.

В основе персонажа — Alex v6 с объёмными прядями волос и эльфийскими ушами. Фрирен держит посох в правой руке, а нижний наконечник стоит на земле на уровне подошв. Длина посоха соответствует игровому масштабу 0,85, толщина древка — 0,5. Навершие и кристалл сохраняют исходную ширину.

Для пересборки выполни `python docs/models/export.py` из корня репозитория (Python 3, NumPy). Экспорт берёт геометрию Фрирен из `Frieren.bbmodel`, посох — из игрового `staff/staff.json`, обе текстуры — из `src/main/resources/assets/frieren/textures/entity/`.
