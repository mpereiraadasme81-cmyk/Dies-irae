#!/bin/bash
# Genera el mundo entero desde cero en un servidor de pruebas ya preparado.
#   construir.sh <carpeta del servidor> <orden que arranca el servidor en segundo plano> <orden que lo para>
set -e
AQUI=$(cd "$(dirname "$0")" && pwd); S=$1
eval "$3"; rm -rf "$S/mapa"; mkdir -p "$S/mapa/datapacks"
python3 - "$AQUI" "$S/mapa" <<'P'
import sys; sys.path.insert(0, sys.argv[1])
import terreno, datapack, json
terreno.construir(); datapack.generar(); datapack.escribir(sys.argv[2] + '/datapacks/mapa')
json.dump({'mundoSinEpisodios': True}, open(sys.argv[2] + '/dies-irae-episodios.json', 'w'))
json.dump({'activa': True, 'radio': terreno.RADIO_TORMENTA, 'episodioAplicado': 0}, open(sys.argv[2] + '/dies-irae-tormenta.json', 'w'))
P
eval "$2"; python3 "$AQUI/obra.py" "$S/mapa"
