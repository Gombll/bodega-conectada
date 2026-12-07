package pe.sie.inventory.events;

import java.util.UUID;

/** Respuesta del middleware al recibir un evento. */
public record EventAck(UUID eventId, Status status) {
    public enum Status {
        /** Recibido; se procesará y se notificará el resultado por callback. */
        ACCEPTED,
        /** Ya se sincronizó antes: no se vuelve a aplicar. */
        ALREADY_SYNCED
    }
}
