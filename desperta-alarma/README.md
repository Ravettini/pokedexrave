# Despertá ⏰🧠

Alarma para Android que **no deja de sonar hasta que resolvés un desafío**:

- 🧮 **Cuenta matemática** (fácil: `34 + 27`, media: `7 × 8 + 23`, difícil: `13 × 7 + 9 × 6`)
- 🔢 **Números en orden**: tocá del 1 al 9 / 16 / 25 en una grilla mezclada (si le errás, se vuelve a mezclar)
- 🧠 **Memoria**: mirá una secuencia de casillas que se iluminan y repetila
- 🎲 **Aleatorio**: cualquiera de los tres

Podés elegir dificultad y cuántos desafíos seguidos (1 a 5) por alarma.

## Qué hace para que no te escapes

- Suena con el volumen de alarma **al máximo** y lo vuelve a subir si lo bajás.
- Vibra sin parar.
- Los botones de volumen y "atrás" no hacen nada en la pantalla del desafío.
- Si le errás a la cuenta, te cambia la cuenta (no podés probar números al azar).
- Si te vas a otra app, el desafío vuelve a abrirse (con el permiso "mostrar sobre otras apps").
- Aparece sobre la pantalla de bloqueo y prende la pantalla.
- Si reiniciás el celu, las alarmas se vuelven a programar.

## Instalar el APK

1. Descargá `Desperta.apk` en el celu.
2. Abrilo. Android te va a pedir permitir "instalar apps desconocidas" para el navegador o el
   administrador de archivos: aceptá.
3. Si aparece Play Protect diciendo que es una app desconocida: "Más detalles" → "Instalar de todas formas".
4. Abrí **Despertá** y tocá los avisos amarillos para dar los permisos (notificaciones, pantalla completa,
   mostrar sobre otras apps y batería).
5. Creá una alarma y usá **▶ Probar ahora** para ver cómo funciona.

> **Xiaomi / Redmi / POCO, Huawei, Oppo, Realme, Vivo:** estas marcas matan las apps en segundo plano.
> Andá a Ajustes → Apps → Despertá y activá **Inicio automático** y poné la batería en **Sin restricciones**.

## Compilar

Requiere JDK 17+ y el Android SDK (platform 35).

```bash
echo "sdk.dir=/ruta/al/android-sdk" > local.properties
./gradlew assembleRelease
# APK en app/build/outputs/apk/release/app-release.apk
```

El APK de release está firmado con la clave de debug para que se pueda instalar directo.
