package dev.carlosmoran.delifast.print.api;

/** Fallo al hablar con el backend. {@code estado} es el código HTTP, o 0 si no hubo respuesta (sin red). */
public class ApiException extends RuntimeException {

    private final int estado;

    public ApiException(int estado, String mensaje) {
        super(mensaje);
        this.estado = estado;
    }

    public ApiException(String mensaje, Throwable causa) {
        super(mensaje, causa);
        this.estado = 0;
    }

    public int estado() {
        return estado;
    }

    /** El token se ha revocado (el dueño quitó el ordenador en el panel): hay que volver a vincular. */
    public boolean noAutorizado() {
        return estado == 401 || estado == 403;
    }

    /** El código de vinculación caducó (410) o la clave ya no vale (404): hay que pedir otro. */
    public boolean codigoCaducado() {
        return estado == 410 || estado == 404;
    }

    public boolean sinConexion() {
        return estado == 0;
    }
}
