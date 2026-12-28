package com.yowyob.teachingeducation.comptes.application.service;

import java.time.Instant;

/** Charge de l'événement comptes.compte.supprime (catalogue docs/evenements.md). */
public record CompteSupprime(String utilisateurId, Instant supprimeLe) {
}
