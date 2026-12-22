package dev.carlosmoran.delifast.print.tickets;

/** Ticket en texto plano: vista previa, impresora de archivo y pruebas. */
public class SalidaTexto extends Salida {

    private final StringBuilder texto = new StringBuilder();

    public SalidaTexto(int anchoPapel) {
        super(anchoPapel);
    }

    @Override
    protected void emitirLinea(String linea, Estilo estilo) {
        if (estilo.dobleAncho) {
            // Se simula el doble ancho separando las letras para que la vista previa ocupe lo mismo.
            StringBuilder ancha = new StringBuilder();
            for (char c : linea.toCharArray()) {
                ancha.append(c).append(' ');
            }
            linea = ancha.toString().stripTrailing();
        }
        texto.append(linea.stripTrailing()).append('\n');
    }

    @Override
    public Salida corte() {
        texto.append("~".repeat(columnas())).append('\n');
        return this;
    }

    @Override
    public String toString() {
        return texto.toString();
    }
}
