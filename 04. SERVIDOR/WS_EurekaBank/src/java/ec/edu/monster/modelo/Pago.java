package ec.edu.monster.modelo;

import javax.xml.bind.annotation.XmlAccessType;
import javax.xml.bind.annotation.XmlAccessorType;

/** Fila del historial de pagos QR. fecha en formato ISO (aaaa-mm-ddThh:mm:ss). */
@XmlAccessorType(XmlAccessType.FIELD)
public class Pago {
    private String referencia, fecha, cuentaOrigen, comercio, estado;
    private double importe;

    public Pago() {
    }

    public Pago(String referencia, String fecha, String cuentaOrigen, String comercio, double importe, String estado) {
        this.referencia = referencia; this.fecha = fecha; this.cuentaOrigen = cuentaOrigen;
        this.comercio = comercio; this.importe = importe; this.estado = estado;
    }
}
