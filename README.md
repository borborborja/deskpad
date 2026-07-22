# deskpad

Una app Android nativa que convierte la pantalla del teléfono en un controlador para el modo escritorio de Pixel. La entrada se envía al propio Android, no a otro ordenador.

## Qué incluye

- Interfaz Material 3 oscura, diseñada para usarse como periférico.
- En vertical: trackpad arriba y teclado QWERTY abajo.
- En horizontal: selector entre trackpad y teclado.
- Cursor virtual con movimiento de un dedo.
- Toque, doble toque y scroll natural con dos dedos.
- Detección automática del display externo.
- Teclado con mayúsculas, números, símbolos, espacio, borrado y Enter.
- Pantalla guiada para activar el servicio de accesibilidad.
- Modo **Directo · Shizuku**: ratón (`MotionEvent`) y teclado (`KeyEvent`) reales dirigidos al display del escritorio.
- Modo **Compatible**: gestos táctiles y escritura mediante Accesibilidad como alternativa.

## Probar la app

1. Descarga el APK firmado desde la [última release](https://github.com/borborborja/deskpad/releases/latest) e instálalo en un Pixel con Android 11 o posterior.
2. Para el modo directo, instala Shizuku, inícialo mediante depuración inalámbrica y autoriza **deskpad**.
3. Conecta la pantalla externa e inicia el modo escritorio.
4. Mantén seleccionado **Directo · Shizuku** para obtener un ratón y teclado reales.
5. Si Shizuku no está disponible, selecciona **Compatible** y activa **deskpad control remoto** en Accesibilidad.

Para compilar de nuevo:

```bash
JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home \
ANDROID_HOME=$HOME/Library/Android/sdk \
./gradlew assembleDebug
```

## Compilación automática y firma

GitHub Actions ejecuta Lint, las pruebas y una compilación debug en cada push y pull request. Al publicar una etiqueta con formato `v*`, también genera un APK release firmado y lo adjunta automáticamente a una nueva GitHub Release.

La firma de producción se guarda en GitHub Secrets y se reutiliza en todas las versiones. Por tanto, los APK publicados desde `v0.1.1` pueden instalarse como actualización sin desinstalar la versión anterior. La release `v0.1.0` utilizaba otra firma de depuración: para pasar de esa versión a `v0.1.1` será necesario desinstalar una única vez.

## Modos de entrada

Android no permite a una app normal inyectar eventos globales de ratón. El modo **Directo** usa un `UserService` de Shizuku, ejecutado con identidad ADB o root, para enviar movimiento, clic, rueda y teclas al sistema de entrada del propio Pixel. Shizuku debe volver a iniciarse después de reiniciar el teléfono si no se utiliza root/Sui.

El modo **Compatible** convierte los clics y el scroll en gestos táctiles sobre el display externo mediante `AccessibilityService`. No produce *hover* ni necesariamente muestra el puntero del sistema. Su teclado escribe a través del nodo de accesibilidad enfocado y algunas apps protegidas pueden rechazarlo.
