-- Ampliación del taller sobre la base EurekaBank existente. Se puede ejecutar varias veces.
-- Se ejecuta dentro de la base eurekabank (el script de instalación la selecciona).

-- Acceso web de clientes (contraseñas con BCrypt). Los empleados siguen entrando con la tabla Usuario.
CREATE TABLE IF NOT EXISTS acceso_cliente (
    usuario          VARCHAR(30) PRIMARY KEY,
    clave_hash       VARCHAR(60) NOT NULL,
    chr_cliecodigo   CHAR(5) NOT NULL UNIQUE,
    activo           BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT fk_acceso_cliente FOREIGN KEY (chr_cliecodigo) REFERENCES Cliente (chr_cliecodigo)
) ENGINE = INNODB;

CREATE TABLE IF NOT EXISTS establecimientos (
    id_establecimiento    BIGINT AUTO_INCREMENT PRIMARY KEY,
    nombre                VARCHAR(120) NOT NULL,
    ruc                   VARCHAR(20) NOT NULL UNIQUE,
    direccion             VARCHAR(200),
    telefono              VARCHAR(20),
    correo                VARCHAR(120),
    id_cuenta_receptora   CHAR(8) NOT NULL,
    estado                VARCHAR(20) NOT NULL DEFAULT 'ACTIVO',
    fecha_registro        TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_establecimiento_cuenta FOREIGN KEY (id_cuenta_receptora) REFERENCES Cuenta (chr_cuencodigo),
    CONSTRAINT uq_cuenta_comercio UNIQUE (id_cuenta_receptora)
) ENGINE = INNODB;

CREATE TABLE IF NOT EXISTS codigos_qr (
    id_qr               BIGINT AUTO_INCREMENT PRIMARY KEY,
    id_establecimiento  BIGINT NOT NULL,
    token               CHAR(36) NOT NULL UNIQUE,
    estado              VARCHAR(20) NOT NULL DEFAULT 'ACTIVO',
    fecha_creacion      TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    fecha_expiracion    DATETIME NULL,
    CONSTRAINT fk_qr_establecimiento FOREIGN KEY (id_establecimiento) REFERENCES establecimientos (id_establecimiento)
) ENGINE = INNODB;

CREATE TABLE IF NOT EXISTS pagos (
    id_pago             BIGINT AUTO_INCREMENT PRIMARY KEY,
    referencia          VARCHAR(50) NOT NULL UNIQUE,
    id_cliente          CHAR(5) NOT NULL,
    id_cuenta_origen    CHAR(8) NOT NULL,
    id_establecimiento  BIGINT NOT NULL,
    id_qr               BIGINT NOT NULL,
    importe             DECIMAL(12,2) NOT NULL,
    moneda              CHAR(3) NOT NULL DEFAULT 'USD',
    estado              VARCHAR(20) NOT NULL DEFAULT 'PENDIENTE',
    clave_idempotencia  VARCHAR(64) NOT NULL UNIQUE,
    fecha_pago          TIMESTAMP NULL,
    fecha_creacion      TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_pago_cliente FOREIGN KEY (id_cliente) REFERENCES Cliente (chr_cliecodigo),
    CONSTRAINT fk_pago_cuenta FOREIGN KEY (id_cuenta_origen) REFERENCES Cuenta (chr_cuencodigo),
    CONSTRAINT fk_pago_establecimiento FOREIGN KEY (id_establecimiento) REFERENCES establecimientos (id_establecimiento),
    CONSTRAINT fk_pago_qr FOREIGN KEY (id_qr) REFERENCES codigos_qr (id_qr),
    CONSTRAINT chk_pago_importe CHECK (importe > 0)
) ENGINE = INNODB;

-- Pagos hechos desde una cuenta que no está en dólares: cuánto se descontó y con qué tasa (para el reverso)
CREATE TABLE IF NOT EXISTS conversiones_pago (
    id_pago         BIGINT PRIMARY KEY,
    importe_origen  DECIMAL(12,2) NOT NULL,
    moneda_origen   CHAR(3) NOT NULL,
    tasa            DECIMAL(18,8) NOT NULL,
    CONSTRAINT fk_conversion_pago FOREIGN KEY (id_pago) REFERENCES pagos (id_pago)
) ENGINE = INNODB;

CREATE TABLE IF NOT EXISTS auditoria (
    id_auditoria  BIGINT AUTO_INCREMENT PRIMARY KEY,
    usuario       VARCHAR(30) NOT NULL,
    accion        VARCHAR(40) NOT NULL,
    detalle       VARCHAR(255),
    fecha         TIMESTAMP DEFAULT CURRENT_TIMESTAMP
) ENGINE = INNODB;

CREATE TABLE IF NOT EXISTS agencias (
    id_agencia      BIGINT AUTO_INCREMENT PRIMARY KEY,
    codigo          VARCHAR(15) NOT NULL UNIQUE,
    nombre          VARCHAR(100) NOT NULL,
    direccion       VARCHAR(200) NOT NULL,
    ciudad          VARCHAR(80) NOT NULL,
    provincia       VARCHAR(80) NOT NULL,
    telefono        VARCHAR(20),
    correo          VARCHAR(120),
    latitud         DECIMAL(10,7) NOT NULL,
    longitud        DECIMAL(10,7) NOT NULL,
    horario         VARCHAR(150),
    servicios       VARCHAR(500),
    estado          ENUM('ACTIVA','INACTIVA') NOT NULL DEFAULT 'ACTIVA',
    fecha_registro  TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_agencia_estado (estado)
) ENGINE = INNODB;

-- Tipos de movimiento del módulo QR (los clientes actuales los muestran sin cambios)
INSERT IGNORE INTO TipoMovimiento VALUES
('011', 'Pago QR', 'SALIDA', 'ACTIVO'),
('012', 'Pago QR recibido', 'INGRESO', 'ACTIVO'),
('013', 'Reverso Pago QR', 'SALIDA', 'ACTIVO'),
('014', 'Reverso Pago QR', 'INGRESO', 'ACTIVO');
UPDATE Contador SET int_contitem = 14 WHERE vch_conttabla = 'TipoMovimiento' AND int_contitem < 14;

-- Establecimiento de prueba: titular comercial, cuenta en dólares, comercio y su QR
INSERT IGNORE INTO Cliente VALUES
('00022', 'LOS ANDES', 'SA', 'SUPERMERCADO', '17999999', 'QUITO', 'Av. Principal y Calle Central', '022345678', 'pagos@losandes.example');
UPDATE Contador SET int_contitem = 22 WHERE vch_conttabla = 'Cliente' AND int_contitem < 22;
INSERT IGNORE INTO Cuenta VALUES ('99000001', '02', '001', '0015', '00022', 0.00, CURDATE(), 'ACTIVO', 0, '123456');
INSERT IGNORE INTO establecimientos (id_establecimiento, nombre, ruc, direccion, telefono, correo, id_cuenta_receptora)
VALUES (1, 'Supermercado Los Andes', '1799999999001', 'Av. Principal y Calle Central', '022345678', 'pagos@losandes.example', '99000001');
INSERT IGNORE INTO codigos_qr (id_qr, id_establecimiento, token) VALUES (1, 1, 'a3f15d8e-9a21-4e72-8d51-3c7f6b2a91d0');

-- Accesos de clientes de prueba (clave en README.md)
INSERT IGNORE INTO acceso_cliente (usuario, clave_hash, chr_cliecodigo) VALUES
('sulley', '$2a$10$EfogMYLAJ2S6p4oixWee2u7HVI1AtlVuqz0/oJFiLEywFv.JAH9h2', '00021'),
('cliente05', '$2a$10$EfogMYLAJ2S6p4oixWee2u7HVI1AtlVuqz0/oJFiLEywFv.JAH9h2', '00005');

-- Agencias de ejemplo (datos ilustrativos)
INSERT IGNORE INTO agencias (codigo, nombre, direccion, ciudad, provincia, telefono, correo, latitud, longitud, horario, servicios, estado) VALUES
('AGE001', 'Agencia EurekaBank Centro', 'Centro Histórico de Quito', 'Quito', 'Pichincha', '022345678', 'centro@eurekabank.com', -0.2201640, -78.5123270, 'Lunes a viernes 09:00-17:00', 'Cajeros, depósitos, retiros, créditos', 'ACTIVA'),
('AGE002', 'Agencia EurekaBank Norte', 'Sector norte de Quito', 'Quito', 'Pichincha', '022345679', 'norte@eurekabank.com', -0.1518200, -78.4841200, 'Lunes a viernes 09:00-17:00', 'Cajeros, depósitos, retiros, atención al cliente', 'ACTIVA'),
('AGE003', 'Agencia EurekaBank Valle', 'Valle de Los Chillos', 'Quito', 'Pichincha', '022345680', 'valle@eurekabank.com', -0.2920000, -78.4590000, 'Lunes a viernes 09:00-17:00', 'Cajeros, depósitos, retiros, créditos', 'ACTIVA'),
('AGE004', 'Agencia EurekaBank ESPE', 'Av. General Rumiñahui, campus ESPE', 'Sangolquí', 'Pichincha', '022345681', 'espe@eurekabank.com', -0.3149000, -78.4433000, 'Lunes a viernes 08:30-16:30', 'Cajeros, depósitos, retiros', 'ACTIVA'),
('AGE005', 'Agencia EurekaBank Sur', 'Sector Quitumbe', 'Quito', 'Pichincha', '022345682', 'sur@eurekabank.com', -0.2953000, -78.5556000, 'Lunes a sábado 09:00-17:00', 'Cajeros, depósitos, retiros, créditos', 'ACTIVA'),
('AGE006', 'Agencia EurekaBank Cumbayá', 'Vía Interoceánica, Cumbayá', 'Quito', 'Pichincha', '022345683', 'cumbaya@eurekabank.com', -0.2005000, -78.4363000, 'Lunes a viernes 09:00-17:00', 'Cajeros, atención al cliente', 'ACTIVA'),
('AGE007', 'Agencia EurekaBank Mariscal', 'La Mariscal (cerrada)', 'Quito', 'Pichincha', NULL, NULL, -0.2030000, -78.4900000, NULL, NULL, 'INACTIVA');
