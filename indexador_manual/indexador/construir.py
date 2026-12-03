"""Construccion del indice invertido TF-IDF en el archivo binario descrito en formato.py.

Fases (cada una se cronometra por separado):
  1. Lectura y normalizacion: los documentos se reparten entre varios procesos; cada proceso lee el
     .txt, lo pasa por paleonorm y devuelve cuantas veces aparece cada termino (tf).
  2. Inversion: el proceso principal recibe los documentos en orden de id y agrega el par
     (documento, tf) al final de la lista de cada termino. Como llegan en orden, las listas quedan
     ordenadas por documento sin tener que ordenarlas despues.
  3. Pesos: con N y el df de cada termino se calcula idf = log2(N / df) y la norma de cada
     documento, sqrt(suma de w^2) con w = (1 + log2 tf) * idf (formulas de la clase 8).
  4. Escritura: se ordena el vocabulario, se codifican las listas y se escriben las secciones.

El indice guarda tf y no el peso w ya multiplicado: tf es un entero pequeno que se comprime bien en
byte variable, mientras que un float ocupa siempre 4 bytes. El peso se recalcula al consultar con
una multiplicacion, porque idf y la norma ya quedan precalculados en el archivo.
"""

import configparser
import csv
import math
import os
import sqlite3
import sys
import time
from array import array
from collections import Counter
from datetime import datetime
from multiprocessing import Pool
from pathlib import Path

from . import formato

RAIZ_REPO = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(RAIZ_REPO / "normalizacion" / "python"))
from paleonorm import Normalizador  # noqa: E402

# ---------------------------------------------------------------- configuracion


class ConfigIndexador:
    """Lee indexador.conf (formato INI de Linux, mismo estilo que los perfiles de normalizacion).
    Las rutas son relativas a la carpeta del archivo .conf."""

    def __init__(self, ruta_conf, perfil=None, codificacion=None, procesos=None, limite=None,
                 salida=None):
        ruta_conf = Path(ruta_conf).resolve()
        cp = configparser.ConfigParser(interpolation=None, comment_prefixes=("#", ";"),
                                       inline_comment_prefixes=None)
        with open(ruta_conf, encoding="utf-8") as f:
            cp.read_file(f)
        base = ruta_conf.parent

        def ruta(valor):
            return (base / valor.strip()).resolve()

        self.base_datos = ruta(cp.get("coleccion", "base_datos"))
        self.limite = cp.getint("coleccion", "limite_documentos", fallback=0)
        self.perfil = ruta(cp.get("indexador", "perfil"))
        self.codificacion = cp.get("indexador", "codificacion", fallback="vbyte").strip().lower()
        self.procesos = cp.getint("indexador", "procesos", fallback=0)
        self.salida = ruta(cp.get("indexador", "salida"))

        # Las opciones de la linea de comandos ganan sobre el archivo (para correr los 3 perfiles
        # sin editarlo).
        if perfil:
            self.perfil = Path(perfil).resolve()
        if codificacion:
            self.codificacion = codificacion.lower()
        if procesos is not None:
            self.procesos = procesos
        if limite is not None:
            self.limite = limite
        if salida:
            self.salida = Path(salida).resolve()

        if self.codificacion not in formato.CODIFICACIONES:
            raise ValueError(f"codificacion debe ser una de {list(formato.CODIFICACIONES)}")
        if self.procesos <= 0:
            self.procesos = os.cpu_count() or 1


# ---------------------------------------------------------------- fase 1: en cada proceso

_normalizador = None


def _iniciar_proceso(ruta_perfil):
    global _normalizador
    _normalizador = Normalizador.desde_archivo(ruta_perfil)


def _procesar(ruta_txt):
    """Lee un documento y devuelve (cantidad de terminos, {termino: tf})."""
    with open(ruta_txt, encoding="utf-8", errors="replace") as f:
        terminos = _normalizador.terminos(f.read())
    return len(terminos), Counter(terminos)


# ---------------------------------------------------------------- construccion


def leer_documentos(base_datos, limite=0):
    """[(id_bd, ruta absoluta del .txt)] en orden de id."""
    carpeta = Path(base_datos).parent
    con = sqlite3.connect(f"file:{base_datos}?mode=ro", uri=True)
    sql = "SELECT id, ruta_archivo_txt FROM documentos ORDER BY id"
    if limite > 0:
        sql += f" LIMIT {int(limite)}"
    docs = [(id_bd, str(carpeta / ruta)) for id_bd, ruta in con.execute(sql)]
    con.close()
    return docs


def construir(cfg, avisar=print):
    """Construye el indice. Devuelve un diccionario con las estadisticas de la corrida."""
    t_inicio = time.perf_counter()
    perfil = Normalizador.desde_archivo(cfg.perfil).config.nombre
    docs = leer_documentos(cfg.base_datos, cfg.limite)
    n_docs = len(docs)
    avisar(f"Perfil {perfil}, {n_docs} documentos, {cfg.procesos} procesos, "
           f"codificacion {cfg.codificacion}")

    # Fases 1 y 2: normalizar en paralelo e invertir en el proceso principal.
    listas = {}                      # termino -> array('I') intercalado [doc, tf, doc, tf, ...]
    num_terminos = array("I", bytes(4 * n_docs))
    ocurrencias = 0
    rutas = [ruta for _, ruta in docs]
    with Pool(cfg.procesos, initializer=_iniciar_proceso, initargs=(str(cfg.perfil),)) as pool:
        resultados = pool.imap(_procesar, rutas, chunksize=32)
        for doc, (cantidad, tfs) in enumerate(resultados):
            num_terminos[doc] = cantidad
            ocurrencias += cantidad
            for termino, tf in tfs.items():
                lista = listas.get(termino)
                if lista is None:
                    lista = listas[termino] = array("I")
                lista.append(doc)
                lista.append(tf)
            if (doc + 1) % 5000 == 0:
                avisar(f"  {doc + 1} / {n_docs} documentos")
    t_normalizacion = time.perf_counter()

    # Fase 3: idf y normas.
    vocabulario = sorted(listas, key=lambda t: t.encode("ascii"))
    peso_tf = [0.0] + [1.0 + math.log2(f) for f in range(1, 1 << 16)]
    normas2 = [0.0] * n_docs
    idfs = []
    postings = 0
    for termino in vocabulario:
        lista = listas[termino]
        df = len(lista) // 2
        postings += df
        idf = math.log2(n_docs / df)
        idfs.append(idf)
        if idf == 0.0:
            continue
        for i in range(0, len(lista), 2):
            tf = lista[i + 1]
            w = (peso_tf[tf] if tf < 65536 else 1.0 + math.log2(tf)) * idf
            normas2[lista[i]] += w * w
    t_pesos = time.perf_counter()

    # Fase 4: escritura.
    cfg.salida.mkdir(parents=True, exist_ok=True)
    ruta_idx = cfg.salida / f"{perfil}_{cfg.codificacion}.idx"
    codificacion = formato.CODIFICACIONES[cfg.codificacion]

    cadenas = bytearray()
    registros_vocab = bytearray()
    bloques_postings = []
    tam_postings = 0
    for termino, idf in zip(vocabulario, idfs):
        texto = termino.encode("ascii")
        if len(texto) > formato.LARGO_MAXIMO_TERMINO:
            raise ValueError(f"termino de mas de 255 bytes: {termino[:40]}...")
        bloque = formato.codificar_lista(listas[termino], codificacion)
        registros_vocab += formato.TERMINO.pack(len(cadenas), len(listas[termino]) // 2, idf,
                                                tam_postings)
        cadenas.append(len(texto))
        cadenas += texto
        bloques_postings.append(bloque)
        tam_postings += len(bloque)
    if tam_postings >= formato.LIMITE_U32 or len(cadenas) >= formato.LIMITE_U32:
        raise ValueError("una seccion pasa de 4 GB; los desplazamientos son de 32 bits")

    registros_docs = bytearray()
    for doc, (id_bd, _) in enumerate(docs):
        registros_docs += formato.DOCUMENTO.pack(id_bd, num_terminos[doc], math.sqrt(normas2[doc]))

    off_docs = formato.ENCABEZADO.size
    off_vocab = off_docs + len(registros_docs)
    off_cadenas = off_vocab + len(registros_vocab)
    off_postings = off_cadenas + len(cadenas)
    tam_total = off_postings + tam_postings
    encabezado = formato.ENCABEZADO.pack(
        formato.MAGIA, formato.VERSION, codificacion, n_docs, len(vocabulario), 0, postings,
        off_docs, off_vocab, off_cadenas, off_postings, tam_total, perfil.encode("ascii")[:24])

    with open(ruta_idx, "wb") as f:
        f.write(encabezado)
        f.write(registros_docs)
        f.write(registros_vocab)
        f.write(cadenas)
        for bloque in bloques_postings:
            f.write(bloque)
    t_fin = time.perf_counter()

    estadisticas = {
        "fecha": datetime.now().isoformat(timespec="seconds"),
        "perfil": perfil,
        "codificacion": cfg.codificacion,
        "procesos": cfg.procesos,
        "documentos": n_docs,
        "ocurrencias": ocurrencias,
        "vocabulario": len(vocabulario),
        "postings": postings,
        "bytes_encabezado": formato.ENCABEZADO.size,
        "bytes_documentos": len(registros_docs),
        "bytes_vocabulario": len(registros_vocab),
        "bytes_cadenas": len(cadenas),
        "bytes_postings": tam_postings,
        "bytes_total": tam_total,
        "bytes_por_posting": round(tam_postings / postings, 3) if postings else 0,
        "seg_normalizacion": round(t_normalizacion - t_inicio, 1),
        "seg_pesos": round(t_pesos - t_normalizacion, 1),
        "seg_escritura": round(t_fin - t_pesos, 1),
        "seg_total": round(t_fin - t_inicio, 1),
        "archivo": ruta_idx.name,
    }
    _anotar_estadisticas(cfg.salida / "estadisticas.csv", estadisticas)
    return estadisticas


def _anotar_estadisticas(ruta_csv, fila):
    """Agrega una fila por corrida, para comparar perfiles y codificaciones en el documento."""
    nuevo = not ruta_csv.exists()
    with open(ruta_csv, "a", newline="", encoding="utf-8") as f:
        escritor = csv.DictWriter(f, fieldnames=list(fila))
        if nuevo:
            escritor.writeheader()
        escritor.writerow(fila)
