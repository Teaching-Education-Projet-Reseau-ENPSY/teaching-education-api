# Matrice des capacités du Kernel Yowyob — version 1

Livrable du jalon du 29 janvier 2027 (M1 et M10). Pour chaque besoin de Teaching/Education : le core
du Kernel et le point d'API qui y répondent, si le besoin est couvert, s'il est testé, et la solution
de repli.

- **Source** : `API_USAGE.md` (points d'API extraits des contrôleurs du Kernel, commit `51a08ae140ae`),
  cahier des charges v3, répartition du développement ; guides Yowyob reçus le 17/12/2026, résumés dans
  `docs/kernel/connexion-sso.md` (connexion) et `docs/kernel/caisse-yowyob.md` (paiement).
- **Version 1 (9 décembre 2026)** : établie sur la documentation. La colonne « Testé » se remplit en
  lançant la sonde `SondeCapacitesKernelTest` (lecture seule, voir § 3), puis par les tests de chaque
  membre sur son parcours.
- **Version 1.2 (25 décembre 2026)** : nos applications sont sur le **Kernel de développement**
  (`https://kernel-core-dev.yowyob.com`) et y sont acceptées ; appels de notre API vérifiés contre la
  spécification OpenAPI publique (`{KERNEL_BASE_URL}/v3/api-docs`), voir § 4 ; décisions sur le vendeur et
  la commission (question 10) ; plans Yowyob (K16b).
- **Version 1.1 (17 décembre 2026)** : connexion par SSO YowAuth (K01, K04, K01b, K01c) et paiement par
  la caisse YowYob Payment (K27 à K31), d'après les guides Yowyob. Questions 1 et 2 du § 2 tranchées,
  questions 8 à 11 ajoutées.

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
| K01 | Connexion publique et campus, renouvellement, déconnexion (RF-CPT-01) | M2 | **SSO YowAuth** : `GET {YOWAUTH_URL}/authorize` (code d'autorisation + PKCE), `POST /oauth2/token`, puis `/api/auth/refresh`, `/api/auth/logout` et `GET {YOWAUTH_URL}/logout`. Yowyob interdit désormais aux fronts de gérer eux-mêmes la connexion : `POST /api/auth/login` n'est plus à utiliser par le web | Oui | Parcours | — |
| K01b | Adresse de retour du web | M1, M2 | déclarée **par nous** sur DevStarter, pour l'application `teaching-education-web-…` (comparaison exacte ; `http` toléré pour `localhost`) | Oui | Parcours | — (sans elle, pas de SSO) |
| K01c | Passer d'une application Yowyob à l'autre, changer d'organisation | M2 | `GET /api/auth/me/contexts`, `POST /api/auth/switch-context` ; lanceur d'applications | Oui (facultatif pour nous) | — | Lien `/api/auth/sso/start?prompt=select_account` |
| K02 | Validation des jetons par l'API à chaque requête (RF-CPT-02) | M1 | `GET /.well-known/jwks.json` (signature, émetteur, expiration, tenant) | Oui | Code (clé de test), Sonde | Introspection `POST /oauth2/introspect` |
| K03 | Profil de l'utilisateur connecté | M2 | `GET /api/users/me` | Oui | Sonde (jeton requis), Parcours | — |
| K04 | Création de compte, vérification de l'e-mail, MFA, mot de passe oublié (RF-CPT-01) | M2 | **faits par YowAuth** : bouton « Créer un compte » vers `/api/auth/sso/start?prompt=create` ; le web n'a plus d'écrans pour cela | Oui | Parcours | — |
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
| K16b | Plans et limites d'usage d'une institution (cahier « Plans et limites d'usage », déc. 2026) | M3, M1 | le Kernel donne le plan et ses limites (`GET /api/client-applications/me`) ; nous **comptons** nos objets, refusons en **402** `plan_limit_reached` et exposons `GET /api/<app>/usage` | Partiel : nos compteurs sont à déclarer sur DevStarter | — | Abonnement tenu chez nous (K15) tant que les plans ne sont pas créés |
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
| K27 | Session de paiement d'une commande (RF-VTE-03) | M7 | `POST /api/payments/checkout-sessions` avec `merchantOrganizationId` et `items[]` (le Kernel calcule le total, `XAF` seulement) ; réponse `data.session.id` et `data.checkoutUrl` ; `GET /checkout-sessions/{id}` | Oui | Sonde, Parcours | — |
| K28 | Règlement par l'acheteur (RF-VTE-03) | M7 | page **YowYob Payment** (`checkoutUrl`, en popup ou redirection) : l'acheteur paie **avec son portefeuille** ; le mobile money (MyCoolPay) ne sert qu'à recharger ce portefeuille. Le débit direct `guest-checkout/{id}/mobile-money` n'est pas dans le guide | Oui | Parcours | Paiement simulé (`VENTE_MODE_PAIEMENT=SIMULE`) pour le développement |
| K29 | Confirmation du paiement et rapprochement (RNF-03) | M7 | rappel `webhookUrl` (`checkout.session.paid` / `cancelled`, **non signé**, https public) et message navigateur `yowyob-checkout` ; puis **relecture obligatoire** `GET /checkout-sessions/{id}` | Oui | Parcours | Interrogation de `GET /checkout-sessions/{id}` (au retour de l'utilisateur, puis toutes les 15 min) ; seul un état `PAID` relu, avec montant, devise, référence et vendeur attendus, publie `vente.paiement.confirme` (une seule fois, voir `docs/evenements.md`) |
| K30 | Encaissement par le vendeur | M8 | aucun appel : le Kernel **transfère directement** le montant au portefeuille de l'organisation vendeuse (`merchantOrganizationId`) | Oui | Parcours | — ; notre registre ne fait que constater les ventes (voir question 10) |
| K31 | Versement au vendeur au-dessus du seuil (RF-VTE-05) | M8 | retrait par le vendeur depuis son portefeuille Yowyob | **Partiel** : le vendeur encaisse déjà tout, la commission de la plateforme n'est pas prélevée (question 10) | Parcours | Commission facturée à part au vendeur |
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

1. ~~**Mobile Money (K28)**~~ **Tranché (17/12)** : l'acheteur paie avec son portefeuille Yowyob sur
   la page de caisse ; le mobile money sert à recharger ce portefeuille (`docs/kernel/caisse-yowyob.md`).
2. ~~**Confirmation des paiements (K29)**~~ **Tranché (17/12)** : oui, par `webhookUrl` (non signé), à
   doubler d'une relecture de la session ; l'interrogation reste le filet de sécurité.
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
8. ~~**Validation des applications**~~ **Tranché (25/12)** : nos deux applications sont validées sur le
   **Kernel de développement** `https://kernel-core-dev.yowyob.com` (YowAuth : `https://auth-dev.yowyob.com`).
   Le Kernel de production refuse nos clés (401 sans corps). `GET /api/client-applications/me` répond 200 :
   `tenantId` nul ; services ouverts : ORGANIZATION, SETTINGS, NOTIFICATION (et KYC pour l'API). Une connexion
   par formulaire exige un tenant (`TENANT_REQUIRED`) : avec le SSO, il vient du jeton.
9. ~~**Adresses de retour (K01b)**~~ **Tranché** : nous les déclarons nous-mêmes sur DevStarter
   (`http://localhost:3000/auth/callback` en développement, puis l'adresse https de production).
10. **Vendeur et commission (K30, K31)** — décisions du 25/12 :
    - **chaque formateur indépendant a sa propre organisation Yowyob** (`POST /api/organizations` avec
      `isIndividualBusiness: true`), qui sert de `merchantOrganizationId` ;
    - **le vendeur encaisse tout et la commission lui est facturée** (option B). Un prélèvement
      automatique est impossible : un virement ou un retrait depuis un portefeuille exige le code de son
      propriétaire (`challengeToken` + `code`).
    - **Reste à demander** : le séquestre (`POST /api/payments/escrows`) accepte des parts par rôle
      (`MERCHANT`, `PLATFORM`) ; peut-il servir à partager une vente, et qui le libère ?
11. **Tenant de l'acheteur (K28)** : l'acheteur doit être connecté dans le tenant de la session. Un
    apprenant inscrit par YowAuth est-il dans le même tenant que notre application ?

12. **Retrait bloqué tant que la commission n'est pas payée** : notre application ne peut pas empêcher
    un vendeur de retirer l'argent de son portefeuille Yowyob (le retrait se fait chez Yowyob ; la politique
    de retrait d'agence fixe un plafond et des approbations internes à l'organisation). Le Kernel
    prévoit-il un blocage demandé par une application (gel ou retenue) ? Sinon, le repli est chez nous :
    plus de nouvelle vente pour un vendeur en retard de commission.
13. **Tenant des appels de l'application** : notre application n'a pas de tenant (`tenantId` nul). Dans quel
    tenant créer les organisations des institutions et des formateurs : celui de l'utilisateur connecté ?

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

## 4. Appels de notre API vérifiés contre la spécification (25/12/2026)

Source : `https://kernel-core-dev.yowyob.com/v3/api-docs`. Toutes les réponses du Kernel sont enveloppées
(`{ success, data, message, errorCode }`) : `KernelServiceClient` rend désormais `data` seul et garde
`errorCode` dans `KernelApiException.code()`.

| Appel | Module | Écart avec la spécification | À faire |
|---|---|---|---|
| `GET /api/files/{id}/metadata` (K18) | M9 | propriétaire dans `uploadedByUserId` ; pas de `tenantId` mais `organizationId` ; type dans `contentType` | lire ces champs dans `MetadonneesFichier` |
| `GET /api/files/{id}/signed-url` (K19) | M9 | aucun paramètre de durée (`ttlSeconds` ignoré) ; réponse `{ url }` | durée fixée par le Kernel : à confirmer |
| `POST /api/notifications/deliveries` (K24) | M9 | attend **un** `channel` (`EMAIL`, `IN_APP`…), `body` obligatoire, `subject`, `templateCode` ; nous envoyons `channels[]`, `template`, `title` | une requête par canal, noms de champs à corriger |
| `POST /api/realtime/tickets` (K26) | M9 | corps `{ channels: [...] }` ; réponse `webSocketUrl`, `ticketExpiresAt` ; pas de champ `ticket` | corriger le corps et la lecture |
| `POST /api/auth/users/{id}/revoke-sessions` (K05b) | M9 | **n'existe pas** | retirer l'appel (K05b reste « Non ») |
| `POST /api/organizations` (K08) | M3 | obligatoires : `businessActorId`, `code`, `shortName`, `longName`, `service` ; nous envoyons `name`, `country`, `type` | corriger le corps |
| `POST /api/kyc/verify` (K13) | M3 | attend un **fichier** (`multipart`, champ `file`) ; réponse `isValid`, `holderName`, `documentNumber` ; nous envoyons du JSON et lisons `verified` | envoyer la pièce, lire `isValid` et comparer `holderName` |
| `POST /api/payments/checkout-sessions` (K27) | M7 | voir `docs/kernel/caisse-yowyob.md` | en cours chez M7 |
| `approve`, `reject`, `suspend`, `reopen`, `close` (K10), `POST /api/files` | M3, M5 | conformes | — |

