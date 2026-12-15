package ec.edu.monster.mashup;

/** Servicio del mashup para la web REST Java. -Deureka.servidor=IP:8080 para usar otro servidor. */
public final class ServicioWeb {
    private ServicioWeb() {
    }

    public static Mashup.Servicio crear() {
        return new ServicioMashupRest("http://" + System.getProperty("eureka.servidor", "localhost:8080") + "/WS_EurekaBank/webresources");
    }
}
