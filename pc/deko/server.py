"""PanelServer (fase 2): WebSocket en 127.0.0.1:8765 que atiende al celular.

Flujo de una conexión:
1. El celular se conecta y manda `hello` con su token y la versión de la app.
2. La PC revisa el token y contesta `welcome` (aceptada o rechazada).
3. Mientras dure la sesión, el celular manda `ping` cada 5 s y la PC
   contesta `pong`. Si pasan 15 s sin recibir nada, la PC cierra.
"""

from __future__ import annotations

import asyncio
import datetime as dt

from websockets.asyncio.server import ServerConnection, serve
from websockets.exceptions import ConnectionClosed

from deko import __version__
from deko.protocol import (
    DEV_TOKEN,
    HEARTBEAT_TIMEOUT_SECONDS,
    PORT,
    Message,
    ProtocolError,
)

# Solo la propia PC: el túnel de adb llega por aquí y nadie de la red local lo ve.
HOST = "127.0.0.1"

# Tiempo máximo para que el celular se presente con `hello`.
HELLO_TIMEOUT_SECONDS = 5


def log(text: str) -> None:
    print(f"[{dt.datetime.now():%H:%M:%S}] {text}", flush=True)


async def handle(ws: ServerConnection) -> None:
    peer = "%s:%s" % ws.remote_address[:2]
    log(f"Nueva conexión desde {peer}, esperando hello…")
    try:
        if not await authenticate(ws):
            return
        await session(ws)
    except ConnectionClosed:
        pass
    finally:
        log(f"Celular desconectado ({peer})")


async def authenticate(ws: ServerConnection) -> bool:
    """Espera el `hello`, revisa el token y contesta `welcome`."""
    try:
        raw = await asyncio.wait_for(ws.recv(), HELLO_TIMEOUT_SECONDS)
        hello = Message.from_json(raw)
    except TimeoutError:
        log("No llegó el hello a tiempo; cierro la conexión.")
        await ws.close(code=1008, reason="sin hello")
        return False
    except ProtocolError as exc:
        log(f"Mensaje inválido en vez de hello: {exc}")
        await ws.close(code=1008, reason="mensaje invalido")
        return False

    if hello.type != "hello":
        log(f"Se esperaba hello y llegó '{hello.type}'; cierro la conexión.")
        await ws.close(code=1008, reason="se esperaba hello")
        return False

    app_version = hello.payload.get("appVersion", "?")
    if hello.payload.get("token") != DEV_TOKEN:
        log(f"Token incorrecto (app {app_version}); sesión rechazada.")
        await ws.send(
            Message("welcome", {"accepted": False, "reason": "token"}).to_json()
        )
        await ws.close(code=1008, reason="token incorrecto")
        return False

    await ws.send(
        Message(
            "welcome", {"accepted": True, "serverVersion": __version__}
        ).to_json()
    )
    log(f"Celular conectado (app {app_version}). Sesión aceptada.")
    return True


async def session(ws: ServerConnection) -> None:
    """Atiende la sesión ya autenticada: por ahora, solo el latido."""
    while True:
        try:
            raw = await asyncio.wait_for(ws.recv(), HEARTBEAT_TIMEOUT_SECONDS)
        except TimeoutError:
            log(f"Sin latido en {HEARTBEAT_TIMEOUT_SECONDS} s; cierro la conexión.")
            await ws.close(code=1001, reason="sin latido")
            return

        try:
            msg = Message.from_json(raw)
        except ProtocolError as exc:
            log(f"Mensaje inválido, lo ignoro: {exc}")
            continue

        if msg.type == "ping":
            await ws.send(Message("pong", {}, id=msg.id).to_json())
        elif msg.type == "pong":
            pass  # Respuesta a un ping nuestro (la PC aún no manda pings).
        else:
            log(f"Tipo de mensaje aún no soportado: '{msg.type}'")


async def run() -> None:
    async with serve(handle, HOST, PORT) as server:
        log(f"deko {__version__}: escuchando en ws://{HOST}:{PORT}")
        log("Recuerda el túnel: adb reverse tcp:8765 tcp:8765  (Ctrl+C para salir)")
        await server.serve_forever()
