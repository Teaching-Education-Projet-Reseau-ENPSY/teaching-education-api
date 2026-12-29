package com.yowyob.teachingeducation.vente.application.service;

import com.yowyob.teachingeducation.shared.web.ErreurApplication;
import org.springframework.http.HttpStatus;

/**
 * 503 {@code VENTE_DESACTIVEE} : en mode KERNEL, le portefeuille de la plateforme ou le compte de
 * service manque. Aucun séquestre n'est créé : on ne bloque jamais un argent qu'on ne pourrait pas
 * libérer.
 */
public final class VenteDesactivee extends ErreurApplication {

    private static final long serialVersionUID = 1L;

    public VenteDesactivee(String raison) {
        super(HttpStatus.SERVICE_UNAVAILABLE, "VENTE_DESACTIVEE",
                "La vente de cours est momentanément désactivée : configuration du paiement incomplète ("
                        + raison + ").");
    }
}
