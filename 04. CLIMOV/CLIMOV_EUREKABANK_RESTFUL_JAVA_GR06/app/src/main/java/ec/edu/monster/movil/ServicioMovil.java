package ec.edu.monster.movil;

import ec.edu.monster.mashup.Mashup;
import ec.edu.monster.mashup.ServicioMashupRest;

/** Servicio del mashup para el móvil REST Java: el mismo servidor que se escribió al iniciar sesión. */
final class ServicioMovil {
    private ServicioMovil() { }

    static Mashup.Servicio crear() {
        return new ServicioMashupRest("http://" + Servicio.host + "/WS_EurekaBank/webresources");
    }
}
