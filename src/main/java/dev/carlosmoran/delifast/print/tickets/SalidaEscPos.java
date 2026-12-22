package dev.carlosmoran.delifast.print.tickets;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.CodingErrorAction;

/**
 * Genera los bytes ESC/POS de un ticket. Usa la página de códigos PC858 (la PC850 con el símbolo €),
 * que tienen Epson, Xprinter, Star en modo ESC/POS y la mayoría de térmicas genéricas, y sirve para
 * ñ, tildes, ¿ ¡ y €.
 */
public class SalidaEscPos extends Salida {

    private static final byte ESC = 0x1B;
    private static final byte GS = 0x1D;
    private static final byte LF = 0x0A;

    /** Número de la tabla PC858 en {@code ESC t n} (Epson y compatibles). */
    public static final int TABLA_PC858 = 19;

    private static final Charset PC858 = Charset.forName("IBM00858");

    private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    private final CharsetEncoder codificador = PC858.newEncoder()
            .onMalformedInput(CodingErrorAction.REPLACE)
            .onUnmappableCharacter(CodingErrorAction.REPLACE)
            .replaceWith(new byte[] {'?'});
    private Estilo estiloActual;

    public SalidaEscPos(int anchoPapel) {
        super(anchoPapel);
        escribir(ESC, '@'); // inicializar
        escribir(ESC, 't', TABLA_PC858); // página de códigos
        escribir(ESC, 'a', 0); // alineación izquierda (los centrados se hacen con espacios)
        cambiarEstilo(Estilo.NORMAL);
    }

    @Override
    protected void emitirLinea(String linea, Estilo estilo) {
        cambiarEstilo(estilo);
        bytes.writeBytes(codificar(linea));
        bytes.write(LF);
    }

    @Override
    public Salida corte() {
        cambiarEstilo(Estilo.NORMAL);
        escribir(GS, 'V', 66, 4); // avanza 4 líneas hasta la cuchilla y corte parcial
        return this;
    }

    public byte[] bytes() {
        return bytes.toByteArray();
    }

    private void cambiarEstilo(Estilo estilo) {
        if (estilo == estiloActual) {
            return;
        }
        escribir(ESC, 'E', estilo.negrita ? 1 : 0);
        int tamano = (estilo.dobleAncho ? 0x10 : 0) | (estilo.dobleAlto ? 0x01 : 0);
        escribir(GS, '!', tamano);
        estiloActual = estilo;
    }

    private void escribir(int... valores) {
        for (int valor : valores) {
            bytes.write(valor);
        }
    }

    private byte[] codificar(String texto) {
        try {
            codificador.reset();
            ByteBuffer buffer = codificador.encode(CharBuffer.wrap(texto));
            byte[] resultado = new byte[buffer.remaining()];
            buffer.get(resultado);
            return resultado;
        } catch (CharacterCodingException e) {
            // No pasa con CodingErrorAction.REPLACE.
            throw new IllegalStateException(e);
        }
    }
}
