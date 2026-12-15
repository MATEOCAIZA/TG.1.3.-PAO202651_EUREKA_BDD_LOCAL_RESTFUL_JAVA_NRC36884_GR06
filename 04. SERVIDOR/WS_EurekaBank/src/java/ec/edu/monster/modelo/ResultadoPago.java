package ec.edu.monster.modelo;

import javax.xml.bind.annotation.XmlAccessType;
import javax.xml.bind.annotation.XmlAccessorType;

/** Resultado de pagar o reversar: saldo es el de la cuenta de origen después de la operación. */
@XmlAccessorType(XmlAccessType.FIELD)
public class ResultadoPago {
    private boolean exito;
    private String mensaje = "";
    private String referencia = "";
    private double saldo;

    public ResultadoPago() {
    }

    public ResultadoPago(boolean exito, String mensaje, String referencia, double saldo) {
        this.exito = exito; this.mensaje = mensaje; this.referencia = referencia; this.saldo = saldo;
    }

    public static ResultadoPago error(String mensaje) {
        return new ResultadoPago(false, mensaje, "", 0);
    }

    public boolean isExito() { return exito; }
}
