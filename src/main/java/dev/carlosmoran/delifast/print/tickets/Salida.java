package dev.carlosmoran.delifast.print.tickets;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;

/**
 * Maquetación de un ticket en columnas de caracteres monoespaciados. Las subclases solo saben emitir
 * una línea ya montada: {@link SalidaEscPos} para la impresora y {@link SalidaTexto} para la vista previa
 * y las pruebas.
 */
public abstract class Salida {

    private final int columnas;

    /** @param anchoPapel 80 o 58 (mm) */
    protected Salida(int anchoPapel) {
        this.columnas = columnasPara(anchoPapel);
    }

    /** Caracteres por línea con la fuente A: 48 en papel de 80 mm y 32 en papel de 58 mm. */
    public static int columnasPara(int anchoPapel) {
        return anchoPapel <= 58 ? 32 : 48;
    }

    public int columnas() {
        return columnas;
    }

    protected int columnas(Estilo estilo) {
        return estilo.dobleAncho ? columnas / 2 : columnas;
    }

    /** Texto alineado a la izquierda; si no cabe, se parte por palabras. */
    public Salida texto(String texto, Estilo estilo) {
        for (String linea : partir(limpiar(texto), columnas(estilo))) {
            emitirLinea(linea, estilo);
        }
        return this;
    }

    /** Como {@link #texto(String, Estilo)} pero con {@code sangria} espacios delante de cada línea. */
    public Salida sangrado(String texto, Estilo estilo, int sangria) {
        String hueco = " ".repeat(sangria);
        for (String linea : partir(limpiar(texto), Math.max(1, columnas(estilo) - sangria))) {
            emitirLinea(hueco + linea, estilo);
        }
        return this;
    }

    /** Como {@link #columnas(String, String, Estilo)} con la columna izquierda sangrada. */
    public Salida columnasSangradas(String izquierda, String derecha, Estilo estilo, int sangria) {
        int ancho = columnas(estilo) - sangria;
        String hueco = " ".repeat(sangria);
        String der = limpiar(derecha);
        List<String> lineas = partir(limpiar(izquierda), Math.max(1, ancho - der.length() - 1));
        for (int i = 0; i < lineas.size() - 1; i++) {
            emitirLinea(hueco + lineas.get(i), estilo);
        }
        String ultima = lineas.getLast();
        emitirLinea(hueco + ultima + " ".repeat(Math.max(1, ancho - ultima.length() - der.length())) + der, estilo);
        return this;
    }

    public Salida texto(String texto) {
        return texto(texto, Estilo.NORMAL);
    }

    /** Texto centrado (partido por palabras si no cabe). */
    public Salida centrado(String texto, Estilo estilo) {
        int ancho = columnas(estilo);
        for (String linea : partir(limpiar(texto), ancho)) {
            int margen = (ancho - linea.length()) / 2;
            emitirLinea(" ".repeat(margen) + linea, estilo);
        }
        return this;
    }

    /**
     * Texto a la izquierda y valor a la derecha en la misma línea ("2 x Burger ........ 17,00 €"). Si la
     * izquierda no cabe, se parte y el valor va en la última línea.
     */
    public Salida columnas(String izquierda, String derecha, Estilo estilo) {
        int ancho = columnas(estilo);
        String der = limpiar(derecha);
        List<String> lineas = partir(limpiar(izquierda), Math.max(1, ancho - der.length() - 1));
        for (int i = 0; i < lineas.size() - 1; i++) {
            emitirLinea(lineas.get(i), estilo);
        }
        String ultima = lineas.getLast();
        int hueco = Math.max(1, ancho - ultima.length() - der.length());
        emitirLinea(ultima + " ".repeat(hueco) + der, estilo);
        return this;
    }

    public Salida separador() {
        emitirLinea("-".repeat(columnas), Estilo.NORMAL);
        return this;
    }

    public Salida separadorDoble() {
        emitirLinea("=".repeat(columnas), Estilo.NORMAL);
        return this;
    }

    public Salida espacio() {
        emitirLinea("", Estilo.NORMAL);
        return this;
    }

    /** Avanza el papel y corta. */
    public abstract Salida corte();

    protected abstract void emitirLinea(String linea, Estilo estilo);

    // --- Utilidades ---

    /** Quita saltos de línea, tabuladores y caracteres que las térmicas no tienen (comillas tipográficas, emojis...). */
    static String limpiar(String texto) {
        if (texto == null) {
            return "";
        }
        String t = texto.replace('\n', ' ').replace('\r', ' ').replace('\t', ' ')
                .replace('“', '"').replace('”', '"').replace('‘', '\'').replace('’', '\'')
                .replace('–', '-').replace('—', '-').replace('…', '.')
                .replace('\u00A0', ' ');
        t = Normalizer.normalize(t, Normalizer.Form.NFC);
        StringBuilder sb = new StringBuilder(t.length());
        t.codePoints().filter(cp -> cp < 0x2000 || cp == '€').forEach(sb::appendCodePoint);
        return sb.toString().strip().replaceAll(" {2,}", " ");
    }

    static List<String> partir(String texto, int ancho) {
        List<String> lineas = new ArrayList<>();
        if (texto.isEmpty()) {
            lineas.add("");
            return lineas;
        }
        StringBuilder actual = new StringBuilder();
        for (String palabra : texto.split(" ")) {
            while (palabra.length() > ancho) {
                if (!actual.isEmpty()) {
                    lineas.add(actual.toString());
                    actual.setLength(0);
                }
                lineas.add(palabra.substring(0, ancho));
                palabra = palabra.substring(ancho);
            }
            if (actual.isEmpty()) {
                actual.append(palabra);
            } else if (actual.length() + 1 + palabra.length() <= ancho) {
                actual.append(' ').append(palabra);
            } else {
                lineas.add(actual.toString());
                actual.setLength(0);
                actual.append(palabra);
            }
        }
        if (!actual.isEmpty()) {
            lineas.add(actual.toString());
        }
        return lineas;
    }
}
