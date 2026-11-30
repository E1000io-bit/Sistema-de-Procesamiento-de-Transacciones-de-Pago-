"""
Valida los T-invariantes de un log de transiciones con UNA sola expresion regular.

Uso:  python validar_invariantes.py logs/transiciones_aleatoria_1.txt

La regex sigue los caminos de la red:
    T0 -> ( T1 T2 T3 | T4 T5 | T6 T7 T8 ) -> T9
Entre transicion y transicion hay un comodin lazy (.*?) agrupado, que captura lo que
dispararon otros hilos en el medio. Cada match se reemplaza por sus grupos (se borran
las transiciones del invariante y queda lo intercalado, en orden) y se repite hasta que
no haya mas reemplazos. Como los tres invariantes van en la misma regex, ninguno le
"roba" transiciones (T0, T9) a otro.
"""

import re
import sys
from collections import Counter

REGEX_INVARIANTES = re.compile(
    r"T0(.*?)"
    r"(?:T1(.*?)T2(.*?)T3"   # tarjeta
    r"|T4(.*?)T5"            # alto riesgo
    r"|T6(.*?)T7(.*?)T8)"    # transferencia
    r"(.*?)T9"
)

TIPO_POR_TRANSICION = {"T3": "Tarjeta", "T5": "Alto riesgo", "T8": "Transferencia"}


def reemplazar_por_grupos(match):
    return "".join(g for g in match.groups() if g)


def validar(log):
    restante = log
    iteraciones = 0
    total = 0
    while True:
        restante, reemplazos = REGEX_INVARIANTES.subn(reemplazar_por_grupos, restante)
        if reemplazos == 0:
            break
        total += reemplazos
        iteraciones += 1
    return restante, total, iteraciones


def main():
    if len(sys.argv) != 2:
        print("Uso: python validar_invariantes.py <archivo_log>")
        sys.exit(2)
    with open(sys.argv[1], encoding="utf-8") as archivo:
        log = "".join(archivo.read().split())

    transiciones = Counter(re.findall(r"T\d", log))
    restante, total, iteraciones = validar(log)

    print(f"Disparos en el log: {sum(transiciones.values())}")
    print(f"Invariantes encontrados: {total} (en {iteraciones} pasadas)")
    for transicion, tipo in TIPO_POR_TRANSICION.items():
        print(f"  {tipo:<14} {transiciones[transicion]}")
    if restante == "":
        print("RESULTADO: OK - todas las transiciones forman invariantes validos")
        sys.exit(0)
    print(f"RESULTADO: ERROR - sobraron transiciones: {restante}")
    sys.exit(1)


if __name__ == "__main__":
    main()
