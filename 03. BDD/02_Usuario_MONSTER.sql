-- ============================================================
--  EurekaBank (Java / MySQL-MariaDB) - usuario MONSTER / MONSTER69 + datos de prueba
--  Para la base creada con Crea_BD.sql + Carga_Datos.sql.
--  El servidor Java valida: vch_emplusuario = ? AND vch_emplclave = SHA1(?)
--  Se puede ejecutar varias veces: reinicia las cuentas de MONSTER a estos valores.
--
--  Cuentas (cliente 00021 MONSTER, sucursal 001 Sipan, creadas por el empleado 0015 MONSTER):
--    00100003  Dólares  saldo 6000.00  (apertura, depósitos, retiros, transferencias enviadas y recibidas)
--    00100004  Dólares  saldo 2200.00  (la otra punta de las transferencias)
--    00100005  Dólares  saldo 1659.90  (apertura, depósito, retiro, interés)
--  Clave de las cuentas: 123456
-- ============================================================
USE eurekabank;
SET NAMES utf8;

-- Empleado y usuario
INSERT INTO Empleado VALUES ('0015', 'Monster', 'Monster', 'MONSTER', 'Sangolqui', 'ESPE')
    ON DUPLICATE KEY UPDATE vch_emplnombre = 'MONSTER';

INSERT INTO Usuario VALUES ('0015', 'MONSTER', SHA('MONSTER69'), 'ACTIVO')
    ON DUPLICATE KEY UPDATE vch_emplusuario = 'MONSTER', vch_emplclave = SHA('MONSTER69'), vch_emplestado = 'ACTIVO';

-- Permisos en todos los módulos y asignación a la sucursal Sipan
INSERT INTO Permiso VALUES ('0015', 1, 'ACTIVO'), ('0015', 2, 'ACTIVO'), ('0015', 3, 'ACTIVO'),
                           ('0015', 4, 'ACTIVO'), ('0015', 5, 'ACTIVO'), ('0015', 6, 'ACTIVO')
    ON DUPLICATE KEY UPDATE vch_permestado = 'ACTIVO';

INSERT INTO Asignado VALUES ('000012', '001', '0015', '20261001', NULL)
    ON DUPLICATE KEY UPDATE chr_sucucodigo = '001', chr_emplcodigo = '0015', dtt_asigfechabaja = NULL;

-- Cliente MONSTER
INSERT INTO Cliente VALUES ('00021', 'MONSTER', 'MONSTER', 'SULLEY', '17000069', 'SANGOLQUI', 'ESPE', '099-000-0069', 'monster@espe.edu.ec')
    ON DUPLICATE KEY UPDATE vch_clienombre = 'SULLEY';

-- Cuentas (se borran y se vuelven a crear para dejar saldos y movimientos consistentes)
DELETE FROM Movimiento WHERE chr_cuencodigo IN ('00100003', '00100004', '00100005');
DELETE FROM Cuenta     WHERE chr_cuencodigo IN ('00100003', '00100004', '00100005');

INSERT INTO Cuenta VALUES ('00100003', '02', '001', '0015', '00021', 6000.00, '20261001', 'ACTIVO', 7, '123456');
INSERT INTO Cuenta VALUES ('00100004', '02', '001', '0015', '00021', 2200.00, '20261001', 'ACTIVO', 4, '123456');
INSERT INTO Cuenta VALUES ('00100005', '02', '001', '0015', '00021', 1659.90, '20261003', 'ACTIVO', 4, '123456');

-- Movimientos. Tipos: 001 apertura, 003 depósito, 004 retiro, 005 interés,
-- 008 transferencia (INGRESO), 009 transferencia (SALIDA). chr_cuenreferencia = la otra cuenta.
--                              cuenta     n   fecha       empl    tipo   importe  referencia     saldo tras el mov.
INSERT INTO Movimiento VALUES ('00100003', 1, '20261001', '0015', '001', 5000.00, NULL);        -- 5000.00
INSERT INTO Movimiento VALUES ('00100003', 2, '20261005', '0015', '003', 2500.00, NULL);        -- 7500.00
INSERT INTO Movimiento VALUES ('00100003', 3, '20261008', '0015', '004', 1200.00, NULL);        -- 6300.00
INSERT INTO Movimiento VALUES ('00100003', 4, '20261012', '0015', '009', 1000.00, '00100004');  -- 5300.00
INSERT INTO Movimiento VALUES ('00100003', 5, '20261020', '0015', '003',  800.00, NULL);        -- 6100.00
INSERT INTO Movimiento VALUES ('00100003', 6, '20261025', '0015', '008',  300.00, '00100004');  -- 6400.00
INSERT INTO Movimiento VALUES ('00100003', 7, '20261102', '0015', '004',  400.00, NULL);        -- 6000.00

INSERT INTO Movimiento VALUES ('00100004', 1, '20261001', '0015', '001', 1000.00, NULL);        -- 1000.00
INSERT INTO Movimiento VALUES ('00100004', 2, '20261012', '0015', '008', 1000.00, '00100003');  -- 2000.00
INSERT INTO Movimiento VALUES ('00100004', 3, '20261018', '0015', '003',  500.00, NULL);        -- 2500.00
INSERT INTO Movimiento VALUES ('00100004', 4, '20261025', '0015', '009',  300.00, '00100003');  -- 2200.00

INSERT INTO Movimiento VALUES ('00100005', 1, '20261003', '0015', '001', 1500.00, NULL);        -- 1500.00
INSERT INTO Movimiento VALUES ('00100005', 2, '20261015', '0015', '003',  250.00, NULL);        -- 1750.00
INSERT INTO Movimiento VALUES ('00100005', 3, '20261022', '0015', '004',  100.00, NULL);        -- 1650.00
INSERT INTO Movimiento VALUES ('00100005', 4, '20261030', '0015', '005',    9.90, NULL);        -- 1659.90

-- Contadores, para que lo próximo que se cree no choque con estos códigos
UPDATE Sucursal SET int_sucucontcuenta = GREATEST(int_sucucontcuenta, 5) WHERE chr_sucucodigo = '001';
UPDATE Contador SET int_contitem = GREATEST(int_contitem, 15) WHERE vch_conttabla = 'Empleado';
UPDATE Contador SET int_contitem = GREATEST(int_contitem, 21) WHERE vch_conttabla = 'Cliente';
UPDATE Contador SET int_contitem = GREATEST(int_contitem, 12) WHERE vch_conttabla = 'Asignado';

-- Comprobaciones
SELECT COUNT(*) AS login_monster_ok FROM Usuario WHERE vch_emplusuario = 'MONSTER' AND vch_emplclave = SHA('MONSTER69');

-- El saldo de cada cuenta debe ser igual a la suma de sus movimientos (diferencia 0.00)
SELECT c.chr_cuencodigo, c.dec_cuensaldo, c.int_cuencontmov,
       SUM(CASE t.vch_tipoaccion WHEN 'INGRESO' THEN m.dec_moviimporte ELSE -m.dec_moviimporte END) AS suma_movimientos,
       COUNT(*) AS num_movimientos
FROM Cuenta c
JOIN Movimiento m     ON m.chr_cuencodigo = c.chr_cuencodigo
JOIN TipoMovimiento t ON t.chr_tipocodigo = m.chr_tipocodigo
WHERE c.chr_cuencodigo IN ('00100003', '00100004', '00100005')
GROUP BY c.chr_cuencodigo, c.dec_cuensaldo, c.int_cuencontmov;
