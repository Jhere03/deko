"""Protocolo de Deko: todos los mensajes comparten el mismo sobre JSON.

    { "type": "hello", "id": "a1b2c3d4", "payload": { ... } }

- type:    qué clase de mensaje es (hello, welcome, ping, pong...).
- id:      identificador corto y único del mensaje.
- payload: los datos propios de cada tipo (siempre un objeto, aunque esté vacío).
"""

from __future__ import annotations

import json
import secrets
from dataclasses import dataclass, field
from typing import Any

# Puerto del WebSocket (el mismo que se usa en `adb reverse tcp:8765 tcp:8765`).
PORT = 8765

# Token de emparejamiento de PRUEBA para la fase 2.
# En la fase 4 lo reemplaza un token aleatorio que se comparte por QR.
# Tiene que coincidir con DEV_TOKEN en android/.../DekoClient.kt.
DEV_TOKEN = "deko-dev-fase2"

# Latido: el celular manda un ping cada 5 s. Si pasan 15 s sin saber
# nada de él (tres latidos perdidos), la PC da la conexión por muerta.
HEARTBEAT_SECONDS = 5
HEARTBEAT_TIMEOUT_SECONDS = 15


class ProtocolError(ValueError):
    """El texto recibido no es un mensaje válido de Deko."""


@dataclass
class Message:
    type: str
    payload: dict[str, Any] = field(default_factory=dict)
    id: str = field(default_factory=lambda: secrets.token_hex(4))

    def to_json(self) -> str:
        return json.dumps(
            {"type": self.type, "id": self.id, "payload": self.payload},
            ensure_ascii=False,
        )

    @classmethod
    def from_json(cls, text: str | bytes) -> Message:
        try:
            data = json.loads(text)
        except json.JSONDecodeError as exc:
            raise ProtocolError(f"no es JSON: {exc}") from exc
        if not isinstance(data, dict):
            raise ProtocolError("el mensaje no es un objeto JSON")
        type_ = data.get("type")
        id_ = data.get("id")
        payload = data.get("payload", {})
        if not isinstance(type_, str) or not type_:
            raise ProtocolError("falta 'type'")
        if not isinstance(id_, str) or not id_:
            raise ProtocolError("falta 'id'")
        if not isinstance(payload, dict):
            raise ProtocolError("'payload' tiene que ser un objeto")
        return cls(type=type_, payload=payload, id=id_)
