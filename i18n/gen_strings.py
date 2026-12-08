"""Generuje app/src/main/res/values*/strings.xml z plików i18n/<lang>.py.

Uruchom: python3 i18n/gen_strings.py
Angielski trafia do values/ (domyślny dla nieobsługiwanych języków systemu).
"""
import importlib.util
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, "..", "app", "src", "main", "res")

# kod pliku -> katalog zasobów
LANGS = {
    "en": "values", "pl": "values-pl", "es": "values-es", "fr": "values-fr",
    "pt": "values-pt", "de": "values-de", "id": "values-in", "zh": "values-zh", "hi": "values-hi",
    "ar": "values-ar", "bn": "values-bn", "ur": "values-ur",
}

PH = re.compile(r"%(\d+)\$[sdf.0-9]*[sdf]")


def load(code):
    spec = importlib.util.spec_from_file_location(code, os.path.join(HERE, code + ".py"))
    m = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(m)
    return m.S


def esc(s):
    s = s.replace("\\", "\\\\").replace("'", "\\'").replace('"', '\\"').replace("\n", "\\n")
    s = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    if s[:1] in ("@", "?"):
        s = "\\" + s
    return s


def main():
    base = load("pl")
    errors = []
    for code, folder in LANGS.items():
        d = load(code)
        missing = set(base) - set(d)
        extra = set(d) - set(base)
        if missing:
            errors.append(f"{code}: brak kluczy {sorted(missing)}")
        if extra:
            errors.append(f"{code}: nadmiarowe klucze {sorted(extra)}")
        for k, v in d.items():
            if k in base and sorted(PH.findall(v)) != sorted(PH.findall(base[k])):
                errors.append(f"{code}.{k}: inne placeholdery niż w pl")
        out = ['<?xml version="1.0" encoding="utf-8"?>', "<resources>"]
        if code == "en":
            out.append('    <string name="app_name" translatable="false">Breakdown</string>')
        for k in base:
            if k not in d:
                continue
            v = d[k]
            formatted = "" if PH.search(v) or "%" not in v else ' formatted="false"'
            out.append(f'    <string name="{k}"{formatted}>{esc(v)}</string>')
        out.append("</resources>")
        os.makedirs(os.path.join(RES, folder), exist_ok=True)
        with open(os.path.join(RES, folder, "strings.xml"), "w", encoding="utf-8") as f:
            f.write("\n".join(out) + "\n")
    if errors:
        print("\n".join(errors))
        sys.exit(1)
    print(f"OK: {len(LANGS)} języków, {len(base)} tekstów")


if __name__ == "__main__":
    main()
