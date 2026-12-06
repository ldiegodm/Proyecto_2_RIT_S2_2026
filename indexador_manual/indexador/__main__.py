"""Linea de comandos del indexador manual. Se corre desde la carpeta indexador_manual:

    python -m indexador construir                       # usa indexador.conf
    python -m indexador construir --perfil ../normalizacion/perfiles/p3_completo.conf
    python -m indexador resumen ../indices/manual/p2_stemming_vbyte.idx
    python -m indexador termino ../indices/manual/p2_stemming_vbyte.idx fossil
    python -m indexador vocabulario ../indices/manual/p2_stemming_vbyte.idx p2_manual.tsv
    python -m indexador buscar  ../indices/manual/p2_stemming_vbyte.idx "when did stegosaurus live"
"""

import argparse
import sqlite3
import sys
from pathlib import Path

from . import formato
from .construir import RAIZ_REPO, ConfigIndexador, construir
from .leer import Indice

CONF_PREDETERMINADA = Path(__file__).resolve().parents[1] / "indexador.conf"


def cmd_construir(args):
    cfg = ConfigIndexador(args.conf, perfil=args.perfil, codificacion=args.codificacion,
                          procesos=args.procesos, limite=args.limite, salida=args.salida)
    e = construir(cfg)
    print(f"\nIndice: {cfg.salida / e['archivo']}")
    print(f"  documentos {e['documentos']:,}  ocurrencias {e['ocurrencias']:,}  "
          f"vocabulario {e['vocabulario']:,}  postings {e['postings']:,}")
    print(f"  tamano {e['bytes_total'] / 2**20:,.1f} MiB  "
          f"(postings {e['bytes_postings'] / 2**20:,.1f} MiB, {e['bytes_por_posting']} bytes por posting)")
    print(f"  tiempo {e['seg_total']} s  (normalizacion {e['seg_normalizacion']} s, "
          f"pesos {e['seg_pesos']} s, escritura {e['seg_escritura']} s)")


def cmd_resumen(args):
    with Indice(args.indice) as ix:
        print(f"Archivo       {args.indice}")
        print(f"Perfil        {ix.perfil}")
        print(f"Codificacion  {formato.NOMBRE_CODIFICACION[ix.codificacion]}")
        print(f"Documentos    {ix.n_docs:,}")
        print(f"Vocabulario   {ix.n_terminos:,}")
        print(f"Postings      {ix.n_postings:,}")
        print("\nSecciones (para hexdump -C -s INICIO -n BYTES):")
        secciones = [("encabezado", 0, ix.off_docs), ("documentos", ix.off_docs, ix.off_vocab),
                     ("vocabulario", ix.off_vocab, ix.off_cadenas),
                     ("cadenas", ix.off_cadenas, ix.off_postings),
                     ("postings", ix.off_postings, ix.tam_total)]
        for nombre, inicio, fin in secciones:
            print(f"  {nombre:<12} inicio {inicio:>11,} (0x{inicio:08x})  bytes {fin - inicio:>12,}"
                  f"  {100 * (fin - inicio) / ix.tam_total:5.1f} %")
        if args.top:
            entradas = (ix.entrada(i) for i in range(ix.n_terminos))
            mayores = sorted(entradas, key=lambda e: -e[1])[:args.top]
            print(f"\nLos {args.top} terminos con mayor df:")
            for termino, df, idf, _, _ in mayores:
                print(f"  {termino:<20} df {df:>7,}  idf {idf:.3f}")


def cmd_termino(args):
    with Indice(args.indice) as ix:
        i = ix.buscar_termino(args.termino)
        if i is None:
            print(f"'{args.termino}' no esta en el vocabulario (el termino debe ir ya normalizado)")
            return 1
        termino, df, idf, inicio, fin = ix.entrada(i)
        lista = formato.decodificar_lista(ix.datos, inicio, fin, ix.codificacion)
        docs = ix.documentos()
        print(f"Termino '{termino}': registro {i} del vocabulario, en "
              f"0x{ix.off_vocab + i * formato.TERMINO.size:08x}")
        print(f"  df {df:,}  idf {idf:.4f}  lista en 0x{inicio:08x}..0x{fin:08x} ({fin - inicio:,} bytes)")
        for doc, tf in lista[:args.mostrar]:
            print(f"  doc {doc:>6} (id_bd {docs[doc][0]:>6})  tf {tf}")
        if len(lista) > args.mostrar:
            print(f"  ... {len(lista) - args.mostrar:,} mas")


def cmd_vocabulario(args):
    """Exporta termino<TAB>df<TAB>cf para compararlo con el vocabulario de Lucene."""
    with Indice(args.indice) as ix, open(args.salida, "w", encoding="utf-8", newline="\n") as f:
        for termino, df, cf in ix.vocabulario():
            f.write(f"{termino}\t{df}\t{cf}\n")
        print(f"{ix.n_terminos:,} terminos escritos en {args.salida}")


def cmd_buscar(args):
    sys.path.insert(0, str(RAIZ_REPO / "normalizacion" / "python"))
    from paleonorm import Normalizador

    cfg = ConfigIndexador(args.conf)
    with Indice(args.indice) as ix:
        perfil = RAIZ_REPO / "normalizacion" / "perfiles" / f"{ix.perfil}.conf"
        terminos = Normalizador.desde_archivo(perfil).terminos(args.consulta)
        print(f"Consulta normalizada ({ix.perfil}): {' '.join(terminos)}\n")
        resultados = ix.buscar(terminos, args.k)
        docs = ix.documentos()
        titulos = {}
        if cfg.base_datos.exists():
            con = sqlite3.connect(f"file:{cfg.base_datos}?mode=ro", uri=True)
            ids = [docs[d][0] for _, d in resultados]
            marcas = ",".join("?" * len(ids))
            titulos = {i: (t, u) for i, t, u in con.execute(
                f"SELECT id, titulo, url_original FROM documentos WHERE id IN ({marcas})", ids)}
        for pos, (sim, d) in enumerate(resultados, 1):
            titulo, url = titulos.get(docs[d][0], ("", ""))
            print(f"{pos:>2}. {sim:.4f}  [{docs[d][0]}] {titulo}\n    {url}")


def main(argv=None):
    ap = argparse.ArgumentParser(prog="indexador", description=__doc__,
                                 formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = ap.add_subparsers(dest="comando", required=True)

    p = sub.add_parser("construir", help="indexa la coleccion")
    p.add_argument("--conf", default=str(CONF_PREDETERMINADA))
    p.add_argument("--perfil", help="archivo .conf de normalizacion (gana sobre indexador.conf)")
    p.add_argument("--codificacion", choices=list(formato.CODIFICACIONES))
    p.add_argument("--procesos", type=int)
    p.add_argument("--limite", type=int, help="indexar solo los primeros N documentos")
    p.add_argument("--salida", help="carpeta de salida")
    p.set_defaults(func=cmd_construir)

    p = sub.add_parser("resumen", help="encabezado, secciones y terminos mas frecuentes")
    p.add_argument("indice")
    p.add_argument("--top", type=int, default=15)
    p.set_defaults(func=cmd_resumen)

    p = sub.add_parser("termino", help="muestra la lista de postings de un termino")
    p.add_argument("indice")
    p.add_argument("termino")
    p.add_argument("--mostrar", type=int, default=10)
    p.set_defaults(func=cmd_termino)

    p = sub.add_parser("vocabulario", help="exporta termino<TAB>df<TAB>cf (para comparar con Lucene)")
    p.add_argument("indice")
    p.add_argument("salida")
    p.set_defaults(func=cmd_vocabulario)

    p = sub.add_parser("buscar", help="consulta por similitud del coseno")
    p.add_argument("indice")
    p.add_argument("consulta")
    p.add_argument("-k", type=int, default=10)
    p.add_argument("--conf", default=str(CONF_PREDETERMINADA))
    p.set_defaults(func=cmd_buscar)

    args = ap.parse_args(argv)
    return args.func(args) or 0


if __name__ == "__main__":
    sys.exit(main())
