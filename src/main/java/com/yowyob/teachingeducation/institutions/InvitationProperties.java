package com.yowyob.teachingeducation.institutions;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Configuration du lien d'invitation envoyé au futur membre. */
@ConfigurationProperties(prefix = "teaching.invitations")
public record InvitationProperties(String urlBase) {

    public InvitationProperties {
        if (urlBase == null || urlBase.isBlank()) {
            throw new IllegalArgumentException("teaching.invitations.url-base est obligatoire.");
        }
    }

    public String lien(String jeton) {
        return urlBase.endsWith("/") ? urlBase + jeton : urlBase + "/" + jeton;
    }
}
