#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Установка сборки Frieren Pack в инстанс Prism/MultiMC (NeoForge 1.21.1).

Что делает:
  1. Читает pack/mods.json (72 мода: Modrinth, CurseForge, FTB Maven, GitHub Release, базовые моды профиля).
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


def download(url, dst, headers=None):
    os.makedirs(os.path.dirname(dst), exist_ok=True)
    tmp = dst + ".part"
    req = urllib.request.Request(url, headers={"User-Agent": UA, **(headers or {})})
    with urllib.request.urlopen(req, timeout=300) as r, open(tmp, "wb") as f:
        shutil.copyfileobj(r, f, 1 << 20)
    os.replace(tmp, dst)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--mc-dir", help="папка .minecraft инстанса")
    ap.add_argument("--verify", action="store_true", help="только проверка, ничего не менять")
    ap.add_argument("--no-configs", action="store_true", help="не копировать config/ и resourcepacks/")
    args = ap.parse_args()

    manifest = json.load(open(os.path.join(HERE, "mods.json"), encoding="utf-8"))
    mc = args.mc_dir or default_mc_dir()
    if not mc or not os.path.isdir(mc):
        sys.exit("Не найдена папка .minecraft инстанса. Укажите её через --mc-dir.")
    mods_dir = os.path.join(mc, "mods")
    backup_dir = os.path.join(os.path.dirname(mc.rstrip("\\/")), "mods_backup_before_pack")
    os.makedirs(mods_dir, exist_ok=True)

    ok = skipped = failed = 0
    pinned_frieren = None
    for m in manifest["mods"]:
        dst = os.path.join(mods_dir, m["file"])
        if m["id"] == "frieren":
            pinned_frieren = m["file"]
        if os.path.exists(dst) and sha512(dst) == m["sha512"]:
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
        try:
            download(m["url"], dst)
        except Exception as e:
            print("  !! ошибка загрузки", m["file"], "->", e)
            failed += 1
            continue
        if sha512(dst) != m["sha512"]:
            os.remove(dst)
            print("  !! SHA-512 не совпал:", m["file"])
            failed += 1
            continue
        ok += 1
        print("  + загружен", m["file"])
        skipped += 0

    # убрать старые версии нашего мода из mods (в бэкап)
    if pinned_frieren and not args.verify:
        for fn in os.listdir(mods_dir):
            if fn.startswith("frieren-") and fn.endswith(".jar") and fn != pinned_frieren:
                os.makedirs(backup_dir, exist_ok=True)
                shutil.move(os.path.join(mods_dir, fn), os.path.join(backup_dir, fn + ".removed"))
                print("  -> старая версия мода перенесена в бэкап:", fn)

    if not args.no_configs and not args.verify:
        cfg_src = os.path.join(HERE, "config")
        for root, _, files in os.walk(cfg_src):
            rel = os.path.relpath(root, cfg_src)
            dst_dir = os.path.join(mc, "config", rel) if rel != "." else os.path.join(mc, "config")
            os.makedirs(dst_dir, exist_ok=True)
            for fn in files:
                shutil.copy2(os.path.join(root, fn), os.path.join(dst_dir, fn))
        print("  конфиги и датапак скопированы в", os.path.join(mc, "config"))
        rp_src = os.path.join(HERE, "resourcepacks", "frieren_pack_art")
        if os.path.isdir(rp_src):
            rp_dst = os.path.join(mc, "resourcepacks", "frieren_pack_art")
            if os.path.isdir(rp_dst):
                shutil.rmtree(rp_dst)
            shutil.copytree(rp_src, rp_dst)
            opt = os.path.join(mc, "options.txt")
            if os.path.exists(opt):
                s = open(opt, encoding="utf-8", errors="replace").read()
                lines = s.split("\n")
                for i, l in enumerate(lines):
                    if l.startswith("resourcePacks:") and "frieren_pack_art" not in l and l.rstrip().endswith("]"):
                        lines[i] = l.rstrip()[:-1] + ',"file/frieren_pack_art"]'
                open(opt, "w", encoding="utf-8", newline="\n").write("\n".join(lines))
            print("  ресурспак frieren_pack_art установлен и включён")

    print("Итого: %d в порядке, %d проблем." % (ok, failed))
    if failed:
        sys.exit(1)


if __name__ == "__main__":
    main()
