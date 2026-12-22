package dev.carlosmoran.delifast.print.api;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Cuerpos JSON de los endpoints {@code /agente} (ver {@code diseno-impresion.md} y el contrato OpenAPI).
 * Los campos que el backend no envía se quedan a {@code null}; los desconocidos se ignoran.
 */
public final class Modelos {

    private Modelos() {
    }

    public enum SistemaOperativo { WINDOWS, LINUX }

    public enum Conexion { SISTEMA, RED }

    public enum TipoTicket { COMPLETO, COCINA }

    public enum Motivo { ACEPTACION, CREACION, REIMPRESION, PRUEBA }

    public enum EstadoResultado { IMPRESO, ERROR }

    // --- Vinculación ---

    public record SolicitudVinculacion(String nombreEquipo, SistemaOperativo sistemaOperativo, String version) {
    }

    /**
     * Respuesta de {@code POST /agente/vinculacion}. {@code codigo} se enseña en pantalla;
     * {@code claveDispositivo} es secreta y solo sirve para recoger el token (RFC 8628).
     */
    public record Vinculacion(String codigo, String claveDispositivo, OffsetDateTime expiraEn, Integer intervaloSegundos,
                              String urlVinculacion) {
    }

    public record SolicitudToken(String claveDispositivo) {
    }

    public record NegocioRef(Long id, String nombre) {
    }

    /** Respuesta de {@code POST /agente/vinculacion/token}: {@code PENDIENTE} o {@code CONFIRMADA}. */
    public record EstadoVinculacion(String estado, Long agenteId, String nombre, String token, NegocioRef negocio) {
        public boolean confirmada() {
            return "CONFIRMADA".equals(estado);
        }
    }

    public record ActualizacionAgente(String ultimaVersion, boolean actualizar, String url) {
    }

    // --- Impresoras ---

    public record ImpresoraDetectada(String clave, Conexion conexion, String nombreSistema, String host, Integer puerto) {
    }

    public record InformeImpresoras(String version, List<ImpresoraDetectada> impresoras) {
    }

    /** Lo que el panel ha configurado para una impresora de este ordenador ({@code ImpresoraAgente}). */
    public record ImpresoraConfigurada(Long id, String clave, String nombre, boolean configurada, TipoTicket tipoTicket,
                                       Integer anchoPapel, Integer copias, boolean activa) {
    }

    public record ListaImpresoras(List<ImpresoraConfigurada> impresoras) {
    }

    // --- Trabajos ---

    public record NegocioTicket(String nombre, String direccion, String telefono) {
    }

    /**
     * {@code entregaEstimada} = hora aproximada de entrega (aceptación + tiempo estimado). Es opcional: si el
     * backend no la manda, el ticket la calcula con la hora del trabajo cuando es de aceptación o de creación.
     */
    public record PedidoTicket(Long id, Integer numero, String codigo, OffsetDateTime fecha, String origen,
                               Integer tiempoEstimadoMin, OffsetDateTime entregaEstimada) {

        public PedidoTicket(Long id, Integer numero, String codigo, OffsetDateTime fecha, String origen,
                            Integer tiempoEstimadoMin) {
            this(id, numero, codigo, fecha, origen, tiempoEstimadoMin, null);
        }
    }

    public record ClienteTicket(String nombre, String telefono, String direccion) {
    }

    /**
     * {@code modificaciones}: ingredientes quitados (SIN) y extras (EXTRA) de la línea. Los tickets de antes de
     * contrato v0.19.0 no lo traen: se toma como lista vacía. Se quitan los tipos desconocidos y se ordenan
     * (opciones, SIN, extras).
     */
    public record LineaTicket(int cantidad, String producto, String categoria, BigDecimal precioUnitario,
                              BigDecimal importe, List<ModificacionLinea> modificaciones) {

        public LineaTicket {
            modificaciones = modificaciones == null ? List.of()
                    : modificaciones.stream()
                            .filter(m -> m != null && m.orden() >= 0 && m.nombre() != null && !m.nombre().isBlank())
                            .sorted(java.util.Comparator.comparingInt(ModificacionLinea::orden))
                            .toList();
        }

        public LineaTicket(int cantidad, String producto, String categoria, BigDecimal precioUnitario,
                           BigDecimal importe) {
            this(cantidad, producto, categoria, precioUnitario, importe, List.of());
        }
    }

    /**
     * Cambio de una línea: {@code tipo} OPCION (opción elegida de un grupo, p. ej. grupo "Carne", nombre
     * "Pollo"), SIN (ingrediente quitado) o EXTRA (añadido). Va como texto para no fallar si el backend añade
     * tipos nuevos: los que no se conocen no se imprimen. {@code precio} es null en los SIN, en las opciones
     * sin suplemento y en los tickets de cocina.
     */
    public record ModificacionLinea(String tipo, String grupo, String nombre, BigDecimal precio) {

        public ModificacionLinea(String tipo, String nombre, BigDecimal precio) {
            this(tipo, null, nombre, precio);
        }

        public boolean esOpcion() {
            return "OPCION".equalsIgnoreCase(tipo);
        }

        public boolean esSin() {
            return "SIN".equalsIgnoreCase(tipo);
        }

        public boolean esExtra() {
            return "EXTRA".equalsIgnoreCase(tipo);
        }

        /** Orden de impresión: opciones, luego SIN, luego extras; -1 si el tipo no se conoce. */
        public int orden() {
            return esOpcion() ? 0 : esSin() ? 1 : esExtra() ? 2 : -1;
        }
    }

    /** Foto del pedido. En COCINA van a null cliente, importes y pago; en PRUEBA {@code pedido.numero} es 0. */
    public record Ticket(NegocioTicket negocio, PedidoTicket pedido, ClienteTicket cliente, List<LineaTicket> lineas,
                         String nota, BigDecimal subtotal, BigDecimal gastosEnvio, BigDecimal total, String metodoPago) {
    }

    public record TrabajoImpresion(long id, Long impresoraId, TipoTicket tipoTicket, Motivo motivo, Integer anchoPapel,
                                   Integer copias, OffsetDateTime creadoEn, Ticket ticket) {
    }

    public record ListaTrabajos(List<TrabajoImpresion> trabajos) {
    }

    public record ResultadoTrabajo(EstadoResultado estado, String error) {
        public static ResultadoTrabajo impreso() {
            return new ResultadoTrabajo(EstadoResultado.IMPRESO, null);
        }

        /** El contrato admite como mucho 300 caracteres. */
        public static ResultadoTrabajo error(String mensaje) {
            String texto = mensaje == null || mensaje.isBlank() ? "Error al imprimir" : mensaje.strip();
            return new ResultadoTrabajo(EstadoResultado.ERROR, texto.length() > 300 ? texto.substring(0, 300) : texto);
        }
    }
}
