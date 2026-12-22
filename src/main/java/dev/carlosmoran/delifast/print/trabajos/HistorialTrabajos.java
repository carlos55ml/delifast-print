package dev.carlosmoran.delifast.print.trabajos;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/** Últimos trabajos procesados, del más reciente al más antiguo, para la pestaña Estado. */
public class HistorialTrabajos {

    private static final int MAXIMO = 30;

    private final LinkedList<RegistroTrabajo> registros = new LinkedList<>();
    private final List<Consumer<List<RegistroTrabajo>>> oyentes = new CopyOnWriteArrayList<>();

    public void anotar(RegistroTrabajo registro) {
        List<RegistroTrabajo> copia;
        synchronized (registros) {
            registros.removeIf(r -> r.trabajoId() == registro.trabajoId());
            registros.addFirst(registro);
            while (registros.size() > MAXIMO) {
                registros.removeLast();
            }
            copia = new ArrayList<>(registros);
        }
        oyentes.forEach(o -> o.accept(copia));
    }

    public List<RegistroTrabajo> registros() {
        synchronized (registros) {
            return new ArrayList<>(registros);
        }
    }

    public void alCambiar(Consumer<List<RegistroTrabajo>> oyente) {
        oyentes.add(oyente);
    }
}
