package com.yowyob.teachingeducation.comptes.application.service;

import com.yowyob.teachingeducation.shared.web.ErreurApplication;
import org.springframework.http.HttpStatus;

/** 410 EXPORT_EXPIRE (contrat comptes.yaml) : l'archive a été supprimée, l'export est à redemander. */
final class ExportExpire extends ErreurApplication {

    ExportExpire() {
        super(HttpStatus.GONE, "EXPORT_EXPIRE",
                "Cette archive n'est plus disponible : demandez un nouvel export de vos données.");
    }
}
