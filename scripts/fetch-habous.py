#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Recupere les horaires officiels du Ministere des Habous (habous.gov.ma)
tels que publies par le miroir prayertimes.ma, et ecrit un fichier
assets/data/habous/<AAAA-MM>.json utilise par l'application.

Le site officiel habous.gov.ma est regulierement en maintenance ; prayertimes.ma
republie ses tableaux mot pour mot (voir https://prayertimes.ma/fr/methodologie).

Usage:
    python3 scripts/fetch-habous.py             # mois courant
    python3 scripts/fetch-habous.py --month 2027-01
    python3 scripts/fetch-habous.py --check     # verifie sans ecrire

Le script ne fait aucune conversion d'heure : il recopie les heures affichees,
c'est-a-dire l'heure legale marocaine du jour concerne.
"""

import argparse
import calendar
import datetime as dt
import json
import os
import re
import sys
import urllib.request

CITIES = [
    "casablanca", "rabat", "fes", "marrakech",
    "oujda", "tanger", "agadir", "meknes",
]

BASE = "https://prayertimes.ma/fr/horaire-priere-{slug}"
UA = "Mozilla/5.0 (compatible; YaMousahil data refresh; +https://yamousahil.pages.dev)"
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT_DIR = os.path.join(ROOT, "assets", "data", "habous")

CELL = re.compile(r">([^<>]{1,12})</t[dh]>")
TIME = re.compile(r"^\d{1,2}:\d{2}$")


def fetch(url):
    req = urllib.request.Request(url, headers={"User-Agent": UA, "Accept-Language": "fr"})
    with urllib.request.urlopen(req, timeout=45) as r:
        return r.read().decode("utf-8", "replace")


def parse_rows(html):
    """Renvoie {jour: [6 heures]} pour le tableau mensuel de la page."""
    by_day = {}
    for tr in re.findall(r"<tr[^>]*>(.*?)</tr>", html, re.S):
        cells = [c.strip() for c in CELL.findall(tr)]
        if len(cells) != 7:
            continue
        day, times = cells[0], cells[1:]
        if not day.isdigit() or not (1 <= int(day) <= 31):
            continue
        if not all(TIME.match(t) for t in times):
            continue
        norm = []
        for t in times:
            h, m = t.split(":")
            norm.append("%02d:%02d" % (int(h), int(m)))
        by_day.setdefault(int(day), norm)
    return by_day


START = "/* HABOUS_INLINE_START"
END = "/* HABOUS_INLINE_END */"


def update_inline():
    """Recopie tous les mois disponibles dans le bloc inline de index.html.

    L'application embarque les tableaux pour fonctionner hors ligne ; le bloc est
    encadre par deux marqueurs et regenere ici, jamais edite a la main.
    """
    index = os.path.join(ROOT, "index.html")
    with open(index, encoding="utf-8") as fh:
        html = fh.read()
    i, j = html.find(START), html.find(END)
    if i < 0 or j < 0:
        print("note: marqueurs inline absents de index.html, bloc non mis a jour")
        return
    pack = {}
    for name in sorted(os.listdir(OUT_DIR)):
        if not name.endswith(".json"):
            continue
        with open(os.path.join(OUT_DIR, name), encoding="utf-8") as fh:
            data = json.load(fh)
        pack[data["month"]] = data["cities"]
    lit = json.dumps(pack, separators=(",", ":"), sort_keys=True)
    block = (START + " (genere par scripts/fetch-habous.py - ne pas editer a la main) */\n"
             "        var HABOUS_DATA = " + lit + ";\n        ")
    new = html[:i] + block + html[j:]
    if new == html:
        print("Inline inchange (%d mois)." % len(pack))
        return
    with open(index, "w", encoding="utf-8") as fh:
        fh.write(new)
    print("Inline mis a jour: %d mois (%s)." % (len(pack), ", ".join(sorted(pack))))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--month", default=dt.date.today().strftime("%Y-%m"))
    ap.add_argument("--check", action="store_true")
    args = ap.parse_args()

    year, month = (int(x) for x in args.month.split("-"))
    ndays = calendar.monthrange(year, month)[1]
    cities, errors = {}, []

    for slug in CITIES:
        try:
            html = fetch(BASE.format(slug=slug))
        except Exception as exc:  # reseau / page indisponible
            errors.append("%s: %s" % (slug, exc))
            continue
        rows = parse_rows(html)
        missing = [d for d in range(1, ndays + 1) if d not in rows]
        if missing:
            errors.append("%s: jours manquants %s" % (slug, ", ".join(map(str, missing[:8]))))
            continue
        cities[slug] = ["".join(t.replace(":", "") for t in rows[d]) for d in range(1, ndays + 1)]

    if errors:
        print("ECHEC: aucune donnee ecrite.")
        for e in errors:
            print("  -", e)
        return 1

    # controle de vraisemblance : pas de saut de plus de 2 minutes d'un jour a l'autre
    for slug, rows in cities.items():
        for i in range(1, len(rows)):
            for k in range(6):
                a, b = rows[i - 1][4 * k:4 * k + 4], rows[i][4 * k:4 * k + 4]
                am = int(a[:2]) * 60 + int(a[2:])
                bm = int(b[:2]) * 60 + int(b[2:])
                if abs(bm - am) > 2:
                    print("ECHEC: saut invraisemblable %s jour %d (%s -> %s)" % (slug, i + 1, a, b))
                    return 1

    payload = {
        "month": args.month,
        "source": "Tableaux officiels du Ministere des Habous et des Affaires Islamiques "
                  "(habous.gov.ma), republies par prayertimes.ma. Heure legale locale du Maroc.",
        "cities": cities,
    }
    text = json.dumps(payload, ensure_ascii=False, indent=1, sort_keys=True) + "\n"

    if args.check:
        print("OK (%d villes x %d jours) - rien ecrit" % (len(cities), ndays))
        return 0

    os.makedirs(OUT_DIR, exist_ok=True)
    path = os.path.join(OUT_DIR, "%s.json" % args.month)
    old = None
    if os.path.exists(path):
        with open(path, encoding="utf-8") as fh:
            old = fh.read()
    if old == text:
        print("Inchange: %s" % path)
        update_inline()
        return 0
    with open(path, "w", encoding="utf-8") as fh:
        fh.write(text)
    print("Ecrit: %s (%d villes x %d jours)" % (path, len(cities), ndays))
    update_inline()
    return 0


if __name__ == "__main__":
    sys.exit(main())
