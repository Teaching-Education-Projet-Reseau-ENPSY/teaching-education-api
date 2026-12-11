# Matrice des capacités du Kernel Yowyob — version 1

Livrable du jalon du 29 janvier 2027 (M1 et M10). Pour chaque besoin de Teaching/Education : le core
du Kernel et le point d'API qui y répondent, si le besoin est couvert, s'il est testé, et la solution
de repli.

- **Source** : `API_USAGE.md` (points d'API extraits des contrôleurs du Kernel, commit `51a08ae140ae`),
  cahier des charges v3, répartition du développement.
- **Version 1 (9 décembre 2026)** : établie sur la documentation. La colonne « Testé » se remplit en
  lançant la sonde `SondeCapacitesKernelTest` (lecture seule, voir § 3), puis par les tests de chaque
  membre sur son parcours.

**Couvert** : **Oui** — le point d'API existe et répond au besoin ; **Partiel** — il existe mais une
partie du besoin reste chez nous ou est à confirmer ; **Non** — aucun point d'API ; **Chez nous** —
choix de conception de le faire dans notre API.

**Testé** : **Code** — appelé par notre code et vérifié avec un Kernel simulé ; **Sonde** — à confirmer
par la sonde (identifiant `Kxx`) ; **Parcours** — à vérifier en conditions réelles par le membre
responsable.

## 1. Matrice

### AUTH — identités et jetons

| Id | Besoin (exigence) | Membre | Point d'API | Couvert | Testé | Repli |
|---|---|---|---|---|---|---|
| K01 | Connexion publique et campus, renouvellement, déconnexion (RF-CPT-01) | M2 | `POST /api/auth/login`, `/refresh`, `/logout`, `/register` ; découverte `/.well-known/openid-configuration` | Oui | Sonde, Parcours | — |
| K02 | Validation des jetons par l'API à chaque requête (RF-CPT-02) | M1 | `GET /.well-known/jwks.json` (signature, émetteur, expiration, tenant) | Oui | Code (clé de test), Sonde | Introspection `POST /oauth2/introspect` |
| K03 | Profil de l'utilisateur connecté | M2 | `GET /api/users/me` | Oui | Sonde (jeton requis), Parcours | — |
| K04 | Vérification de l'e-mail, mot de passe oublié (RF-CPT-01) | M2 | `/api/auth/email-verification/*`, `/forgot-password`, `/reset-password` | Oui | Parcours | — |
| K05 | Création des comptes campus à l'import CSV (RF-INS-02) | M3 | `POST /api/auth/register` | **Partiel** : création au nom de l'application, en masse, et envoi de l'invitation à confirmer | Parcours | Invitation par ORGANIZATION (`/api/employees/invite`) ; sinon inscription de l'étudiant par lien d'invitation chez nous |
| K05b | Fermer les sessions d'un utilisateur suspendu (CU51) | M9 | aucun ; seul `POST /api/auth/logout` (session courante) | **Non** | — | **En place** : `SuspensionFilter` refuse toute requête (403 `COMPTE_SUSPENDU`), les jetons expirent d'eux-mêmes |
| K05c | Supprimer le compte d'un utilisateur (CU02, RGPD ; contrat `comptes.yaml`) | M2 | aucun : la spécification (vérifiée le 10/12/2026) n'expose pas de suppression de compte. `DELETE /api/auth/me/spaces/{tenantId}` (après `POST …/deletion-challenge`) supprime un *espace* possédé, pas un compte | **Non** | — | Suppression chez nous : droits clos, données anonymisées, événement `comptes.compte.supprime` ; demande consignée pour le Kernel ; le jeton reste valide jusqu'à son expiration, l'API doit donc refuser les jetons d'un compte supprimé (même mécanisme que K05b) |

### ROLES — rôles

| Id | Besoin | Membre | Point d'API | Couvert | Testé | Repli |
|---|---|---|---|---|---|---|
| K06 | Rôles campus (administrateur, formateur, étudiant) | M1, M3 | `GET/POST /api/roles` | **Chez nous** : les rôles campus sont dans notre base (`autorisation_role_campus`), contrôlés à chaque requête | Code | Miroir facultatif dans ROLES |
| K07 | Attribution des rôles | M3 | `GET/POST /api/roles/assignments` | Chez nous | Code, Sonde | — |

### ORGANIZATION — institutions

| Id | Besoin | Membre | Point d'API | Couvert | Testé | Repli |
|---|---|---|---|---|---|---|
| K08 | Inscription d'une institution = organisation Kernel (RF-INS-01) | M3 | `POST /api/organizations`, `GET /api/organizations/search` | Oui | Sonde, Parcours | — |
| K09 | Lecture d'une organisation | M3 | `GET /api/organizations/{organizationId}` | Oui | Sonde | — |
| K10 | Décisions de vérification : valider, refuser, suspendre, rouvrir (RF-INS-01) | M3 | `POST /api/organizations/{id}/approve`, `/reject`, `/suspend`, `/reopen`, `/close` | Oui | Parcours | États tenus aussi chez nous (source de vérité métier) |
| K11 | Invitation des formateurs (RF-INS-02) | M3 | `POST /api/employees/invite`, `/invitations/accept`, `/{membershipId}/resend-invitation` | Oui | Parcours | — |
| K12 | Membres d'une institution | M3 | `GET /api/employees` | Oui | Sonde | Liste tenue chez nous |

### KYC et gouvernance documentaire

| Id | Besoin | Membre | Point d'API | Couvert | Testé | Repli |
|---|---|---|---|---|---|---|
| K13 | Vérification d'identité du représentant légal (RF-INS-01) | M3 | `POST /api/kyc/verify` (droit `KYC` à demander) | **Partiel** : droit à obtenir | Parcours | Revue manuelle des pièces par l'administrateur de la plateforme |
| K14 | Revue des justificatifs (institution, reconnaissance) | M3, M6 | `POST /api/document-governance/documents/{id}/reviews` | **Partiel** : à vérifier | Parcours | États de revue tenus chez nous |

### PLAN — abonnements

| Id | Besoin | Membre | Point d'API | Couvert | Testé | Repli |
|---|---|---|---|---|---|---|
| K15 | Abonnement d'une institution, tranches (RF-ABO-01) | M3 | `GET /api/plans`, `POST /api/plans/{code}/purchase` | **Partiel** : tranches et supplément au prorata (modèle mathématique, chap. 5) calculés chez nous | Sonde, Parcours | Abonnement de test activé par paiement de test ou enregistrement manuel (exigé au jalon) |
| K16 | Souscriptions et renouvellement (RF-ABO-02) | M3 | `GET /api/plans/subscriptions`, `/api/plans/{planCode}/auto-renewal`, `/renewal-orders` | Partiel | Sonde | Échéances et fin d'abonnement calculées chez nous (tâche quotidienne) |

### FILE — fichiers (uniquement par la façade de M9)

| Id | Besoin | Membre | Point d'API | Couvert | Testé | Repli |
|---|---|---|---|---|---|---|
| K17 | Téléversement présigné, type et taille contrôlés (RF-STO-01) | M9 | `POST /api/files` | Oui | Parcours | — |
| K17b | Téléversement **avec reprise** (expérience réseau O7) | M9, M10 | non documenté | **Non** (à vérifier) | — | Découpage en morceaux côté client, assemblage côté API |
| K18 | Métadonnées réelles avant rattachement (type, taille, propriétaire) | M9 | `GET /api/files/{fileId}/metadata` | Oui | Code, Sonde | — |
| K19 | Liens signés de 15 min au plus (RNF-07) | M9, M8 | `GET /api/files/{fileId}/signed-url` | Oui (nom du paramètre de durée à confirmer) | Code, Sonde | Durée plafonnée chez nous à 15 min |
| K20 | Fichiers publics (aperçus, avatars) | M6 | `GET /api/public/files/{tenantId}/{fileId}` | Oui | Parcours | — |
| K21 | Lecture vidéo à qualité adaptative (expérience O7) | M8, M10 | `GET /api/files/{fileId}/content` ; découpage HLS non documenté | **Partiel** | Parcours | Plusieurs qualités préparées, requêtes `Range` |

### NOTIFICATION — notifications (uniquement par la façade de M9)

| Id | Besoin | Membre | Point d'API | Couvert | Testé | Repli |
|---|---|---|---|---|---|---|
| K22 | Modèles de messages (RF-NOT-01) | M9 | `GET/POST /api/notifications/templates` | Oui | Sonde | Titre et corps envoyés à chaque envoi |
| K23 | Envoi par e-mail : fournisseur configuré | M9 | `GET/POST /api/notifications/providers` | Oui (configuration à faire) | Sonde | — |
| K24 | Envoi e-mail et in-app (RF-NOT-01) | M9 | `POST /api/notifications/deliveries` | Oui | Code, Sonde | Copie locale + nouvel essai (déjà en place) |
| K25 | Boîte de réception in-app, lu / non lu | M9 | `GET /api/notifications/inbox`, `POST /inbox/{deliveryId}/read` | Oui | Parcours | Boîte tenue chez nous (déjà en place) |
| K26 | Temps réel, un canal par institution (RNF-11) | M9 | `POST /api/realtime/tickets` | **Partiel** : cloisonnement par institution et reprise par curseur (O7) à vérifier | Code, Parcours | Rafraîchissement périodique de la boîte |
| K26b | Préférences de notification | M9 | `/api/notifications/preferences`, `/preferences/me` | Oui | Parcours | Tenues chez nous (déjà en place) |

### PAYMENT — paiements, portefeuilles, versements

| Id | Besoin | Membre | Point d'API | Couvert | Testé | Repli |
|---|---|---|---|---|---|---|
| K27 | Session de paiement d'une commande (RF-VTE-03) | M7 | `POST /api/payments/checkout-sessions`, `GET /{id}`, `/cancel` | Oui | Sonde, Parcours | — |
| K28 | Paiement **Mobile Money** MTN et Orange (RF-VTE-03) | M7 | `POST /api/payments/guest-checkout/{sessionId}/mobile-money` | **Partiel** : opérateurs pris en charge **à confirmer en premier** | Sonde, Parcours | Paiement de test pour le jalon |
| K29 | Confirmation du paiement et rapprochement (RNF-03) | M7 | `POST /api/payments/orders/callbacks/{provider}` (reçu par le **Kernel**) ; `GET /checkout-sessions/{id}` | **Partiel** : notre API n'est pas appelée par le Kernel | Parcours | **Interrogation** de `GET /checkout-sessions/{id}` (au retour de l'utilisateur, puis toutes les 15 min) ; un état confirmé publie `vente.paiement.confirme` (une seule fois, voir `docs/evenements.md`) |
| K30 | Portefeuille de chaque vendeur | M8 | `POST /api/payments/wallets`, `GET /wallets/owner/{ownerId}`, `/wallets/visible` | Oui | Sonde | Solde tenu dans notre registre |
| K31 | Versement au vendeur au-dessus du seuil (RF-VTE-05) | M8 | `/wallets/{id}/payout-numbers/{n}/withdrawals` (+ `/challenge`) | **Partiel** : défi (MFA) à faire par l'utilisateur | Parcours | Versement manuel avec preuve du prestataire (prévu par la conception) |
| K32 | Séquestre éventuel | M8 | `/api/payments/escrows` | Oui (facultatif) | Sonde | — |
| K33 | Tarification dégressive de nos cours | M7 | (`/api/admin/commerce/bundle-discounts` vise les services Yowyob, pas nos cours) | **Chez nous** | Code (tests de propriétés T1–T6) | — |
| K33b | Remboursement | — | — | **Sans objet** : paiement définitif | — | Conversion en avoir (M8) |

### ADMINISTRATION

| Id | Besoin | Membre | Point d'API | Couvert | Testé | Repli |
|---|---|---|---|---|---|---|
| K34 | Journal d'audit (RF-ADM-01, RNF-07 : utilisateur, date, IP) | M9 | `GET /api/administration/audit` | **Partiel** : lecture du journal Kernel | Sonde | **En place** : journal local avec IP et filtres |
| K35 | Utilisateurs et rôles plateforme | M9 | `GET /api/administration/users`, `/users/{userId}/roles` | Partiel | Sonde | Rôles plateforme tenus chez nous |
| K35b | Suspendre un utilisateur (CU51) | M9 | aucun point d'API de suspension | **Non** | — | **En place** : suspension locale (voir K05b) |

### Besoins traités entièrement chez nous

| Id | Besoin | Membre | Raison |
|---|---|---|---|
| K36 | Recherche plein texte du catalogue | M6 | le Kernel n'en fournit pas : PostgreSQL |
| K37 | Événements entre modules, une seule création de droit par paiement | M1 | boîte d'envoi et de réception (`shared/evenement`), testé |
| K38 | Moyennes, crédits, bulletins et certificats PDF | M5, M6 | règles métier du projet |
| K39 | Registre des revenus en partie double, commissions, partenariats | M8 | règles métier du projet |
| K40 | Isolation des institutions (RNF-06) | M1 | contrôle à chaque requête, testé |

## 2. Points à faire trancher (titulaire du compte Yowyob ou équipe du Kernel)

1. **Mobile Money (K28)** : MTN et Orange Money sont-ils pris en charge, et en mode test ?
2. **Confirmation des paiements (K29)** : le Kernel peut-il appeler notre API (webhook) à la
   confirmation, ou faut-il interroger l'état ?
3. **Comptes campus en masse (K05)** : une application peut-elle créer des comptes et envoyer
   l'invitation, sans mot de passe saisi par nous ?
4. **Droits à demander** : `KYC`, `ORGANIZATION`, `NOTIFICATION` pour la ClientApplication
   `teaching-education-api`.
5. **Temps réel (K26)** : cloisonnement d'un canal par organisation, et reprise après coupure.
6. **Fichiers (K17b, K19, K21)** : téléversement avec reprise, nom exact du paramètre de durée du lien
   signé, lecture partielle (`Range`) des vidéos.
7. **Suppression d'un compte (K05c)** : comment supprimer, ou au moins désactiver, le compte Kernel
   d'un utilisateur qui exerce son droit à l'effacement (RGPD) ? Faut-il le demander à l'équipe du
   Kernel au cas par cas ? Et peut-on révoquer toutes ses sessions ?

## 3. Remplir la colonne « Testé »

La sonde appelle **en lecture seule** (GET) un point d'API par capacité, au nom de l'application, et
écrit le résultat dans `target/sonde-kernel.md`. Elle ne crée, ne modifie ni ne supprime rien. Elle est
ignorée par défaut (et donc en CI) ; la clé n'est jamais écrite dans le rapport.

```bash
set -a; . ./.env; set +a          # vos variables KERNEL_*, jamais commitées
KERNEL_SONDE=true mvn -q test -Dtest=SondeCapacitesKernelTest
cat target/sonde-kernel.md
```

Lecture : **2xx** accessible ; **400/404** point atteint (objet de test inexistant — un 404 peut aussi
signifier que le chemin n'existe pas : à confirmer) ; **401/403** jeton utilisateur ou droit requis ;
**5xx** ou injoignable : indisponible. Reportez ensuite le résultat dans la colonne « Testé ».
Les capacités qui écrivent (paiement, envoi, création d'organisation) sont vérifiées par chaque
membre sur son parcours, dans le tenant de test.
