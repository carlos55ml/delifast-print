package dev.carlosmoran.delifast.print.trabajos;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import dev.carlosmoran.delifast.print.api.Modelos.Conexion;
import dev.carlosmoran.delifast.print.api.Modelos.EstadoResultado;
import dev.carlosmoran.delifast.print.api.Modelos.ImpresoraConfigurada;
import dev.carlosmoran.delifast.print.api.Modelos.ImpresoraDetectada;
import dev.carlosmoran.delifast.print.api.Modelos.LineaTicket;
import dev.carlosmoran.delifast.print.api.Modelos.Motivo;
import dev.carlosmoran.delifast.print.api.Modelos.NegocioTicket;
import dev.carlosmoran.delifast.print.api.Modelos.PedidoTicket;
import dev.carlosmoran.delifast.print.api.Modelos.ResultadoTrabajo;
import dev.carlosmoran.delifast.print.api.Modelos.Ticket;
import dev.carlosmoran.delifast.print.api.Modelos.TipoTicket;
import dev.carlosmoran.delifast.print.api.Modelos.TrabajoImpresion;
import dev.carlosmoran.delifast.print.impresoras.ErrorImpresion;
import dev.carlosmoran.delifast.print.impresoras.Impresora;
import dev.carlosmoran.delifast.print.tickets.GeneradorTicket;

class ProcesadorTrabajosTest {

    private final Map<Long, ResultadoTrabajo> resultados = new ConcurrentHashMap<>();
    private final AtomicInteger informes = new AtomicInteger();
    private final HistorialTrabajos historial = new HistorialTrabajos();
    private final ProcesadorTrabajos procesador = new ProcesadorTrabajos(new GeneradorTicket(), historial,
            (id, r) -> {
                resultados.put(id, r);
                informes.incrementAndGet();
            }, Duration.ofMillis(10));

    @Test
    void imprimeEInformaImpreso() throws Exception {
        ImpresoraFalsa impresora = new ImpresoraFalsa(0);
        usar(impresora);

        procesador.recibir(trabajo(1));
        esperar(() -> resultados.containsKey(1L));

        assertThat(resultados.get(1L).estado()).isEqualTo(EstadoResultado.IMPRESO);
        assertThat(impresora.impresos).hasSize(1);
        assertThat(historial.registros().getFirst().estado()).isEqualTo(RegistroTrabajo.Estado.IMPRESO);
        assertThat(historial.registros().getFirst().titulo()).isEqualTo("#42 · Ticket completo");
    }

    @Test
    void reintentaTresVecesAntesDeInformarError() throws Exception {
        ImpresoraFalsa impresora = new ImpresoraFalsa(Integer.MAX_VALUE);
        usar(impresora);

        procesador.recibir(trabajo(2));
        esperar(() -> resultados.containsKey(2L));

        assertThat(impresora.intentos.get()).isEqualTo(ProcesadorTrabajos.INTENTOS);
        assertThat(resultados.get(2L)).isEqualTo(ResultadoTrabajo.error("Sin papel"));
        assertThat(historial.registros().getFirst().estado()).isEqualTo(RegistroTrabajo.Estado.ERROR);
    }

    @Test
    void siFallaUnaVezYLuegoVaSoloImprimeUnaVez() throws Exception {
        ImpresoraFalsa impresora = new ImpresoraFalsa(1);
        usar(impresora);

        procesador.recibir(trabajo(3));
        esperar(() -> resultados.containsKey(3L));

        assertThat(resultados.get(3L).estado()).isEqualTo(EstadoResultado.IMPRESO);
        assertThat(impresora.intentos.get()).isEqualTo(2);
        assertThat(impresora.impresos).hasSize(1);
    }

    @Test
    void unTrabajoRepetidoNoSeImprimeDosVecesPeroSeRepiteElResultado() throws Exception {
        ImpresoraFalsa impresora = new ImpresoraFalsa(0);
        usar(impresora);

        procesador.recibir(trabajo(4));
        esperar(() -> resultados.containsKey(4L));
        procesador.recibir(trabajo(4));
        esperar(() -> informes.get() == 2);

        assertThat(impresora.impresos).hasSize(1);
        assertThat(resultados.get(4L).estado()).isEqualTo(EstadoResultado.IMPRESO);
    }

    @Test
    void impresoraQueYaNoEstaEnElOrdenadorDaError() throws Exception {
        procesador.usarImpresoras(id -> new ImpresoraConfigurada(id, "SISTEMA:Otra", "Cocina", true, TipoTicket.COCINA,
                80, 1, true), clave -> null);

        procesador.recibir(trabajo(5));
        esperar(() -> resultados.containsKey(5L));

        assertThat(resultados.get(5L).estado()).isEqualTo(EstadoResultado.ERROR);
        assertThat(resultados.get(5L).error()).contains("no encuentra la impresora «Cocina»");
    }

    @Test
    void elMensajeDeErrorNoPasaDe300Caracteres() {
        assertThat(ResultadoTrabajo.error("x".repeat(500)).error()).hasSize(300);
    }

    // --- auxiliares ---

    private void usar(ImpresoraFalsa impresora) {
        procesador.usarImpresoras(id -> new ImpresoraConfigurada(id, impresora.clave(), "Barra", true,
                TipoTicket.COMPLETO, 80, 1, true), clave -> clave.equals(impresora.clave()) ? impresora : null);
    }

    private static TrabajoImpresion trabajo(long id) {
        Ticket ticket = new Ticket(new NegocioTicket("Pepe Burger", null, null),
                new PedidoTicket(1000L, 42, "DF-3-000042", OffsetDateTime.now(), "APP", null), null,
                List.of(new LineaTicket(1, "Burger", "Hamburguesas", null, null)), null, null, null, null, null);
        return new TrabajoImpresion(id, 11L, TipoTicket.COMPLETO, Motivo.ACEPTACION, 80, 1, OffsetDateTime.now(), ticket);
    }

    private static void esperar(java.util.function.BooleanSupplier condicion) throws InterruptedException {
        long limite = System.currentTimeMillis() + 5_000;
        while (!condicion.getAsBoolean()) {
            if (System.currentTimeMillis() > limite) {
                throw new AssertionError("Tiempo agotado");
            }
            Thread.sleep(10);
        }
    }

    /** Falla las primeras {@code fallos} veces con "Sin papel". */
    private static final class ImpresoraFalsa implements Impresora {
        final List<byte[]> impresos = new CopyOnWriteArrayList<>();
        final AtomicInteger intentos = new AtomicInteger();
        final int fallos;

        ImpresoraFalsa(int fallos) {
            this.fallos = fallos;
        }

        @Override
        public String clave() {
            return "SISTEMA:Falsa";
        }

        @Override
        public String nombre() {
            return "Falsa";
        }

        @Override
        public String descripcion() {
            return "Pruebas";
        }

        @Override
        public void imprimir(byte[] datos, String nombreTrabajo) throws ErrorImpresion {
            if (intentos.incrementAndGet() <= fallos) {
                throw new ErrorImpresion("Sin papel");
            }
            impresos.add(datos);
        }

        @Override
        public ImpresoraDetectada comoDetectada() {
            return new ImpresoraDetectada(clave(), Conexion.SISTEMA, "Falsa", null, null);
        }
    }
}
