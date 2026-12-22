package dev.carlosmoran.delifast.print.config;

import java.util.ArrayList;
import java.util.List;

/**
 * Configuración local del agente, guardada en {@code ~/.delifast-print/config.json}.
 *
 * <p>Solo guarda lo imprescindible para funcionar sin la web: a qué API conectarse, el token del
 * agente y las impresoras de red que se han encontrado. El tipo de ticket, las categorías, el ancho y
 * las copias de cada impresora se configuran en el panel de DeliFast y llegan desde el backend.
 */
public class Configuracion {

    public static final String API_PRODUCCION = "https://api.delifast.es";
    public static final String PANEL_PRODUCCION = "https://app.delifast.es";

    /** URL base de la API (sin barra final). */
    public String apiUrl = API_PRODUCCION;

    /** URL base del panel web, para el botón "Abrir el panel de DeliFast". */
    public String panelUrl = PANEL_PRODUCCION;

    /** Token del agente ({@code dfp_...}); {@code null} si el ordenador no está vinculado. */
    public String token;

    public Long agenteId;

    public Long negocioId;

    public String negocioNombre;

    /** Impresoras de red (puerto 9100) encontradas o añadidas a mano, en formato {@code host:puerto}. */
    public List<String> impresorasRed = new ArrayList<>();

    /** Busca impresoras de red en la subred local al arrancar. */
    public boolean buscarImpresorasRed = true;

    /**
     * Añade una impresora virtual que guarda los tickets en {@code ~/.delifast-print/tickets}. Sirve
     * para probar sin impresora térmica.
     */
    public boolean impresoraArchivo = false;

    /** Ya se activó (o se quitó a mano) el inicio con el ordenador: no se vuelve a activar solo. */
    public boolean inicioAutomaticoDecidido = false;

    /** Comprueba si hay una versión nueva al arrancar. */
    public boolean comprobarActualizaciones = true;

    public boolean estaVinculado() {
        return token != null && !token.isBlank();
    }

    public void desvincular() {
        token = null;
        agenteId = null;
        negocioId = null;
        negocioNombre = null;
    }
}
