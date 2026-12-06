"""Pruebas del indexador manual sobre una coleccion pequena con valores calculables a mano.

    cd indexador_manual && python -m pytest
"""

import math
import sqlite3
import sys
from pathlib import Path

import pytest

AQUI = Path(__file__).resolve().parent
sys.path.insert(0, str(AQUI.parent))

from indexador import formato  # noqa: E402
from indexador.construir import RAIZ_REPO, ConfigIndexador, construir  # noqa: E402
from indexador.leer import Indice  # noqa: E402

PERFIL_BASE = RAIZ_REPO / "normalizacion" / "perfiles" / "p1_base.conf"
PERFIL_STEMMING = RAIZ_REPO / "normalizacion" / "perfiles" / "p2_stemming.conf"

# Con p1_base (minusculas y 33 stopwords de Lucene; "the" y "and" se descartan):
#   doc 0: fossil fossil bone        doc 1: bone egg        doc 2: egg egg egg nest        doc 3: (vacio)
TEXTOS = {
    10: "The fossil and the fossil bone",
    20: "Bone and egg",
    30: "Egg EGG egg nest",
    40: "the and",
}


@pytest.fixture
def coleccion(tmp_path):
    carpeta = tmp_path / "datos"
    (carpeta / "repositorio").mkdir(parents=True)
    con = sqlite3.connect(carpeta / "arana.db")
    con.execute("CREATE TABLE documentos (id INTEGER PRIMARY KEY, ruta_archivo_txt TEXT)")
    for id_bd, texto in TEXTOS.items():
        ruta = f"repositorio/{id_bd}.txt"
        (carpeta / ruta).write_text(texto, encoding="utf-8")
        con.execute("INSERT INTO documentos VALUES (?, ?)", (id_bd, ruta))
    con.commit()
    con.close()
    conf = tmp_path / "indexador.conf"
    conf.write_text(
        "[coleccion]\nbase_datos = datos/arana.db\nlimite_documentos = 0\n\n"
        f"[indexador]\nperfil = {PERFIL_BASE.as_posix()}\ncodificacion = vbyte\nprocesos = 1\n"
        "salida = indices\n", encoding="utf-8")
    return conf


def indexar(conf, **opciones):
    cfg = ConfigIndexador(conf, **opciones)
    e = construir(cfg, avisar=lambda *_: None)
    return cfg.salida / e["archivo"], e


# ---------------------------------------------------------------- byte variable


def test_vbyte_ejemplo_de_manning():
    # Manning et al. (2008), tabla 5.4: 824 -> 00000110 10111000 ; 5 -> 10000101
    assert formato.vb_codificar(824) == bytes([0b00000110, 0b10111000])
    assert formato.vb_codificar(5) == bytes([0b10000101])
    assert formato.vb_codificar(214577) == bytes([0b00001101, 0b00001100, 0b10110001])


def test_vbyte_ida_y_vuelta():
    numeros = [0, 1, 127, 128, 16383, 16384, 2 ** 21, 2 ** 32 - 1]
    datos = b"".join(formato.vb_codificar(n) for n in numeros)
    assert formato.vb_decodificar(datos) == numeros


@pytest.mark.parametrize("codificacion", [formato.FIJA, formato.VBYTE])
def test_lista_ida_y_vuelta(codificacion):
    from array import array
    pares = array("I", [0, 3, 5, 1, 200, 70000, 100000, 2])
    datos = formato.codificar_lista(pares, codificacion)
    assert formato.decodificar_lista(datos, 0, len(datos), codificacion) == \
        [(0, 3), (5, 1), (200, 70000), (100000, 2)]


# ---------------------------------------------------------------- indice completo


def test_encabezado_y_secciones(coleccion):
    ruta, e = indexar(coleccion)
    datos = ruta.read_bytes()
    assert datos[:8] == b"PALEOIDX"
    with Indice(ruta) as ix:
        assert ix.perfil == "p1_base"
        assert ix.n_docs == 4
        assert ix.n_terminos == 4          # bone, egg, fossil, nest
        assert ix.n_postings == 6          # bone 2 + egg 2 + fossil 1 + nest 1
        assert ix.tam_total == len(datos) == e["bytes_total"]
        assert ix.off_docs == 96
        assert ix.off_vocab == 96 + 4 * 12
        assert ix.off_cadenas == ix.off_vocab + 4 * 16
        # cadenas: largo + texto, en orden alfabetico
        assert datos[ix.off_cadenas:ix.off_postings] == b"\x04bone\x03egg\x06fossil\x04nest"
        assert [d[0] for d in ix.documentos()] == [10, 20, 30, 40]
        assert [d[1] for d in ix.documentos()] == [3, 2, 4, 0]


def test_postings_df_e_idf(coleccion):
    ruta, _ = indexar(coleccion)
    with Indice(ruta) as ix:
        df, idf, lista = ix.postings("egg")
        assert (df, lista) == (2, [(1, 1), (2, 3)])
        assert idf == pytest.approx(math.log2(4 / 2))
        assert ix.postings("fossil")[2] == [(0, 2)]
        assert ix.postings("the") is None          # stopword
        assert ix.postings("zzz") is None


def test_normas(coleccion):
    ruta, _ = indexar(coleccion)
    idf2, idf1 = math.log2(4 / 2), math.log2(4 / 1)
    w = lambda tf, idf: (1 + math.log2(tf)) * idf  # noqa: E731
    esperadas = [
        math.sqrt(w(2, idf1) ** 2 + w(1, idf2) ** 2),   # fossil x2, bone
        math.sqrt(w(1, idf2) ** 2 + w(1, idf2) ** 2),   # bone, egg
        math.sqrt(w(3, idf2) ** 2 + w(1, idf1) ** 2),   # egg x3, nest
        0.0,
    ]
    with Indice(ruta) as ix:
        for (_, _, norma), esperada in zip(ix.documentos(), esperadas):
            assert norma == pytest.approx(esperada, rel=1e-6)


def test_busqueda_coseno(coleccion):
    ruta, _ = indexar(coleccion)
    with Indice(ruta) as ix:
        resultados = ix.buscar(["egg"])
        # egg esta en el doc 1 (bone, egg) y en el doc 2 (egg x3, nest). Pesos: egg en doc 2 =
        # (1 + log2 3) * 1 ~ 2,585 ; nest = 1 * log2(4) = 2. Coseno: doc 2 = 2,585 / sqrt(2,585^2 + 2^2)
        # ~ 0,791 ; doc 1 = 1 / sqrt(1 + 1) ~ 0,707
        assert [d for _, d in resultados] == [2, 1]
        w = 1 + math.log2(3)
        assert resultados[0][0] == pytest.approx(w / math.sqrt(w * w + 4), rel=1e-6)
        assert resultados[1][0] == pytest.approx(1 / math.sqrt(2), rel=1e-6)
        assert ix.buscar(["the"]) == []


def test_vocabulario_con_df_y_cf(coleccion):
    ruta, _ = indexar(coleccion)
    with Indice(ruta) as ix:
        # cf = ocurrencias totales: egg 1 + 3, fossil 2
        assert list(ix.vocabulario()) == [("bone", 2, 2), ("egg", 2, 4), ("fossil", 1, 2), ("nest", 1, 1)]


def test_fija_y_vbyte_dan_lo_mismo(coleccion, tmp_path):
    ruta_vb, e_vb = indexar(coleccion, codificacion="vbyte")
    ruta_fija, e_fija = indexar(coleccion, codificacion="fija")
    assert e_fija["bytes_postings"] == 8 * e_fija["postings"]
    assert e_vb["bytes_postings"] < e_fija["bytes_postings"]
    with Indice(ruta_vb) as a, Indice(ruta_fija) as b:
        for t in ("bone", "egg", "fossil", "nest"):
            assert a.postings(t) == b.postings(t)
        assert a.documentos() == b.documentos()


def test_varios_procesos_dan_el_mismo_archivo(coleccion, tmp_path):
    ruta1, _ = indexar(coleccion, procesos=1, salida=str(tmp_path / "uno"))
    ruta2, _ = indexar(coleccion, procesos=3, salida=str(tmp_path / "tres"))
    assert ruta1.read_bytes() == ruta2.read_bytes()


def test_perfil_con_stemming(coleccion):
    ruta, _ = indexar(coleccion, perfil=str(PERFIL_STEMMING))
    with Indice(ruta) as ix:
        assert ix.perfil == "p2_stemming"
        assert ix.postings("fossil") is not None


def test_estadisticas_csv(coleccion):
    _, e = indexar(coleccion)
    indexar(coleccion, codificacion="fija")
    csv = (coleccion.parent / "indices" / "estadisticas.csv").read_text(encoding="utf-8").splitlines()
    assert len(csv) == 3 and csv[0].startswith("fecha,perfil,codificacion")
    assert e["vocabulario"] == 4 and e["ocurrencias"] == 9
