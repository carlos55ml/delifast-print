package dev.carlosmoran.delifast.print.impresoras;

/** Fallo al imprimir, con un mensaje corto que se enseña en el panel ("Sin papel", "Impresora apagada"...). */
public class ErrorImpresion extends Exception {

    public ErrorImpresion(String mensaje) {
        super(mensaje);
    }

    public ErrorImpresion(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
