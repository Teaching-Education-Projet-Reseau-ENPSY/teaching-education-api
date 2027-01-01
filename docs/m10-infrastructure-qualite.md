# M10 — Infrastructure, qualité et protocole réseau (O7)

Ce document rassemble les contrôles d'infrastructure, de sécurité des journaux et le protocole de mesure réseau **figé avant campagne** (objectif O7, étape 3 -> étape 6) sous la responsabilité de **M10**.

---

## 1. Environnements et secrets

| Variable | Rôle | Contrôle |
|---|---|---|
| `KERNEL_BASE_URL` | URL du Kernel Yowyob (`https://kernel-core-dev.yowyob.com`) | Présente |
| `KERNEL_CLIENT_ID` | Identifiant de la `ClientApplication` | Présente |
| `KERNEL_API_KEY` | Clé secrète (jamais dans Git, ni dans `NEXT_PUBLIC_*`) | Ansible Vault / `.env` `0600` |
| `KERNEL_TENANT_ID` | Tenant Yowyob de Teaching/Education | Présente |
| `VENTE_MODE_PAIEMENT` | `SIMULE` (dev/démo) ou `KERNEL` (production) | Obligatoire au démarrage |
| `TEACHING_COMPTES_EXPORTS_SECRET` | Signature des liens d'export temporaires (CU02) | Valeur aléatoire longue en prod |

- **Vérification locale rapide** : `bash scripts/verifier-m10.sh`
- **CI** : les workflows `.github/workflows/ci.yml` (API et Web) exécutent désormais un job `secret-scan` (Gitleaks) en plus du contrat `scripts/check-production-compose.sh`.
- **Fins de ligne** : `.gitattributes` force `LF` sur `*.sh`, `*.yml`, `*.yaml` et `Dockerfile` pour éviter les erreurs sous Linux/WSL2.

---

## 2. Protection des jetons de prévisualisation dans les journaux

Route concernée : `GET /api/public/catalogue/previsualisations/{jeton}` (durée 7 jours).

1. **API (`teaching-education-api`)** : `JournalisationConfiguration` filtre les journaux d'accès HTTP Netty via `AccessLogFactory.createFilter(...)` pour exclure toute URI contenant `/api/public/catalogue/previsualisations` (testé par `JournalisationConfigurationTest`).
2. **Proxy Traefik partagé (serveur de démo)** : Traefik étant géré hors du dépôt, masquer le jeton au niveau du collecteur de logs (Promtail / Vector / Fluent Bit) avant indexation :
   - regex : `(/api/public/catalogue/previsualisations/)[^ ?"]+`
   - remplacement : `$1***`

---

## 3. Sonde Kernel et matrice des capacités

Pour remplir la colonne **« Testé »** de `docs/matrice-kernel.md` (jalon du 29/01/2027) :

```bash
set -a; . ./.env; set +a
KERNEL_SONDE=true mvn -B test -Dtest=SondeCapacitesKernelTest
```

Le rapport en lecture seule est écrit dans `target/sonde-kernel.md` sans jamais exposer `KERNEL_API_KEY`.

---

## 4. Protocole de mesure réseau — Objectif O7 (à figer avant l'étape 6)

### 4.1 Profils réseau simulés (HTTPS actif)

| Profil | Débit | Latence RTT | Perte de paquets | Coupure |
|---|---|---|---|---|
| Référence | `20 Mbit/s` | `30 ms` | `0 %` | — |
| Limité | `1,6 Mbit/s` | `100 ms` | `1 %` | — |
| Dégradé | `0,5 Mbit/s` | `250 ms` | `3 %` | — |
| Coupure | Référence | Référence | `0 %` | `20 s` |

### 4.2 Expériences et métriques

1. **Vidéo** (fixe vs adaptative) : temps de démarrage, taux de rebuffering, octets transférés.
   - `30` sessions par profil, ordre aléatoire, cache froid et cache chaud séparés.
2. **Téléversement** (avec reprise vs redémarrage) : octets retransmis, durée totale, intégrité `SHA-256`.
   - `30` sessions par profil, coupure injectée en milieu de transfert.
3. **Notifications** (reprise par curseur vs sans rattrapage) : pertes, doublons, délai de remise.
4. **Charge** : `200` puis `500` utilisateurs virtuels.
   - `3` campagnes de `10 min` après échauffement ; relever `p50`, `p95`, `p99`, débit et taux d'erreur.
5. **Paiement (séquestre)** : confirmations répétées, coupure réseau après demande, achats concurrents (vérifier absence de double débit et de double droit).

### 4.3 Traçabilité des campagnes

Chaque campagne archive dans un dossier daté (hors Git si volumineux) :
- les données brutes (CSV/JSON),
- la version exacte du commit API et Web (`git rev-parse HEAD`),
- la méthode d'émulation (`tc netem` / proxy) et la configuration matérielle.
