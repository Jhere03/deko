# deko

Deko convierte un celular Android (un Samsung A13) en un **panel táctil fijo** para una PC con Windows,
conectado por cable USB.

## Las dos partes

| Carpeta    | Qué es | Tecnología |
|------------|--------|------------|
| `android/` | La app del celular: la pantalla táctil, siempre en horizontal | Kotlin + Jetpack Compose |
| `pc/`      | El programa residente en Windows que recibe las órdenes del panel | Python + PySide6 |

Se comunican por un WebSocket en el puerto `8765`, que pasa por el cable USB gracias a
`adb reverse tcp:8765 tcp:8765`.

## Requisitos

- Windows con Python 3.15 (`py -3.15`).
- Android Studio (trae el SDK de Android y el JDK). `adb` en el PATH.
- El celular con la depuración USB activada y autorizada (`adb devices` debe mostrarlo como `device`).

## PC: ejecutar

```powershell
cd pc
py -3.15 -m pip install -r requirements.txt
py -3.15 -m deko
```

## Android: compilar e instalar en el celular

La primera vez, crea `android/local.properties` (no se sube al repo) con la ruta del SDK:

```properties
sdk.dir=C\:/Users/<tu-usuario>/AppData/Local/Android/Sdk
```

Luego, desde una terminal PowerShell:

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
cd android
.\gradlew.bat installDebug
adb shell am start -n dev.deko.panel/.MainActivity
```

`installDebug` compila el APK y lo instala por cable. Si solo quieres compilarlo, usa
`.\gradlew.bat assembleDebug`; el APK queda en `android/app/build/outputs/apk/debug/app-debug.apk`.
