package dev.carlosmoran.delifast.print.impresoras;

import dev.carlosmoran.delifast.print.api.Modelos.ImpresoraDetectada;

/** Una impresora que este ordenador puede usar. */
public interface Impresora {

    /**
     * Identificador estable que se envía al backend ({@code SISTEMA:<nombre>}, {@code RED:<host>:<puerto>};
     * la impresora virtual va como {@code SISTEMA:DeliFast impresora virtual}). El panel guarda la configuración de cada impresora por esta clave.
     */
    String clave();

    /** Nombre para mostrar en la ventana. */
    String nombre();

    /** Descripción corta: "USB · predeterminada del sistema", "Red · 192.168.1.50"... */
    String descripcion();

    /** Envía los bytes ESC/POS tal cual. Lanza {@link ErrorImpresion} con un mensaje para el negocio. */
    void imprimir(byte[] datos, String nombreTrabajo) throws ErrorImpresion;

    ImpresoraDetectada comoDetectada();
}
