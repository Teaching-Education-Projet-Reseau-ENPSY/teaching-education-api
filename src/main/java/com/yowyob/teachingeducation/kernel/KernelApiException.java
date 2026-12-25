package com.yowyob.teachingeducation.kernel;

/**
 * Échec d'un appel au Kernel, exprimé dans le vocabulaire de l'application.
 *
 * Les clients Kernel traduisent les erreurs HTTP et les délais dépassés en cette exception : le reste
 * du code ne connaît pas le transport, et le statut d'origine reste disponible pour le diagnostic.
 */
public class KernelApiException extends RuntimeException {

    private final int status;
    private final String code;

    public KernelApiException(int status, String message) {
        this(status, message, null, null);
    }

    public KernelApiException(int status, String message, Throwable cause) {
        this(status, message, null, cause);
    }

    public KernelApiException(int status, String message, String code, Throwable cause) {
        super(message, cause);
        this.status = status;
        this.code = code;
    }

    /** Statut HTTP renvoyé par le Kernel, ou 504 si la requête n'a pas abouti à temps. */
    public int status() {
        return status;
    }

    /** Code d'erreur du Kernel ({@code errorCode} de son enveloppe, ex. TENANT_REQUIRED), ou null. */
    public String code() {
        return code;
    }
}
