# Manual del mashup EurekaBank · REST · JAVA

Guía para instalar y usar las opciones nuevas del proyecto:

- **Conversión** de un monto entre 7 monedas, sin cuenta, o del saldo de una cuenta (Frankfurter).
- **Pago con QR** a un comercio, con comprobante, historial y reverso.
- **Comercios** con su código QR.
- **Agencias** en el mapa, con tres tipos de ruta (OpenStreetMap, Valhalla y OSRM).

Están en los cuatro clientes: web, consola, escritorio y móvil. Cada pantalla muestra la etiqueta **REST · JAVA** en color
turquesa, para no confundir esta versión con las otras tres. Se necesita internet para las tasas, el mapa y las rutas.

## 1. Base de datos

Necesita MySQL 8 o MariaDB. Ejecute los scripts de `03. BDD` **en este orden**:

| # | Script | Qué hace |
|---|---|---|
| 1 | `Crea_BD.sql` | Crea la base `eurekabank`. **Borra la que ya exista con ese nombre** |
| 2 | `Carga_Datos.sql` | Clientes, cuentas y empleados |
| 3 | `02_Usuario_MONSTER.sql` | El usuario `MONSTER` y sus cuentas. Sin él no se puede entrar ni hay QR |
| 4 | `03_Mashup.sql` | Agencias, comercios, códigos QR y pagos |

Por consola: `mysql -u root -p --default-character-set=utf8mb4 -e "source Crea_BD.sql"`. Repita con cada archivo; en los
pasos 2 a 4 agregue `eurekabank` antes de `-e`.

Al final, `Crea_BD.sql` crea un usuario `eureka` con todos los permisos y abierto a la red. Ningún proyecto lo usa: conviene
borrar esas líneas antes de ejecutarlo.

**Conexión.** El servidor busca `C:\Users\SU_USUARIO\.eurekabank\eurekabank-mysql.properties`. Créelo con sus datos:

```properties
url=jdbc:mysql://localhost:3306/eurekabank?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC
user=root
password=SU_CLAVE
```

Si el archivo no existe, usa `localhost`, `root` y la clave que está en `AccesoDB.java`.

## 2. Servidor

Necesita Payara 5 y NetBeans (Java EE 7/8). Abra `04. SERVIDOR/WS_EurekaBank`, resuelva las librerías si NetBeans las marca en
rojo (conector de MySQL, Gson y org.json) y pulse **Run**.

Compruebe que responde: <http://localhost:8080/WS_EurekaBank/webresources/mashup/agencias>

## 3. Clientes

| Cliente | Cómo abrirlo |
|---|---|
| Web | `04. WEB/REST_EUREKABANK_WEB_GR06` en NetBeans, sobre el mismo Payara 5 → <http://localhost:8080/REST_EUREKABANK_WEB_GR06/> |
| Consola | `04. CLICON/REST_EUREKABANK_JAVA_GR06` en NetBeans. Opciones 6 a 9 |
| Escritorio | `04. CLIESC/WS_REST_EUREKABANK_ESCRITORIO_GR06` en NetBeans. Menú **Mashup** arriba. El lector QR (ZXing) ya viene en `lib/` |
| Móvil | Vea la sección 4 |

Si NetBeans marca en rojo `json-20230227.jar`, apúntelo a su copia: la ruta guardada es de otro equipo.

**Para entrar:** usuario `MONSTER`, clave `MONSTER69`.

**Si el servidor está en otra computadora,** cambie la dirección en cada cliente:

| Cliente | Dónde |
|---|---|
| Web | Opción de JVM en Payara: `-Deureka.servidor=IP:8080` |
| Consola | `-Deureka.url=http://IP:8080/WS_EurekaBank/webresources/coreBancario` |
| Escritorio | `-Dservidor=IP:8080` |
| Móvil | Se escribe en la pantalla de inicio |

## 4. Aplicación móvil (Android)

Abra la carpeta del proyecto de `04. CLIMOV` en Android Studio y pulse **Run**, o por consola desde esa carpeta, con JDK 17:

```
gradlew.bat assembleDebug
adb install -r app\build\outputs\apk\debug\NOMBRE.apk
```

Si falta el SDK, cree `local.properties` con `sdk.dir=C\:/Users/SU_USUARIO/AppData/Local/Android/Sdk`.

Al entrar, escriba el servidor en **SERVIDOR (IP:PUERTO)**. Según cómo conecte el celular:

| Conexión | Qué escribir |
|---|---|
| Cable USB | `localhost:8080`, después de ejecutar `adb reverse tcp:8080 tcp:8080` en la computadora |
| Misma red Wi-Fi | `IP-DE-LA-COMPUTADORA:8080` (véala con `ipconfig`). El firewall de Windows debe permitir ese puerto |
| Emulador | `10.0.2.2:8080` |

Ya dentro, pulse **CONVERSIÓN · PAGO QR · AGENCIAS**. La app pide permiso de cámara para leer el QR y de ubicación para la ruta.

## 5. Cómo se usa

**Datos de prueba**
- Cuenta para pagar: `00100002`
- Cuenta en soles, para ver que el pago se rechaza: `00100001`
- Comercio: Supermercado Los Andes, cuenta `99000001`
- QR: `EUREKABANK|PAY|a3f15d8e-9a21-4e72-8d51-3c7f6b2a91d0`

**Pagar con QR**
1. En *Pagar QR*, lea el código: con la cámara en web y móvil, desde una imagen en web y escritorio, o pegando el texto.
   El QR se ve en *Comercios*.
2. Consulte el comercio y compruebe el nombre.
3. Escriba la cuenta y el importe. Vale `10,50` o `10.50`; el máximo es 10 000 USD.
4. Confirme. Aparece el comprobante y queda un movimiento en las dos cuentas.

Si se corta la conexión, use **Reintentar**: el servidor reconoce la operación y no cobra dos veces.

**Cuentas en soles:** se puede pagar con QR (el comercio cobra en dólares y se descuenta lo equivalente en soles) y transferir
entre soles y dólares. El servidor convierte con la tasa del día de Frankfurter. Necesita la tabla `conversiones_pago`: ejecute otra
vez `03. BDD/03_Mashup.sql` en su base.

**Reversar un pago:** en *Historial*, busque la cuenta, elija el pago y autorice con usuario y clave de empleado. Solo se puede
una vez, y el comercio debe tener saldo.

**Ver una ruta:** en *Agencias*, elija una y después el tipo de ruta:

| Tipo | Qué es |
|---|---|
| Más rápida | La de menor tiempo |
| Normal | La que recomienda el servicio de mapas |
| Más corta | La de menos kilómetros, aunque tarde más |

En trayectos cortos dos tipos pueden coincidir. En consola y escritorio se escribe la ubicación (por ejemplo `-0,3149` y
`-78,4453`, en la ESPE); en web y móvil se usa el GPS. Los tiempos son estimados.

## 6. Problemas frecuentes

| Qué pasa | Qué hacer |
|---|---|
| "Failed to connect" o "timeout" | El servidor está apagado, la IP no es correcta o el firewall bloquea el puerto 8080 |
| No acepta `MONSTER` | Falta ejecutar `02_Usuario_MONSTER.sql` |
| No hay agencias o el QR no existe | Falta ejecutar `03_Mashup.sql`, después de `02_Usuario_MONSTER.sql` |
| La cámara o el GPS no funcionan en la web | El navegador solo los permite en `localhost` o con HTTPS. Suba una imagen o pegue el texto |
| Solo aparece la ruta "Más rápida" | El servicio de rutas gratuito no respondió. Elija la agencia otra vez |
| Las tasas no cargan | Frankfurter no respondió. El resto sigue funcionando |

## 7. Para quien toque el código

Base `/WS_EurekaBank/webresources/mashup`: `GET agencias`, `GET qr?contenido=`, `POST pagos`, `GET pagos/{cuenta}`, `POST pagos/{referencia}/reverso`, `GET` y `POST comercios`, `GET moneda/{cuenta}`.

- Las reglas del pago están en `MashupService.java`: bloquea las dos cuentas, valida el saldo y guarda todo en una sola transacción.
- Los archivos de las carpetas `mashup` son iguales en las otras versiones. Si cambia uno, cámbielo también en los demás repositorios.
- **Es un proyecto académico:** los servicios no piden autenticación, salvo para el reverso. No los deje abiertos en una red pública.
- La imagen de la cabecera es de Pixar y se usa solo con fines académicos.
