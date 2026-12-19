#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Установка Frieren The Last Journey в инстанс Prism/MultiMC (NeoForge 1.21.1).

Что делает:
  1. Читает pack/mods.json (версии и хэши модов сборки).
  2. Скачивает отсутствующие jar в <mc>/mods и проверяет SHA-512 каждого файла.
  3. Устаревшие jar нашего мода (frieren-*.jar с другой версией) переносит в <instance>/mods_backup_before_pack/.
  4. Копирует pack/config/* (конфиги спавна, Paxi-датапак, FTB Quests, connector.json) в <mc>/config.
  5. Копирует pack/resourcepacks/frieren_pack_art в <mc>/resourcepacks и включает пак в options.txt.

Примеры:
  python install.py                      # автоопределение инстанса Prism "Frieren NeoForge 1.21.1"
  python install.py --mc-dir "D:/Prism/instances/Frieren NeoForge 1.21.1/.minecraft"
  python install.py --verify             # только проверить хэши уже установленных модов
"""
import argparse, hashlib, json, os, shutil, sys, urllib.request
from datetime import datetime
from pathlib import Path

HERE = os.path.dirname(os.path.abspath(__file__))
UA = "frieren-pack-installer/1.0 (+https://github.com/fauterLOV/frieren-neoforge)"
DEFAULT_INSTANCE = "Frieren NeoForge 1.21.1"


def sha512(path):
    h = hashlib.sha512()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def default_mc_dir():
    appdata = os.environ.get("APPDATA")
    if not appdata:
        return None
    p = os.path.join(appdata, "PrismLauncher", "instances", DEFAULT_INSTANCE, ".minecraft")
    return p if os.path.isdir(p) else None


def download(url, dst, expected_sha512, headers=None):
    os.makedirs(os.path.dirname(dst), exist_ok=True)
    tmp = dst + ".part"
    req = urllib.request.Request(url, headers={"User-Agent": UA, **(headers or {})})
    try:
        with urllib.request.urlopen(req, timeout=300) as r, open(tmp, "wb") as f:
            shutil.copyfileobj(r, f, 1 << 20)
        if sha512(tmp) != expected_sha512:
            raise ValueError("SHA-512 загруженного файла не совпал")
        os.replace(tmp, dst)
    finally:
        if os.path.exists(tmp):
            os.remove(tmp)


def update_options(text, packs):
    """Merge JSON lists, including [], without discarding unrelated preferences."""
    lines = [line for line in text.splitlines() if line.strip()]
    found = False
    for i, line in enumerate(lines):
        if line.startswith("resourcePacks:"):
            enabled = json.loads(line.split(":", 1)[1])
            if not isinstance(enabled, list):
                raise ValueError("resourcePacks должен быть JSON-списком")
            enabled.extend(pack for pack in packs if pack not in enabled)
            lines[i] = "resourcePacks:" + json.dumps(enabled, ensure_ascii=False, separators=(",", ":"))
            found = True
        if line == "key_key.ftbquests.gui.extended_info:key.keyboard.f1":
            lines[i] = "key_key.ftbquests.gui.extended_info:key.keyboard.unknown"
    if not found:
        lines.append("resourcePacks:" + json.dumps(list(dict.fromkeys(packs)), ensure_ascii=False))
    return "\n".join(lines) + "\n"


def apply_anim_patch(jar, spec):
    """Правит битые выражения GeckoLib прямо в jar (заменяет строки из animfix.json)."""
    import zipfile
    tmp = jar + ".patched"
    changed = False
    with zipfile.ZipFile(jar) as zin, zipfile.ZipFile(tmp, "w") as zout:
        for item in zin.infolist():
            data = zin.read(item.filename)
            reps = spec.get(item.filename)
            if reps:
                txt = data.decode("utf-8")
                orig = txt
                for a, b in reps:
                    txt = txt.replace(a, b)
                if txt != orig:
                    data = txt.encode("utf-8")
                    changed = True
            zi = zipfile.ZipInfo(item.filename, date_time=item.date_time)
            zi.compress_type = item.compress_type
            zi.external_attr = item.external_attr
            zi.internal_attr = item.internal_attr
            zi.create_system = item.create_system
            zout.writestr(zi, data)
    if changed:
        os.replace(tmp, jar)
    else:
        os.remove(tmp)
    return changed


def anim_patch_applied(jar, spec):
    import zipfile
    try:
        with zipfile.ZipFile(jar) as z:
            names = set(z.namelist())
            for entry, reps in spec.items():
                if entry not in names:
                    return False
                txt = z.read(entry).decode("utf-8")
                for a, _ in reps:
                    if a in txt:
                        return False
        return True
    except Exception:
        return False


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--mc-dir", help="папка .minecraft инстанса")
    ap.add_argument("--verify", action="store_true", help="только проверка, ничего не менять")
    ap.add_argument("--no-configs", action="store_true", help="не копировать config/ и resourcepacks/")
    args = ap.parse_args()

    manifest = json.loads(Path(HERE, "mods.json").read_text(encoding="utf-8"))
    animfix_path = os.path.join(HERE, "patches", "animfix.json")
    animfix = json.loads(Path(animfix_path).read_text(encoding="utf-8")) if os.path.exists(animfix_path) else {}
    mc = args.mc_dir or default_mc_dir()
    if not mc or not os.path.isdir(mc):
        sys.exit("Не найдена папка .minecraft инстанса. Укажите её через --mc-dir.")
    mods_dir = os.path.join(mc, "mods")
    backup_dir = os.path.join(os.path.dirname(mc.rstrip("\\/")), "mods_backup_before_pack",
                              datetime.now().strftime("%Y%m%d-%H%M%S-%f"))
    if not args.verify:
        os.makedirs(mods_dir, exist_ok=True)

    ok = skipped = failed = 0
    pinned_frieren = None
    for m in manifest["mods"]:
        dst = os.path.join(mods_dir, m["file"])
        if m["id"] == "frieren":
            pinned_frieren = m["file"]
        spec = animfix.get(m["file"])
        if os.path.exists(dst):
            h = sha512(dst)
            if h == m["sha512"]:
                if spec:
                    if not anim_patch_applied(dst, spec):
                        if args.verify:
                            print("  НЕ ПРОПАТЧЕН (битые анимации GeckoLib):", m["file"])
                            failed += 1
                            continue
                        if apply_anim_patch(dst, spec):
                            print("  + исправлены анимации:", m["file"])
                ok += 1
                continue
            if spec and h == m.get("patched_sha512") and anim_patch_applied(dst, spec):
                ok += 1
                continue
        if args.verify:
            print("  НЕ СОВПАДАЕТ/ОТСУТСТВУЕТ:", m["file"])
            failed += 1
            continue
        if m["source"] == "base" or not m.get("url"):
            print("  !! базовый мод профиля отсутствует:", m["file"], "— установите его вручную или проверьте инстанс")
            failed += 1
            continue
        if m.get("patch"):
            src = os.path.join(HERE, m["patch"])
            if not os.path.exists(src):
                print("  !! нет файла патча:", m["patch"])
                failed += 1
                continue
            shutil.copyfile(src, dst)
            if sha512(dst) != m["sha512"]:
                os.remove(dst)
                print("  !! SHA-512 патча не совпал:", m["file"])
                failed += 1
                continue
            ok += 1
            print("  + установлен патч", m["file"])
            continue
        try:
            download(m["url"], dst, m["sha512"])
        except Exception as e:
            print("  !! ошибка загрузки", m["file"], "->", e)
            failed += 1
            continue
        if sha512(dst) != m["sha512"]:
            os.remove(dst)
            print("  !! SHA-512 не совпал:", m["file"])
            failed += 1
            continue
        if spec:
            if apply_anim_patch(dst, spec):
                print("  + исправлены анимации:", m["file"])
        ok += 1
        print("  + загружен", m["file"])
        skipped += 0

    # убрать старые версии нашего мода из mods (в бэкап)
    if pinned_frieren and not args.verify and not failed:
        for fn in os.listdir(mods_dir):
            if fn.startswith("frieren-") and fn.endswith(".jar") and fn != pinned_frieren:
                os.makedirs(backup_dir, exist_ok=True)
                shutil.move(os.path.join(mods_dir, fn), os.path.join(backup_dir, fn + ".removed"))
                print("  -> старая версия мода перенесена в бэкап:", fn)

    # ресурспаки и шейдеры (pack/extras.json)
    extras_path = os.path.join(HERE, "extras.json")
    if os.path.exists(extras_path):
        extras = json.loads(Path(extras_path).read_text(encoding="utf-8")).get("items", [])
        rp_enable = []
        for e in extras:
            sub = "resourcepacks" if e["type"] == "resourcepack" else "shaderpacks"
            dst_dir = os.path.join(mc, sub)
            if not args.verify:
                os.makedirs(dst_dir, exist_ok=True)
            dst = os.path.join(dst_dir, e["file"])
            if not (os.path.exists(dst) and sha512(dst) == e["sha512"]):
                if args.verify:
                    print("  НЕ СОВПАДАЕТ/ОТСУТСТВУЕТ (%s):" % sub, e["file"])
                    failed += 1
                    continue
                try:
                    download(e["url"], dst, e["sha512"])
                except Exception as ex:
                    print("  !! ошибка загрузки", e["file"], "->", ex)
                    failed += 1
                    continue
                if sha512(dst) != e["sha512"]:
                    os.remove(dst)
                    print("  !! SHA-512 не совпал:", e["file"])
                    failed += 1
                    continue
                print("  + загружен (%s)" % sub, e["file"])
            if e["type"] == "resourcepack" and e.get("enabled"):
                rp_enable.append("file/" + e["file"])
        if rp_enable and not args.verify and not args.no_configs and not failed:
            opt = os.path.join(mc, "options.txt")
            if os.path.exists(opt):
                s = Path(opt).read_text(encoding="utf-8", errors="replace")
                new_options = update_options(s, rp_enable)
                os.makedirs(backup_dir, exist_ok=True)
                shutil.copy2(opt, os.path.join(backup_dir, "options.txt"))
                Path(opt).write_text(new_options, encoding="utf-8", newline="\n")

    if not args.no_configs and not args.verify and not failed:
        cfg_src = os.path.join(HERE, "config")
        for root, _, files in os.walk(cfg_src):
            rel = os.path.relpath(root, cfg_src)
            dst_dir = os.path.join(mc, "config", rel) if rel != "." else os.path.join(mc, "config")
            os.makedirs(dst_dir, exist_ok=True)
            for fn in files:
                existing = os.path.join(dst_dir, fn)
                if os.path.isfile(existing):
                    saved = os.path.join(backup_dir, "config", rel, fn)
                    os.makedirs(os.path.dirname(saved), exist_ok=True)
                    shutil.copy2(existing, saved)
                shutil.copy2(os.path.join(root, fn), os.path.join(dst_dir, fn))
        print("  конфиги и датапак скопированы в", os.path.join(mc, "config"))
        rp_src = os.path.join(HERE, "resourcepacks", "frieren_pack_art")
        if os.path.isdir(rp_src):
            rp_dst = os.path.join(mc, "resourcepacks", "frieren_pack_art")
            if os.path.isdir(rp_dst):
                os.makedirs(backup_dir, exist_ok=True)
                shutil.move(rp_dst, os.path.join(backup_dir, "frieren_pack_art"))
            shutil.copytree(rp_src, rp_dst)
            opt = os.path.join(mc, "options.txt")
            if os.path.exists(opt):
                s = Path(opt).read_text(encoding="utf-8", errors="replace")
                new_options = update_options(s, ["file/frieren_pack_art"])
                os.makedirs(backup_dir, exist_ok=True)
                saved_options = os.path.join(backup_dir, "options.txt")
                if not os.path.exists(saved_options):
                    shutil.copy2(opt, saved_options)
                Path(opt).write_text(new_options, encoding="utf-8", newline="\n")
            print("  ресурспак frieren_pack_art установлен и включён")

    print("Итого: %d в порядке, %d проблем." % (ok, failed))
    if failed:
        sys.exit(1)


if __name__ == "__main__":
    main()
