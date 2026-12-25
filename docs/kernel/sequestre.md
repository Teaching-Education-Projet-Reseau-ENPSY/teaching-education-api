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
6. **Libération** : `POST /api/payments/escrows/{id}/release` (compte de service), juste après la
   confirmation ou à la fin d'un délai de rétractation. Chaque part va dans son portefeuille.

## Cas particuliers

- **Réponse perdue à l'étape 4** : relire `GET /api/payments/escrows?subjectType=TE_COMMANDE&subjectId=…`
  avant tout nouvel essai, pour ne jamais débiter deux fois. Pas de nouvel essai automatique sur un `POST`
  d'argent.
- **Annulation avant libération** : `POST /api/payments/escrows/{id}/refund` avec `{ "reason": "…" }`. Le
  remboursement est **total** ; un remboursement partiel est impossible (repli : avoir, K33b).
- **Vente contestée** : `/freeze`, puis `/unfreeze` ou `/refund`.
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
