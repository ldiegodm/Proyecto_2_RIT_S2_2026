"""Vocabulario de referencia calculado con paleonorm (la normalizacion de Python del indice propio).

Recorre la coleccion igual que los indexadores (tabla documentos de arana.db + el .txt de cada
documento), normaliza cada documento con un perfil y escribe una linea por termino:

    termino<TAB>df<TAB>cf        (df = documentos que lo contienen, cf = ocurrencias totales)

ordenado por bytes UTF-8, el mismo formato que "estadisticas-lucene --vocabulario". Con
comparar_vocabularios.py se comprueba que el indice de Lucene tiene exactamente estos terminos y
frecuencias, es decir, que la unica diferencia entre los dos indices es la herramienta.

    python vocabulario_paleonorm.py --conf ../../normalizacion/perfiles/p2_stemming.conf \
        --datos ../../datos --salida p2_python.tsv [--procesos N] [--max-docs N]
"""

import argparse
import os
import sqlite3
import sys
import time
from collections import Counter
from multiprocessing import Pool
from pathlib import Path

RAIZ = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(RAIZ / "normalizacion" / "python"))

_norm = None
_datos = None


def _iniciar(conf, datos):
    global _norm, _datos
    from paleonorm import Normalizador
    _norm = Normalizador.desde_archivo(conf)
    _datos = Path(datos)


def _procesar(ruta):
    # Igual que el indexador de Lucene: UTF-8 con reemplazo y fines de linea universales.
    try:
        texto = (_datos / ruta).read_text(encoding="utf-8", errors="replace") if ruta else ""
    except FileNotFoundError:
        texto = ""
    return Counter(_norm.terminos(texto))


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--conf", required=True)
    ap.add_argument("--datos", required=True)
    ap.add_argument("--base-datos", default="arana.db")
    ap.add_argument("--salida", required=True)
    ap.add_argument("--procesos", type=int, default=os.cpu_count())
    ap.add_argument("--max-docs", type=int, default=0)
    args = ap.parse_args()

    bd = Path(args.datos) / args.base_datos
    con = sqlite3.connect(f"file:{bd.as_posix()}?mode=ro", uri=True)
    sql = "SELECT ruta_archivo_txt FROM documentos ORDER BY id" + (f" LIMIT {args.max_docs}" if args.max_docs else "")
    rutas = [r[0] or "" for r in con.execute(sql)]
    con.close()

    t0 = time.perf_counter()
    df, cf = Counter(), Counter()
    with Pool(args.procesos, initializer=_iniciar, initargs=(args.conf, args.datos)) as pool:
        for c in pool.imap(_procesar, rutas, chunksize=64):
            df.update(c.keys())
            cf.update(c)
    seg = time.perf_counter() - t0

    terminos = sorted(df, key=lambda t: t.encode("utf-8"))
    with open(args.salida, "w", encoding="utf-8", newline="\n") as f:
        for t in terminos:
            f.write(f"{t}\t{df[t]}\t{cf[t]}\n")
    print(f"{Path(args.conf).stem}: {len(rutas)} documentos, {len(terminos)} terminos, "
          f"{sum(df.values())} postings, {sum(cf.values())} ocurrencias, {seg:.1f} s ({args.procesos} procesos)")


if __name__ == "__main__":
    main()
