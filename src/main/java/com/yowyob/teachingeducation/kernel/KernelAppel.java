package com.yowyob.teachingeducation.kernel;

/**
 * Pour le compte de qui un appel au Kernel est fait.
 *
 * <ul>
 *   <li>{@link #application()} : l'application agit en son nom propre (tâche planifiée, création
 *       d'une organisation à la vérification d'une institution…). Seuls X-Client-Id, X-Api-Key et
 *       X-Tenant-Id sont envoyés.</li>
 *   <li>{@link #utilisateur(String, String)} : l'application agit pour l'utilisateur connecté ; son
 *       jeton est transmis (Authorization) et, s'il agit dans une organisation, X-Organization-Id.
 *       Le Kernel applique alors les droits de cet utilisateur.</li>
 * </ul>
 * Dans un service, {@code contexte.appelKernel()} construit l'appel « utilisateur » de la requête en
 * cours.
 *
 * @param jetonUtilisateur jeton JWT de l'utilisateur, ou null
 * @param organisationId   identifiant de l'organisation Kernel, ou null
 */
public record KernelAppel(String jetonUtilisateur, String organisationId) {

    private static final KernelAppel APPLICATION = new KernelAppel(null, null);

    public static KernelAppel application() {
        return APPLICATION;
    }

    public static KernelAppel utilisateur(String jeton, String organisationId) {
        if (jeton == null || jeton.isBlank()) {
            throw new IllegalArgumentException("Le jeton de l'utilisateur est obligatoire.");
        }
        return new KernelAppel(jeton, organisationId);
    }

    public boolean pourUtilisateur() {
        return jetonUtilisateur != null;
    }
}
