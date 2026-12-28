# Connexion par YowAuth (SSO) — ce que cela change pour Teaching/Education

Résumé, pour notre projet, du contrat SSO de Yowyob reçu le 17/12/2026. Le guide de référence, à lire
en entier, est la page publique **`https://auth-dev.yowyob.com/docs/sso`** (développement). Le passage
d'une application Yowyob à l'autre est décrit dans le cahier « Passer d'une application à l'autre »
(décembre 2026). Matrice : K01, K01b, K01c, K04.

## La règle

**Le web ne gère plus lui-même la connexion ni l'inscription.** Les boutons « Connexion » et « Créer un
compte » envoient l'utilisateur sur YowAuth, qui fait tout le parcours : mot de passe, code MFA,
vérification de l'e-mail, choix de l'espace et de l'organisation. YowAuth renvoie ensuite l'utilisateur
sur le web, connecté. Le protocole est OAuth 2.0 « code d'autorisation + PKCE ».

Le web n'envoie donc plus de mot de passe au Kernel : `POST /api/auth/login`, `discover-contexts`,
`select-context`, `sign-up`, `email-verification/*`, `forgot-password` et `reset-password` ne sont plus
appelés par nos écrans.

## Ce qui ne change pas

- **L'API** : les jetons obtenus par SSO sont exactement ceux d'une connexion par formulaire. La
  validation par JWKS (émetteur `kernel-core`) et les contrôles de `shared/securite` restent tels quels.
- **Le renouvellement** : `POST /api/auth/refresh`.
- **Les en-têtes d'application** pour les appels serveur à serveur : `X-Client-Id`, `X-Api-Key`,
  `X-Tenant-Id`.

## Ce que le web doit avoir (M2)

Copier dans le serveur du web le module `yowauth-sso.ts`, publié sur le portail
(`{YOWAUTH_URL}/sdk/yowauth-sso.txt`, à renommer). Il ne dépend de rien (Node 18 ou plus).

| Route | Rôle |
|---|---|
| `GET /api/auth/sso/start` | `startLogin()` : crée `state` et le vérificateur PKCE, les garde dans un cookie `HttpOnly`, `Secure`, **`SameSite=Lax`**, 10 min, puis redirige vers `{YOWAUTH_URL}/authorize`. Paramètre facultatif `prompt=create` (création de compte), `login` ou `select_account`. |
| `GET /auth/callback` | `handleCallback()` : vérifie `state`, échange le code contre les jetons (`POST /oauth2/token`, avec la clé du web), supprime le cookie et ouvre la session. |
| `POST /api/auth/logout` | `POST /api/auth/logout` au Kernel (jeton + jeton de renouvellement), destruction de la session, puis redirection vers `{YOWAUTH_URL}/logout?post_logout_redirect_uri=…`. |

La réponse de l'échange donne `access_token`, `refresh_token`, `tenant_id`, `organization_id` et
`user_id`. **Le tenant de la session vient de là**, et non plus du `.env`.

Variables d'environnement à ajouter : `YOWAUTH_URL` (`https://auth-dev.yowyob.com`) et
`YOWAUTH_REDIRECT_URI` (`http://localhost:3000/auth/callback` en local). L'identifiant et la clé du web
sont ceux que nous avons déjà (`KERNEL_CLIENT_ID`, `KERNEL_API_KEY`).

## Environnement et déclarations (M1)

- **Nos applications sont sur le Kernel de développement** : `KERNEL_BASE_URL=https://kernel-core-dev.yowyob.com`
  et `YOWAUTH_URL=https://auth-dev.yowyob.com` (vérifié le 25/12/2026 ; le Kernel de production refuse nos
  clés). L'émetteur des jetons reste `kernel-core`.
- **L'adresse de retour est déclarée par nous** sur DevStarter, pour l'application
  `teaching-education-web-…`. La comparaison est exacte ; `http` n'est accepté que pour `localhost`.

## Pièges

- Cookie de départ en `SameSite=Strict` : le retour depuis YowAuth le perd. Il faut `Lax`.
- Adresse de retour non déclarée : YowAuth affiche une erreur au lieu de revenir sur le web.
- Changer d'organisation dans le web doit donner **de nouveaux jetons** (`POST /api/auth/switch-context`
  ou `/api/auth/sso/start?prompt=select_account`). Le Kernel lit le contexte dans le jeton signé, pas
  dans un en-tête.
- L'ancien passage `/api/handoff` va disparaître : ne pas l'utiliser.
