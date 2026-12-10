package com.yowyob.teachingeducation.acces.domain;

/** État stocké d'un droit. « Expiré » n'est pas un état : il se déduit de la date de fin. */
public enum EtatDroit {
    ACTIF,
    REVOQUE
}
