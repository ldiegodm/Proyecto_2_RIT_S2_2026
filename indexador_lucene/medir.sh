#!/usr/bin/env bash
# Mediciones del indexador de Lucene para el documento.
#   1) 3 repeticiones de la configuracion oficial (indexador.conf) -> ../indices/lucene/mediciones.csv
#   2) una corrida por variante, cambiando una sola opcion -> ../indices/lucene_variantes/<variante>/mediciones.csv
# Uso: ./gradlew installDist && ./medir.sh
set -euo pipefail
cd "$(dirname "$0")"
BIN=build/install/indexar-lucene/bin/indexar-lucene
[ -x "$BIN" ] || { echo "Compile primero: ./gradlew installDist"; exit 1; }
filtro() { grep -v '^   [0-9,]* documentos$' | grep -v 'org.apache.lucene\|^INFO\|^WARNING' || true; }

for rep in 1 2 3; do
  echo "### Configuracion oficial, repeticion $rep"
  "$BIN" --conf indexador.conf 2>&1 | filtro
done

variante() {
  local nombre=$1; shift
  echo "### Variante $nombre ($*)"
  "$BIN" --conf indexador.conf --salida "../indices/lucene_variantes/$nombre" "$@" 2>&1 | filtro
}
variante posiciones     --set indexador.ocurrencias=posiciones
variante sin_fusionar   --set indexador.fusionar_segmentos=no
variante lz4            --set indexador.compresion_almacenados=velocidad
variante compuesto      --set indexador.archivo_compuesto=si
variante bm25           --set indexador.similitud=bm25
variante un_hilo        --set indexador.hilos=1
