package dev.carlosmoran.delifast.print.tickets;

/** Estilos de texto que entienden todas las térmicas ESC/POS. */
public enum Estilo {
    NORMAL(false, false, false),
    NEGRITA(true, false, false),
    /** Doble alto: misma cantidad de caracteres por línea, se lee de lejos (cocina). */
    ALTO(true, true, false),
    /** Doble alto y doble ancho: la mitad de caracteres por línea (número de pedido, total). */
    GRANDE(true, true, true);

    final boolean negrita;
    final boolean dobleAlto;
    final boolean dobleAncho;

    Estilo(boolean negrita, boolean dobleAlto, boolean dobleAncho) {
        this.negrita = negrita;
        this.dobleAlto = dobleAlto;
        this.dobleAncho = dobleAncho;
    }
}
