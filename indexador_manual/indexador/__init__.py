"""Indexador manual de PaleoBusca: indice invertido TF-IDF en un archivo binario propio.

    python -m indexador construir [--conf indexador.conf] [--perfil ...] [--codificacion fija|vbyte]
    python -m indexador resumen  ARCHIVO.idx
    python -m indexador termino  ARCHIVO.idx TERMINO
    python -m indexador vocabulario ARCHIVO.idx SALIDA.tsv
    python -m indexador buscar   ARCHIVO.idx "consulta" [--conf indexador.conf]
"""
