package ec.edu.monster.db;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/**
 * Conexión a MySQL. Si existe %USERPROFILE%\.eurekabank\eurekabank-mysql.properties (url, user, password)
 * se usa esa base (AWS RDS, la escribe aws/cargar-version.ps1); si no, la base local de siempre.
 * La clave de RDS nunca va en el código ni en el WAR.
 */
public class AccesoDB {

    private static final String ARCHIVO = "eurekabank-mysql.properties";

    private static final String URL_LOCAL =
            "jdbc:mysql://localhost:3306/eurekabank"
            + "?useSSL=false"
            + "&allowPublicKeyRetrieval=true"
            + "&serverTimezone=UTC";

    private static final String USER_LOCAL = "root";

    private static final String PASS_LOCAL = "hola123";

    public AccesoDB() {
    }

    private static Properties configuracion() {
        Properties p = new Properties();
        File f = new File(System.getProperty("user.home"), ".eurekabank" + File.separator + ARCHIVO);
        if (f.isFile()) {
            try (InputStream in = new FileInputStream(f)) {
                p.load(in);
            } catch (Exception e) {
                throw new IllegalStateException("No se pudo leer " + f, e);
            }
        } else {
            p.setProperty("url", URL_LOCAL);
            p.setProperty("user", USER_LOCAL);
            p.setProperty("password", PASS_LOCAL);
        }
        return p;
    }

    public static Connection getConnection() throws SQLException {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new SQLException("ERROR, no se encuentra el driver");
        }
        Properties p = configuracion();
        return DriverManager.getConnection(p.getProperty("url"), p.getProperty("user"), p.getProperty("password"));
    }
}
