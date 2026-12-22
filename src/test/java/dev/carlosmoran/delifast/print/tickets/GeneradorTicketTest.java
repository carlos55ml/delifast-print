package dev.carlosmoran.delifast.print.tickets;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.carlosmoran.delifast.print.api.Modelos.ClienteTicket;
import dev.carlosmoran.delifast.print.api.Modelos.LineaTicket;
import dev.carlosmoran.delifast.print.api.Modelos.ModificacionLinea;
import dev.carlosmoran.delifast.print.api.Modelos.Motivo;
import dev.carlosmoran.delifast.print.api.Modelos.NegocioTicket;
import dev.carlosmoran.delifast.print.api.Modelos.PedidoTicket;
import dev.carlosmoran.delifast.print.api.Modelos.Ticket;
import dev.carlosmoran.delifast.print.api.Modelos.TipoTicket;
import dev.carlosmoran.delifast.print.api.Modelos.TrabajoImpresion;

class GeneradorTicketTest {

    /** El trabajo se crea al aceptar: 14:32 en Madrid; con 30 min de tiempo estimado, entrega a las 15:02. */
    private static final OffsetDateTime ACEPTADO = OffsetDateTime.parse("2026-12-22T13:32:00Z");

    private final GeneradorTicket generador = new GeneradorTicket(ZoneId.of("Europe/Madrid"));

    @Test
    void ticketCompletoLlevaClientePreciosTotalYPago() {
        String texto = generador.texto(trabajo(TipoTicket.COMPLETO, Motivo.ACEPTACION, 80, completo()));

        assertThat(texto)
                .contains("P e p e   B u r g e r", "DF-3-000042", "22/12/2026 14:30", "Teléfono")
                .contains("CLIENTE", "Ana López", "Tel. 612 345 678", "C/ Mayor 3, 2º B")
                .contains("2 x Burger clásica", "17,00 €", "8,50 € / ud.")
                .contains("NOTA: Sin cebolla", "Gastos de envío", "Pago: Efectivo")
                .contains("Entrega aprox. 15:02 (30 min)")
                .containsPattern("P E D I D O   # 4 2 +1 5 : 0 2") // doble ancho en la vista previa
                .contains("T O T A L");
        assertThat(texto).doesNotContain("REIMPRESIÓN", "PRUEBA");
    }

    @Test
    void ticketDeCocinaSinPreciosNiCliente() {
        Ticket ticket = completo();
        Ticket cocina = new Ticket(ticket.negocio(), ticket.pedido(), null,
                List.of(new LineaTicket(2, "Burger clásica", "Hamburguesas", null, null)), "Sin cebolla", null, null,
                null, null);

        String texto = generador.texto(trabajo(TipoTicket.COCINA, Motivo.ACEPTACION, 80, cocina));

        assertThat(texto).containsPattern("# 4 2 +1 5 : 0 2").contains("Entrega aprox. 15:02", "COCINA · Teléfono", "2 x Burger clásica", "NOTA:",
                "Sin cebolla");
        assertThat(texto).doesNotContain("€", "Ana", "CLIENTE", "TOTAL");
    }

    @Test
    void horaDeEntregaDelBackendTienePrioridad() {
        Ticket base = completo();
        PedidoTicket p = base.pedido();
        Ticket conEntrega = new Ticket(base.negocio(), new PedidoTicket(p.id(), p.numero(), p.codigo(), p.fecha(),
                p.origen(), p.tiempoEstimadoMin(), OffsetDateTime.parse("2026-12-22T14:10:00Z")), base.cliente(),
                base.lineas(), base.nota(), base.subtotal(), base.gastosEnvio(), base.total(), base.metodoPago());

        assertThat(generador.texto(trabajo(TipoTicket.COMPLETO, Motivo.REIMPRESION, 80, conEntrega)))
                .contains("Entrega aprox. 15:10 (30 min)");
        assertThat(generador.texto(trabajo(TipoTicket.COCINA, Motivo.ACEPTACION, 58, conEntrega)))
                .containsPattern("# 4 2 +1 5 : 1 0");
    }

    @Test
    void reimpresionSinHoraDeEntregaSoloMuestraElTiempo() {
        assertThat(generador.texto(trabajo(TipoTicket.COMPLETO, Motivo.REIMPRESION, 80, completo())))
                .contains("Tiempo estimado: 30 min")
                .doesNotContain("Entrega aprox.");
    }

    @Test
    void ingredientesQuitadosYExtrasBajoCadaLinea() {
        Ticket base = completo();
        List<ModificacionLinea> cambios = List.of(new ModificacionLinea("SIN", "cebolla", null),
                new ModificacionLinea("EXTRA", "Bacon", new BigDecimal("1.5")));
        Ticket conCambios = new Ticket(base.negocio(), base.pedido(), base.cliente(),
                List.of(new LineaTicket(1, "Burger clásica", "Hamburguesas", new BigDecimal("10"),
                        new BigDecimal("10"), cambios)),
                null, new BigDecimal("10"), null, new BigDecimal("10"), "TARJETA");
        Ticket cocina = new Ticket(base.negocio(), base.pedido(), null,
                List.of(new LineaTicket(1, "Burger clásica", "Hamburguesas", null, null,
                        List.of(new ModificacionLinea("SIN", "cebolla", null),
                                new ModificacionLinea("EXTRA", "Bacon", null)))),
                null, null, null, null, null);

        String completo = generador.texto(trabajo(TipoTicket.COMPLETO, Motivo.ACEPTACION, 80, conCambios));
        assertThat(completo).contains("1 x Burger clásica", "  SIN cebolla", "  + Bacon")
                .containsPattern("  \\+ Bacon +\\+1,50 €");
        assertThat(completo.indexOf("SIN cebolla")).isGreaterThan(completo.indexOf("Burger clásica"));

        String textoCocina = generador.texto(trabajo(TipoTicket.COCINA, Motivo.ACEPTACION, 58, cocina));
        assertThat(textoCocina).contains("  SIN cebolla", "  + Bacon").doesNotContain("€");
    }

    @Test
    void opcionesDeGrupoVanPrimeroEnMayusculasYTiposDesconocidosSeIgnoran() {
        Ticket base = completo();
        List<ModificacionLinea> cambios = List.of(new ModificacionLinea("EXTRA", "Bacon", new BigDecimal("1.5")),
                new ModificacionLinea("SIN", "cebolla", null),
                new ModificacionLinea("RARO", "Algo raro", null),
                new ModificacionLinea("OPCION", "Carne", "Pollo", new BigDecimal("1")),
                new ModificacionLinea("OPCION", "Salsa", "BBQ", BigDecimal.ZERO));
        Ticket conOpciones = new Ticket(base.negocio(), base.pedido(), base.cliente(),
                List.of(new LineaTicket(1, "Burger clásica", "Hamburguesas", new BigDecimal("10"),
                        new BigDecimal("10"), cambios)),
                null, new BigDecimal("10"), null, new BigDecimal("10"), "TARJETA");

        String completo = generador.texto(trabajo(TipoTicket.COMPLETO, Motivo.ACEPTACION, 80, conOpciones));
        assertThat(completo).containsPattern("  CARNE: POLLO +\\+1,00 €")
                .contains("  SALSA: BBQ\n").doesNotContain("Algo raro", "+0,00");
        assertThat(completo.indexOf("CARNE: POLLO")).isLessThan(completo.indexOf("SIN cebolla"));
        assertThat(completo.indexOf("SIN cebolla")).isLessThan(completo.indexOf("+ Bacon"));

        String cocina = generador.texto(trabajo(TipoTicket.COCINA, Motivo.ACEPTACION, 58, conOpciones));
        assertThat(cocina).contains("  CARNE: POLLO", "  SALSA: BBQ").doesNotContain("Algo raro");
    }

    @Test
    void lineaSinModificacionesEnTicketsAntiguos() {
        assertThat(new LineaTicket(1, "Patatas", "Entrantes", null, null, null).modificaciones()).isEmpty();
    }

    @Test
    void reimpresionYPruebaLlevanAviso() {
        assertThat(generador.texto(trabajo(TipoTicket.COMPLETO, Motivo.REIMPRESION, 80, completo())))
                .contains("*** REIMPRESIÓN ***");
        assertThat(generador.texto(trabajo(TipoTicket.COCINA, Motivo.PRUEBA, 80, completo())))
                .contains("*** TICKET DE PRUEBA ***");
    }

    @Test
    void papelDe58mmNoPasaDe32Caracteres() {
        String texto = generador.texto(trabajo(TipoTicket.COMPLETO, Motivo.ACEPTACION, 58, completo()));

        for (String linea : texto.split("\n")) {
            // La vista previa duplica el ancho de las líneas GRANDE con espacios: 32 columnas reales = 63 caracteres.
            assertThat(linea.length()).as(linea).isLessThanOrEqualTo(63);
            if (!linea.contains("  ") || !linea.matches("(\\S )+\\S?")) {
                assertThat(linea.length()).as(linea).isLessThanOrEqualTo(32);
            }
        }
        assertThat(texto).contains("-".repeat(32)).doesNotContain("-".repeat(33));
    }

    @Test
    void escPosInicializaUsaPc858ConEuroYCorta() {
        byte[] bytes = generador.escPos(trabajo(TipoTicket.COMPLETO, Motivo.ACEPTACION, 80, completo()));

        assertThat(bytes[0]).isEqualTo((byte) 0x1B);
        assertThat(bytes[1]).isEqualTo((byte) '@');
        assertThat(contiene(bytes, new byte[] {0x1B, 't', 19})).isTrue();
        assertThat(contiene(bytes, new byte[] {'0', '0', ' ', (byte) 0xD5})).as("€ en PC858").isTrue();
        assertThat(contiene(bytes, new byte[] {'L', (byte) 0xA2, 'p', 'e', 'z'})).as("ó en PC858").isTrue();
        assertThat(contiene(bytes, new byte[] {0x1D, 'V', 66})).as("corte").isTrue();
    }

    @Test
    void copiasRepitenElTicket() {
        TrabajoImpresion una = trabajo(TipoTicket.COMPLETO, Motivo.ACEPTACION, 80, completo());
        TrabajoImpresion dos = new TrabajoImpresion(1, 11L, TipoTicket.COMPLETO, Motivo.ACEPTACION, 80, 2,
                OffsetDateTime.now(), completo());

        assertThat(cortes(generador.escPos(una))).isEqualTo(1);
        assertThat(cortes(generador.escPos(dos))).isEqualTo(2);
    }

    @Test
    void partirTextoLargoPorPalabras() {
        assertThat(Salida.partir("Bocadillo de lomo con queso y pimientos", 16))
                .containsExactly("Bocadillo de", "lomo con queso y", "pimientos");
        assertThat(Salida.limpiar("“Sin” cebolla\n😀 – ya")).isEqualTo("\"Sin\" cebolla - ya");
    }

    // --- datos ---

    private static Ticket completo() {
        return new Ticket(new NegocioTicket("Pepe Burger", "C/ Sevilla 24", "955 820 123"),
                new PedidoTicket(1038L, 42, "DF-3-000042", OffsetDateTime.parse("2026-12-22T13:30:00Z"), "NEGOCIO", 30),
                new ClienteTicket("Ana López", "612 345 678", "C/ Mayor 3, 2º B · Osuna"),
                List.of(new LineaTicket(2, "Burger clásica", "Hamburguesas", new BigDecimal("8.5"), new BigDecimal("17")),
                        new LineaTicket(1, "Patatas", "Entrantes", new BigDecimal("3"), new BigDecimal("3"))),
                "Sin cebolla", new BigDecimal("20.00"), new BigDecimal("1.50"), new BigDecimal("21.50"), "EFECTIVO");
    }

    private static TrabajoImpresion trabajo(TipoTicket tipo, Motivo motivo, int ancho, Ticket ticket) {
        return new TrabajoImpresion(501, 11L, tipo, motivo, ancho, 1, ACEPTADO, ticket);
    }

    private static int cortes(byte[] bytes) {
        int n = 0;
        for (int i = 0; i + 2 < bytes.length; i++) {
            if (bytes[i] == 0x1D && bytes[i + 1] == 'V' && bytes[i + 2] == 66) {
                n++;
            }
        }
        return n;
    }

    private static boolean contiene(byte[] datos, byte[] patron) {
        outer:
        for (int i = 0; i + patron.length <= datos.length; i++) {
            for (int j = 0; j < patron.length; j++) {
                if (datos[i + j] != patron[j]) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }
}
