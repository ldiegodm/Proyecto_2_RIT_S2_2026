"""Compara dos vocabularios termino<TAB>df<TAB>cf (por ejemplo Lucene contra el indice propio).

    python comparar_vocabularios.py A.tsv B.tsv [--max-ejemplos 20]

Informa cuantos terminos tiene cada uno, los que estan solo en uno de los dos y los que tienen df o cf
distintos. Sale con codigo 1 si hay alguna diferencia.
"""

import argparse
import sys


def leer(ruta):
    voc = {}
    with open(ruta, encoding="utf-8") as f:
        for linea in f:
            t, df, cf = linea.rstrip("\n").split("\t")
            voc[t] = (int(df), int(cf))
    return voc


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("a")
    ap.add_argument("b")
    ap.add_argument("--max-ejemplos", type=int, default=20)
    args = ap.parse_args()
    a, b = leer(args.a), leer(args.b)
    solo_a = sorted(set(a) - set(b))
    solo_b = sorted(set(b) - set(a))
    distintos = sorted(t for t in set(a) & set(b) if a[t] != b[t])
    for nombre, voc in ((args.a, a), (args.b, b)):
        print(f"{nombre}: {len(voc)} terminos, {sum(v[0] for v in voc.values())} postings, "
              f"{sum(v[1] for v in voc.values())} ocurrencias")
    print(f"solo en A: {len(solo_a)}   solo en B: {len(solo_b)}   df/cf distintos: {len(distintos)}")
    n = args.max_ejemplos
    for t in solo_a[:n]:
        print(f"  solo A: {t!r} {a[t]}")
    for t in solo_b[:n]:
        print(f"  solo B: {t!r} {b[t]}")
    for t in distintos[:n]:
        print(f"  distinto: {t!r} A={a[t]} B={b[t]}")
    iguales = not (solo_a or solo_b or distintos)
    print("IDENTICOS" if iguales else "DIFERENTES")
    sys.exit(0 if iguales else 1)


if __name__ == "__main__":
    main()
