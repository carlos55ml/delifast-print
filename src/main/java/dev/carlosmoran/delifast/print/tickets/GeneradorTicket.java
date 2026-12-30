package dev.carlosmoran.delifast.print.tickets;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import dev.carlosmoran.delifast.print.api.Modelos.ClienteTicket;
import dev.carlosmoran.delifast.print.api.Modelos.LineaTicket;
import dev.carlosmoran.delifast.print.api.Modelos.ModificacionLinea;
import dev.carlosmoran.delifast.print.api.Modelos.Motivo;
import dev.carlosmoran.delifast.print.api.Modelos.NegocioTicket;
import dev.carlosmoran.delifast.print.api.Modelos.PedidoTicket;
import dev.carlosmoran.delifast.print.api.Modelos.Ticket;
import dev.carlosmoran.delifast.print.api.Modelos.TipoTicket;
import dev.carlosmoran.delifast.print.api.Modelos.TrabajoImpresion;

/**
 * Plantillas de los dos tickets:
 * <ul>
 *   <li><b>COMPLETO</b>: negocio, pedido, cliente y dirección, líneas con precios, nota, total y pago.</li>
 *   <li><b>Parcial</b> (COCINA en la API): número y hora en grande, solo las líneas que le tocan (las filtra el backend por
 *   categoría), sin precios, y la nota bien visible.</li>
 * </ul>
 */
public class GeneradorTicket {

    private static final Locale ES = Locale.of("es", "ES");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", ES);
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm", ES);

    /** Espacios delante de los ingredientes quitados y extras, bajo su producto. */
    private static final int SANGRIA = 2;

    private final ZoneId zona;

    public GeneradorTicket() {
        this(ZoneId.of("Europe/Madrid"));
    }

    public GeneradorTicket(ZoneId zona) {
        this.zona = zona;
    }

    /** Bytes ESC/POS listos para enviar a la impresora, con todas las copias. */
    public byte[] escPos(TrabajoImpresion trabajo) {
        SalidaEscPos salida = new SalidaEscPos(anchoPapel(trabajo));
        int copias = Math.max(1, trabajo.copias() == null ? 1 : trabajo.copias());
        for (int i = 0; i < copias; i++) {
            escribir(trabajo, salida);
        }
        return salida.bytes();
    }

    /** Mismo ticket en texto plano (una copia), para la vista previa y la impresora de archivo. */
    public String texto(TrabajoImpresion trabajo) {
        SalidaTexto salida = new SalidaTexto(anchoPapel(trabajo));
        escribir(trabajo, salida);
        return salida.toString();
    }

    public void escribir(TrabajoImpresion trabajo, Salida salida) {
        if (trabajo.tipoTicket() == TipoTicket.COCINA) {
            cocina(trabajo, salida);
        } else {
            completo(trabajo, salida);
        }
        salida.corte();
    }

    private static int anchoPapel(TrabajoImpresion trabajo) {
        return trabajo.anchoPapel() == null ? 80 : trabajo.anchoPapel();
    }

    // --- Ticket completo ---

    private void completo(TrabajoImpresion trabajo, Salida s) {
        Ticket t = trabajo.ticket();
        cabeceraMotivo(trabajo.motivo(), s);

        NegocioTicket negocio = t.negocio();
        if (negocio != null) {
            s.centrado(negocio.nombre(), Estilo.GRANDE);
            if (tiene(negocio.direccion())) {
                s.centrado(negocio.direccion(), Estilo.NORMAL);
            }
            if (tiene(negocio.telefono())) {
                s.centrado("Tel. " + negocio.telefono(), Estilo.NORMAL);
            }
        }
        s.separadorDoble();

        PedidoTicket pedido = t.pedido();
        String entrega = horaEntrega(trabajo);
        s.columnas("PEDIDO " + numero(pedido), entrega, Estilo.GRANDE);
        if (pedido != null && tiene(pedido.codigo())) {
            s.texto(pedido.codigo());
        }
        s.columnas(pedido != null && pedido.fecha() != null ? FECHA.format(pedido.fecha().atZoneSameInstant(zona)) : "",
                origen(pedido), Estilo.NORMAL);
        if (!entrega.isEmpty()) {
            s.texto(textoEntrega(entrega, pedido), Estilo.NEGRITA);
        } else if (pedido != null && pedido.tiempoEstimadoMin() != null) {
            s.texto("Tiempo estimado: " + pedido.tiempoEstimadoMin() + " min");
        }
        s.separador();

        ClienteTicket cliente = t.cliente();
        if (cliente != null && (tiene(cliente.nombre()) || tiene(cliente.direccion()))) {
            s.texto("CLIENTE", Estilo.NEGRITA);
            if (tiene(cliente.nombre())) {
                s.texto(cliente.nombre());
            }
            if (tiene(cliente.telefono())) {
                s.texto("Tel. " + cliente.telefono());
            }
            if (tiene(cliente.direccion())) {
                s.texto(cliente.direccion(), Estilo.NEGRITA);
            }
            s.separador();
        }

        for (LineaTicket linea : lineas(t)) {
            s.columnas(linea.cantidad() + " x " + linea.producto(), euros(linea.importe()), Estilo.NEGRITA);
            if (linea.cantidad() > 1 && linea.precioUnitario() != null) {
                s.sangrado(euros(linea.precioUnitario()) + " / ud.", Estilo.NORMAL, SANGRIA);
            }
            for (ModificacionLinea m : linea.modificaciones()) {
                s.columnasSangradas(modificacion(m), m.precio() != null && m.precio().signum() != 0 && !m.esSin() ? "+" + euros(m.precio()) : "",
                        Estilo.NEGRITA, SANGRIA);
            }
        }
        s.separador();

        if (tiene(t.nota())) {
            s.texto("NOTA: " + t.nota(), Estilo.NEGRITA);
            s.separador();
        }

        if (t.gastosEnvio() != null && t.gastosEnvio().signum() != 0) {
            if (t.subtotal() != null) {
                s.columnas("Subtotal", euros(t.subtotal()), Estilo.NORMAL);
            }
            s.columnas("Gastos de envío", euros(t.gastosEnvio()), Estilo.NORMAL);
        }
        if (t.total() != null) {
            s.columnas("TOTAL", euros(t.total()), Estilo.GRANDE);
        }
        if (tiene(t.metodoPago())) {
            s.texto("Pago: " + metodoPago(t.metodoPago()), Estilo.NEGRITA);
        }
        s.espacio();
        s.centrado("Gracias por tu pedido", Estilo.NORMAL);
        s.centrado("delifast.es", Estilo.NORMAL);
    }

    // --- Ticket parcial (COCINA en la API) ---

    private void cocina(TrabajoImpresion trabajo, Salida s) {
        Ticket t = trabajo.ticket();
        cabeceraMotivo(trabajo.motivo(), s);
        PedidoTicket pedido = t.pedido();
        String entrega = horaEntrega(trabajo);
        String hora = !entrega.isEmpty() ? entrega
                : pedido != null && pedido.fecha() != null ? HORA.format(pedido.fecha().atZoneSameInstant(zona)) : "";
        s.columnas(numero(pedido), hora, Estilo.GRANDE);
        s.texto("PARCIAL · " + origen(pedido), Estilo.NEGRITA);
        if (!entrega.isEmpty()) {
            s.texto(textoEntrega(entrega, pedido), Estilo.NEGRITA);
        }
        s.separadorDoble();
        for (LineaTicket linea : lineas(t)) {
            s.texto(linea.cantidad() + " x " + linea.producto(), Estilo.ALTO);
            for (ModificacionLinea m : linea.modificaciones()) {
                s.sangrado(modificacion(m), Estilo.ALTO, SANGRIA);
            }
        }
        s.separadorDoble();
        if (tiene(t.nota())) {
            s.texto("NOTA:", Estilo.ALTO);
            s.texto(t.nota(), Estilo.ALTO);
            s.separador();
        }
    }

    // --- Comunes ---

    /** "CARNE: POLLO", "SIN cebolla" o "+ Bacon"; se imprime sangrado bajo la línea del producto. */
    private static String modificacion(ModificacionLinea m) {
        if (m.esOpcion()) {
            String grupo = m.grupo() == null || m.grupo().isBlank() ? "" : m.grupo().strip() + ": ";
            return (grupo + m.nombre().strip()).toUpperCase(Locale.ROOT);
        }
        return (m.esSin() ? "SIN " : "+ ") + m.nombre();
    }

    /**
     * Hora aproximada de entrega ("14:05") o cadena vacía si no se conoce. Usa {@code entregaEstimada} del
     * backend; si no viene, y el trabajo es de aceptación o creación (se crea en el mismo momento en que se
     * acepta el pedido), la calcula como hora del trabajo + tiempo estimado.
     */
    String horaEntrega(TrabajoImpresion trabajo) {
        PedidoTicket pedido = trabajo.ticket() == null ? null : trabajo.ticket().pedido();
        if (pedido == null) {
            return "";
        }
        OffsetDateTime entrega = pedido.entregaEstimada();
        if (entrega == null && pedido.tiempoEstimadoMin() != null && trabajo.creadoEn() != null
                && (trabajo.motivo() == Motivo.ACEPTACION || trabajo.motivo() == Motivo.CREACION)) {
            entrega = trabajo.creadoEn().plusMinutes(pedido.tiempoEstimadoMin());
        }
        return entrega == null ? "" : HORA.format(entrega.atZoneSameInstant(zona));
    }

    private static String textoEntrega(String hora, PedidoTicket pedido) {
        return "Entrega aprox. " + hora
                + (pedido.tiempoEstimadoMin() != null ? " (" + pedido.tiempoEstimadoMin() + " min)" : "");
    }

    private static void cabeceraMotivo(Motivo motivo, Salida s) {
        if (motivo == Motivo.PRUEBA) {
            s.centrado("*** TICKET DE PRUEBA ***", Estilo.NEGRITA);
            s.espacio();
        } else if (motivo == Motivo.REIMPRESION) {
            s.centrado("*** REIMPRESIÓN ***", Estilo.NEGRITA);
            s.espacio();
        }
    }

    private static List<LineaTicket> lineas(Ticket t) {
        return t.lineas() == null ? List.of() : t.lineas();
    }

    static String numero(PedidoTicket pedido) {
        if (pedido == null) {
            return "#";
        }
        if (pedido.numero() != null) {
            return "#" + pedido.numero();
        }
        return pedido.id() == null ? "#" : "#" + pedido.id();
    }

    private static String origen(PedidoTicket pedido) {
        if (pedido == null || pedido.origen() == null) {
            return "";
        }
        return switch (pedido.origen()) {
            case "APP" -> "App";
            case "NEGOCIO" -> "Teléfono";
            default -> pedido.origen();
        };
    }

    private static String metodoPago(String metodo) {
        return switch (metodo) {
            case "EFECTIVO" -> "Efectivo";
            case "TARJETA" -> "Tarjeta";
            default -> metodo;
        };
    }

    static String euros(BigDecimal importe) {
        if (importe == null) {
            return "";
        }
        DecimalFormat formato = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(ES));
        formato.setGroupingUsed(false);
        return formato.format(importe.setScale(2, RoundingMode.HALF_UP)) + " €";
    }

    private static boolean tiene(String texto) {
        return texto != null && !texto.isBlank();
    }
}
