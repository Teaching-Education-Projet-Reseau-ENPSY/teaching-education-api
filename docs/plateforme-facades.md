# Façades M9 — fichiers et notifications

Les modules **ne doivent jamais** injecter `FileKernelClient` ni `NotificationKernelClient`.
Ils injectent les ports d'entrée du module `plateforme`.

## Fichiers — `GererFichiersUseCase`

1. Le navigateur téléverse via le BFF (`POST /api/kernel/api/files`).
2. Le frontend envoie `kernelFileId`, `usage`, `nom`, `typeMime`, `tailleOctets` à
   `POST /api/plateforme/fichiers` (campus, en-tête `X-Institution-Id`) ou
   `POST /api/plateforme/fichiers-publics` (catalogue).
3. Lecture : `GET /api/plateforme/fichiers/{id}/lien` (membre de l'institution).

**Depuis un autre module (M8, après contrôle du droit) :**

```java
fichiers.ouvrirApresControle(fichierId, institutionId, Duration.ofMinutes(15));
fichiers.ouvrirPublicApresControle(fichierId, Duration.ofMinutes(15));
```

Durée max : 15 minutes. Au renouvellement, M8 revérifie le droit puis rappelle la façade.

Usages : `JUSTIFICATIF`, `RESSOURCE_CAMPUS`, `CONTENU`, `AVATAR` (types MIME et tailles dans `UsageFichier`).

## Notifications — `NotifierUseCase`

```java
notifications.envoyer(new EnvoyerNotificationCommande(
    destinataireKernelId, institutionIdOuNull, ModeleNotification.INVITATION_MEMBRE,
    "Invitation", "…", Map.of("role", "ETUDIANT")));
```

L'échec du core NOTIFICATION n'empêche pas l'enregistrement de la copie locale (boîte in-app).

Boîte utilisateur : `GET /api/plateforme/notifications`. Temps réel : `POST /api/plateforme/notifications/ticket-temps-reel`.

## Administration

Réservé à `contexte.administrateurPlateforme()` (`ADMINISTRATEURS_PLATEFORME`).
Routes sous `/api/plateforme/admin/**` et `/api/plateforme/tableaux-de-bord/admin`.
