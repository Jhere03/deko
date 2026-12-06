"""Punto de entrada: `py -3.15 -m deko` desde la carpeta pc/."""

from deko import __version__


def main() -> None:
    print(f"deko {__version__} - Hola desde la PC")


if __name__ == "__main__":
    main()
