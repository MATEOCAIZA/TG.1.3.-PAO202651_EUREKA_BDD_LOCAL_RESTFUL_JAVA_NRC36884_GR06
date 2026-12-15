# Mashup EurekaBank (REST · Java)

Conversión de saldos (Frankfurter), pagos con QR y agencias con mapa y rutas (Leaflet, OpenStreetMap, OSRM).

## Servidor
Payara 5. API nueva en `/WS_EurekaBank/webresources/mashup`: agencias, qr, pagos, pagos/{cuenta}, pagos/{referencia}/reverso, comercios, moneda/{cuenta}.

## Base de datos
Con la base `eurekabank` ya creada (`Crea_BD.sql` y `Carga_Datos.sql`), ejecute `02_Mashup.sql` de la carpeta BDD.
Para usar otra base (por ejemplo RDS): `%USERPROFILE%\.eurekabank\eurekabank-mysql.properties` con `url`, `user` y `password`.

## Clientes
Las opciones nuevas están en los clientes **web, consola y escritorio**. Cada pantalla indica `REST · Java`.
Las aplicaciones **móviles todavía no** tienen el mashup.

QR de prueba: `EUREKABANK|PAY|a3f15d8e-9a21-4e72-8d51-3c7f6b2a91d0`
