"""Punto de entrada: `py -3.15 -m deko` desde la carpeta pc/."""

import asyncio

from deko.server import log, run


def main() -> None:
    try:
        asyncio.run(run())
    except KeyboardInterrupt:
        log("Servidor detenido.")


if __name__ == "__main__":
    main()
