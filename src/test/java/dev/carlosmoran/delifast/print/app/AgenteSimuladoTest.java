package dev.carlosmoran.delifast.print.app;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.carlosmoran.delifast.print.api.Modelos.TipoTicket;
import dev.carlosmoran.delifast.print.config.AlmacenConfiguracion;
import dev.carlosmoran.delifast.print.config.Configuracion;
import dev.carlosmoran.delifast.print.simulado.ServidorSimulado;

/** Flujo completo contra el backend simulado: vincular, informar impresoras, imprimir y desvincular. */
class AgenteSimuladoTest {

    @TempDir
    Path carpeta;

    private ServidorSimulado servidor;
    private Agente agente;
    private AlmacenConfiguracion almacen;

    @BeforeEach
    void arrancar() throws Exception {
        servidor = new ServidorSimulado(0).iniciar();
        almacen = new AlmacenConfiguracion(carpeta);
        Configuracion config = new Configuracion();
        config.apiUrl = servidor.url();
        config.impresoraArchivo = true;
        config.buscarImpresorasRed = false;
        agente = new Agente(almacen, config, Duration.ofMillis(10));
        agente.iniciar();
    }

    @AfterEach
    void parar() {
        agente.close();
        servidor.close();
    }

    @Test
    void vinculaImprimeYVuelveAVincularSiLeQuitanElToken() throws Exception {
        // P01: el agente enseña un código y espera.
        esperar(() -> agente.instantanea().codigo() != null);
        Agente.Instantanea p01 = agente.instantanea();
        assertThat(p01.estado()).isEqualTo(Agente.Estado.VINCULANDO);
        assertThat(p01.codigo()).matches("[A-Z2-9]{4}-[A-Z2-9]{4}");
        assertThat(p01.urlVinculacion()).endsWith("/negocio/configuracion/impresoras?vincular=" + p01.codigo());

        // El dueño confirma en N16.
        assertThat(servidor.confirmar(p01.codigo(), "PC Mostrador")).isTrue();
        esperar(() -> agente.instantanea().estado() == Agente.Estado.CONECTADO
                && !agente.instantanea().impresorasPanel().isEmpty());
        assertThat(agente.instantanea().negocio()).isEqualTo("Hamburguesería Pepe");
        assertThat(almacen.cargar().token).startsWith("dfp_");

        // El backend conoce la impresora virtual; se configura y se acepta un pedido.
        ServidorSimulado.ImpresoraSimulada virtual = servidor.impresoras().getFirst();
        assertThat(virtual.clave).isEqualTo("SISTEMA:DeliFast impresora virtual");
        servidor.configurar(virtual.id, "Barra", TipoTicket.COMPLETO, 80, 1, true, List.of());
        List<Long> trabajos = servidor.aceptarPedidoDeEjemplo();
        assertThat(trabajos).hasSize(1);

        esperar(() -> servidor.trabajos().getFirst().estado.equals("IMPRESO"));
        try (Stream<Path> tickets = Files.list(carpeta.resolve("tickets"))) {
            Path texto = tickets.filter(p -> p.toString().endsWith(".txt")).findFirst().orElseThrow();
            assertThat(Files.readString(texto)).contains("H a m b u r g u e s e r í a", "T O T A L", "Ana López");
        }
        assertThat(agente.historial().registros().getFirst().impresora()).isEqualTo("Barra");

        // Prueba desde N18 aunque cambie el tipo.
        long prueba = servidor.imprimirPrueba(virtual.id);
        esperar(() -> servidor.trabajos().stream().anyMatch(t -> t.trabajo.id() == prueba && t.estado.equals("IMPRESO")));

        // Al cerrarse avisa al backend (el panel lo ve desconectado al momento); cerrar dos veces no repite.
        Agente otro = new Agente(almacen, almacen.cargar(), Duration.ofMillis(10));
        otro.close();
        otro.close();
        assertThat(servidor.desconexiones()).isEqualTo(1);

        // El dueño quita el ordenador: 401 → vuelve a P01 y borra el token.
        servidor.revocarTodo();
        servidor.aceptarPedidoDeEjemplo(); // despierta el long polling
        esperar(() -> agente.instantanea().estado() == Agente.Estado.VINCULANDO
                && agente.instantanea().codigo() != null);
        assertThat(almacen.cargar().estaVinculado()).isFalse();
    }

    private static void esperar(BooleanSupplier condicion) throws InterruptedException {
        long limite = System.currentTimeMillis() + 15_000;
        while (!condicion.getAsBoolean()) {
            if (System.currentTimeMillis() > limite) {
                throw new AssertionError("Tiempo agotado");
            }
            Thread.sleep(25);
        }
    }
}
