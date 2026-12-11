package com.yowyob.teachingeducation.vente.domain;

/** Mode de vente choisi par le vendeur (RF-VTE-01, CU35 étape 2). */
public enum ModeVente {
    /** Le cours ne se vend qu'en entier (ou ce qui en reste pour qui en détient déjà une partie). */
    COMPLET,
    /** Le cours ne se vend qu'à l'unité ou à la section : pas d'article « cours complet ». */
    UNITES,
    /** Unités, sections et cours complet, avec proposition du cours complet (CU29). */
    MIXTE
}
