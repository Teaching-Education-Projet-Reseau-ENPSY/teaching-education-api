# Vente d'un cours par le séquestre du Kernel

**Décision du 25/12/2026** : chaque vente passe par le séquestre (`/api/payments/escrows`). Le paiement est
réparti entre le vendeur et la plateforme, et la commission est prélevée automatiquement. Matrice : K27 à
K32, question 10.

Sources : spécification OpenAPI du Kernel (`{KERNEL_BASE_URL}/v3/api-docs`) et l'usage qu'en fait TiiBnTick
depuis le 26/11/2026 (dépôt public `yowyob/tiibntick-core` : décision D-094,
`billing/tnt-billing-wallet/…/KernelSettlementAdapter.java`). Aucun séquestre n'a encore été créé sur notre
compte : à vérifier en développement dès que Yowyob nous aura fourni le compte de service.

## Les acteurs

| Qui | Rôle | Identité envoyée au Kernel |
|---|---|---|
| L'acheteur | met l'argent en séquestre, avec un code reçu de Yowyob | `X-Client-Id`, `X-Api-Key` + **son jeton** (`Authorization: Bearer`) |
| Notre API | libère, rembourse ou gèle le séquestre | `X-Client-Id`, `X-Api-Key` + le jeton du **compte de service** de Teaching/Education |
| Le vendeur | reçoit sa part (`MERCHANT`) dans le portefeuille de son organisation | — |
| La plateforme | reçoit sa part (`PLATFORM`) dans son portefeuille | — |

## Le parcours

1. **Calcul des parts** (chez nous) : `PLATFORM = prix × taux de commission`, arrondi à l'unité (XAF sans
   décimales) ; `MERCHANT = prix − PLATFORM`. Les parts sont **figées** une fois le séquestre créé.
2. **Portefeuilles** : celui de l'acheteur par `GET /api/payments/wallets/mine` (jeton de l'acheteur) ;
   celui du vendeur par `GET /api/payments/wallets/owner/{organisationId}` ; celui de la plateforme est
   fixé dans la configuration.
3. **Demande du code** : `POST /api/payments/escrows/challenge`, avec la même requête que l'étape 4 sans
   `challengeToken` ni `code`. Yowyob envoie un code à l'acheteur et renvoie un `challengeToken`.
4. **Mise en séquestre** : `POST /api/payments/escrows`

   ```json
   {
     "subjectType": "TE_COMMANDE",
     "subjectId": "<identifiant de la commande>",
     "orderId": "<identifiant de la commande>",
     "payerWalletId": "<portefeuille de l'acheteur>",
     "currency": "XAF",
     "shares": [
       { "role": "MERCHANT", "walletId": "<portefeuille du vendeur>", "amount": 2375 },
       { "role": "PLATFORM", "walletId": "<portefeuille de la plateforme>", "amount": 125 }
     ],
     "challengeToken": "<reçu à l'étape 3>",
     "code": "<saisi par l'acheteur>"
   }
   ```

   L'argent quitte le portefeuille de l'acheteur et reste bloqué. Réponse : `data.id`, `data.status`,
   `data.amount`, `data.shares`.
5. **Accès au cours** : un séquestre tenu publie `vente.paiement.confirme` (une seule fois) ; M8 crée le
   droit `ACHAT`.
6. **Vérification puis libération, tout de suite** (décision du 27/12 : paiement définitif, sans délai de
   rétractation). Juste avant, M7 vérifie que l'acheteur ne possède pas déjà l'unité par un autre achat et
   que le cours est toujours disponible. Si oui : `POST /api/payments/escrows/{id}/release` (compte de
   service), chaque part va dans son portefeuille, puis `vente.sequestre.libere`. Sinon (doublon, panne ou
   cours devenu indisponible) : `POST /api/payments/escrows/{id}/refund`, puis `vente.paiement.rembourse`
   avec le motif `DOUBLON`, `PANNE` ou `COURS_INDISPONIBLE`.

**États d'un séquestre** : *tenu* (l'argent a quitté le portefeuille de l'acheteur et reste bloqué chez
Yowyob : personne ne l'a), puis *libéré* (versé au vendeur et à la plateforme, définitif) ou *remboursé*
(rendu en entier à l'acheteur). C'est notre API qui décide de la sortie de l'état *tenu* : une erreur reste
rattrapable tant que le séquestre n'est pas libéré. Les valeurs exactes de `status` ne sont pas dans la
spécification : à relever au premier essai.

## Double paiement : aucune fuite d'argent

| Cas | Protection |
|---|---|
| Double clic, deux onglets, deux requêtes simultanées | la commande passe de `EN_ATTENTE` à `PAIEMENT_EN_COURS` par une mise à jour conditionnelle (une seule requête gagne, les autres reçoivent 409) ; chaque séquestre exige un code à usage unique saisi par l'acheteur |
| Réponse perdue (coupure, délai dépassé) | **jamais de nouvel essai automatique d'un `POST /escrows`** : relire `GET /api/payments/escrows?subjectType=TE_COMMANDE&subjectId=<commande>` ; séquestre tenu : on continue avec lui ; aucun : l'acheteur peut réessayer |
| Plantage de notre API juste après la mise en séquestre | tâche de rattrapage : une commande restée en `PAIEMENT_EN_COURS` plus de quelques minutes est relue au Kernel ; séquestre tenu : confirmation ; aucun : la commande redevient payable |
| Deux commandes différentes pour la même unité | pas de commande pour une unité déjà possédée ou en cours de paiement ; filet : vérification avant la libération, et remboursement du séquestre en doublon au lieu de le libérer |
| `vente.paiement.confirme` reçu deux fois | clé d'idempotence et accusé de traitement par abonné (socle) : un seul droit |
| Libération envoyée deux fois | état « libéré » enregistré ; en cas de doute, relire le séquestre avant de recommencer |

La recharge du portefeuille par mobile money se fait chez Yowyob, hors de notre application.

**Pas d'avoir** (décision du 27/12) : il servait aux paiements tardifs ou en double de l'ancien mode de
paiement, qui ne peuvent plus arriver. Un doublon est remboursé par le Kernel, en argent, dans le
portefeuille Yowyob de l'acheteur. `avoirUtiliseXaf` vaut toujours 0 et `vente.paiement.converti_en_avoir`
n'est plus publié ; le code d'avoir de M8 reste en place sans être appelé.

## Cas particuliers

- **Remboursement** (doublon, panne ou cours devenu indisponible seulement) : `POST /api/payments/escrows/{id}/refund` avec
  `{ "reason": "…" }`. Il est toujours **total** : M7 crée donc un séquestre par vendeur.
- **Gel** (`/freeze`, `/unfreeze`) : pas utilisé dans le parcours, puisque la libération est immédiate.
- **Solde insuffisant** : renvoyer l'acheteur vers la recharge de son portefeuille (mobile money), puis
  reprendre à l'étape 3.
- **Vendeur sans portefeuille** : son organisation doit en avoir un avant de vendre ; le vérifier à la
  publication du cours.

## À obtenir de Yowyob

1. Un **compte de service** pour `teaching-education-api-…`, avec le droit de libérer, rembourser et geler
   nos séquestres, et le tenant dans lequel il se connecte. TiiBnTick a eu le même (compte machine créé par
   l'équipe du Kernel).
2. La confirmation qu'un séquestre **sans part `COURIER`** est accepté.
3. Le **portefeuille de la plateforme**, qui reçoit la part `PLATFORM`.
4. Un second `POST /api/payments/escrows` avec les mêmes `subjectType` et `subjectId` est-il refusé ? Quelles
   sont les valeurs possibles de `status` ? (La lecture par `subjectType`/`subjectId` ne renvoie qu'un
   séquestre, ce qui le laisse penser ; nos protections ne dépendent pas de la réponse.)

## Implémentation (M7, module `vente`)

- Routes : `POST /api/vente/commandes/{id}/paiement/code` (étapes 1 à 3), puis
  `POST /api/vente/commandes/{id}/paiement` avec `challengeToken` et `code` (étapes 4 à 6). Contrat :
  `docs/contrats/vente.yaml`.
- **Un seul vendeur par panier** (422 `PANIER_PLUSIEURS_VENDEURS`) : un séquestre par vendeur demande
  un code par séquestre ; plutôt que de faire saisir plusieurs codes, une commande porte un vendeur.
- Commission : paramètre commercial de la plateforme (`LireParametresCommerciauxUseCase`, M9).
- Qui encaisse : l'organisation Kernel de l'institution du cours (port de M3, en attente), ou, pour un
  formateur indépendant, l'organisation de sa session retenue à son premier prix ; jamais choisie
  librement. Sans portefeuille, pas de prix.
- Sans portefeuille de la plateforme, compte de service ou noms d'état tenu / libéré / remboursé
  (`VENTE_STATUTS_*`) : vente désactivée (503 `VENTE_DESACTIVEE`).
- États et `errorCode` non supposés : configurables, un état non reconnu n'est jamais décidé.
- Abandon d'une tentative seulement sur un refus CERTAIN du Kernel (4xx sauf 408, 409, 429). Erreur
  incertaine sans séquestre relu : le paiement reste en cours (409 `PAIEMENT_A_VERIFIER`).
- Tâche de rattrapage toutes les 5 minutes (`teaching.vente.rattrapage`) : un paiement soumis sans
  issue depuis plus de 2 minutes (`teaching.vente.delai-rattrapage`) est considéré comme inconnu et
  relu au Kernel, même si la commande a expiré. Libérations et remboursements décidés : le séquestre
  est relu avant tout envoi (déjà fait : constaté ; encore tenu : envoyé ; autre état : rien, alerte).
- Séquestre relu dont le montant ou les parts diffèrent du paiement : jamais tenu, remboursé (motif
  `PANNE`), alerte. Un administrateur peut rembourser un séquestre bloqué avant sa libération :
  `POST /api/vente/admin/paiements/{id}/rembourser` (motif `PANNE`).
- Développement : `VENTE_MODE_PAIEMENT=SIMULE`, séquestre simulé au même format.

