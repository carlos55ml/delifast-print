package dev.carlosmoran.delifast.print.trabajos;

import java.time.LocalTime;

import dev.carlosmoran.delifast.print.api.Modelos.Motivo;
import dev.carlosmoran.delifast.print.api.Modelos.TipoTicket;

/** Una fila de "Últimos trabajos" (P03). */
public record RegistroTrabajo(long trabajoId, String pedido, TipoTicket tipoTicket, Motivo motivo, String impresora,
                              LocalTime hora, Estado estado, String mensaje) {

    public enum Estado { IMPRIMIENDO, REINTENTANDO, IMPRESO, ERROR }

    public RegistroTrabajo con(Estado nuevo, String nuevoMensaje) {
        return new RegistroTrabajo(trabajoId, pedido, tipoTicket, motivo, impresora, hora, nuevo, nuevoMensaje);
    }

    /** "#1043 · Ticket completo". */
    public String titulo() {
        String tipo = tipoTicket == TipoTicket.COCINA ? "Ticket de cocina" : "Ticket completo";
        if (motivo == Motivo.PRUEBA) {
            return "Prueba · " + tipo;
        }
        return pedido + " · " + tipo;
    }
}
