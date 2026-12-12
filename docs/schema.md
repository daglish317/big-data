# GitPulse — Schéma de données et décisions (référence équipe)

> Document de référence. Chaque membre doit pouvoir expliquer et défendre
> les choix ci-dessous à la soutenance. Ne pas modifier sans accord collectif.

## 1. Objectif et contraintes

| Question à résoudre | Contrainte |
|---|---|
| Top 10 des dépôts qui gagnent le plus d'étoiles, par heure | calcul < 15 min après réception du fichier |
| Activité heure par heure d'un dépôt donné | lecture < 1 s |
| Cluster d'au moins 2 nœuds (6 machines le jour J) | résistance à la perte d'un nœud |

Jour étudié : **2025-10-15** (mercredi, jour ouvré). 24 fichiers horaires, **733,8 Mo** compressés.

## 2. Étude 5V — mesures réelles

Échantillon : heures **10** et **20** UTC, soit **283 727 événements**.

| V | Mesure | Valeur |
|---|---|---|
| Volume | fichier heure 10 | 38 136 442 o compressés → 213 968 551 o décompressés (**5,61×**) |
| Volume | taille moyenne d'un événement | 1 522 octets |
| Vélocité | événements/heure | 140 560 (h10) · 143 167 (h20) → **~39/s** |
| Variété | types d'événements | **16** ; PushEvent **64,8 %**, WatchEvent **2,64 %** |
| Véracité | acteurs robots `[bot]` | **33 827 / 140 560 = 24,07 %** |
| Véracité | robots **parmi les étoiles** | **0** (sur 6 751 étoiles, 2 heures) |
| Véracité | doublons d'`id` d'événement | **0** |
| Véracité | champs obligatoires manquants | **0** |
| Véracité | `created_at` aligné sur l'heure du fichier | **100 %** |
| Valeur | étoiles / dépôts étoilés (h10) | 3 712 / 3 092 → **1,20** par dépôt |
| Valeur | dépôts distincts, toutes activités (h10) | **64 615** ids |
| Valeur | paires (nom, id) distinctes (h10) | **64 648** |
| Valeur | re-stars (même acteur, même dépôt, même heure) | **17** → 0,46 % |
| Valeur | noms portés par plusieurs ids | **77** (suppression/recréation) |
| Valeur | ids portés par plusieurs noms | **33** (renommages) |
| Valeur | dépôt le plus actif (h10) | 1 167 événements = **0,83 %** → pas de skew sévère |

## 3. Tables

### `repo_hourly` — activité horaire par dépôt

Clé : `<nom_minuscule>#<repo_id>#<yyyyMMddHH>`
Exemple : `karpathy/nanochat#1073105947#2025101510`

Famille unique **`m`**. Qualificateurs :

| Code | Type | Code | Type |
|---|---|---|---|
| `s` | WatchEvent (étoiles, dédupliquées) | `f` | ForkEvent |
| `p` | PushEvent | `r` | ReleaseEvent |
| `c` | CreateEvent | `mb` | MemberEvent |
| `d` | DeleteEvent | `cc` | CommitCommentEvent |
| `pr` | PullRequestEvent | `g` | GollumEvent |
| `pv` | PullRequestReviewEvent | `pu` | PublicEvent |
| `pc` | PullRequestReviewCommentEvent | `di` | DiscussionEvent |
| `i` | IssuesEvent | `bot` | événements robots écartés |
| `ic` | IssueCommentEvent | `sr` | étoiles **avant** déduplication |

`sr − s` = nombre de re-stars. La preuve de la déduplication est dans la donnée.

**12 régions**, frontières : `3 6 9 c f i l o r u x`. Encodage `FAST_DIFF`.

### `top_hourly` — Top 10 précalculé

Clé : `<yyyyMMddHH>#<rang 2 chiffres>` → `2025101510#01`
Famille **`t`** : `r` nom d'affichage · `id` identifiant · `s` étoiles gagnées · `a` activité totale.
**1 région** (240 lignes/jour).

## 4. Justifications

| Choix | Fondement mesuré |
|---|---|
| nom en tête de clé | requête par nom = 1 scan de préfixe, aucune table d'index |
| id dans la clé | **77** noms désignent plusieurs dépôts : sans l'id on les fusionnerait |
| nom en minuscules | 1 collision de casse, neutralisée sans perte puisque l'id départage |
| heure en suffixe largeur fixe | tri lexicographique = tri chronologique |
| pas de préfixe temporel | **64 615** valeurs distinctes → aucune région saturée |
| famille unique, nom d'1 caractère | métriques lues ensemble ; la famille est répétée dans chaque cellule |
| 16 qualificateurs | 16 types observés ; colonnes creuses (2,18 événements/dépôt) → coût quasi nul |
| Top 10 précalculé | le calculer à la lecture balayerait **64 648** lignes → violerait < 1 s |
| `Put` de totaux, jamais `Increment` | MapReduce réexécute des tâches → double comptage |
| filtrage des robots dans le mapper | **24 %** du flux ; filtre tôt = moins de shuffle |
| agrégation en mémoire dans le mapper | 140 560 → 64 648 enregistrements (**−54 %** de shuffle) |
| déduplication des étoiles exacte | `.gz` non découpable → **1 mapper = 1 heure complète** |
| `FAST_DIFF` | clés à long préfixe commun ; pur Java, pas de lib native |

## 5. Alternatives écartées

| Alternative | Rejetée parce que |
|---|---|
| clé `nom#heure` sans id | fusionne 77 dépôts distincts |
| clé `id#heure` + index `nom→id` | corrige 33 renommages (0,05 %) mais ajoute une table et un RPC ; id croissant = queue chaude |
| clé `heure#nom` | écritures d'une heure contiguës → une région saturée |
| déduplication par `id` d'événement | 0 doublon mesuré → code inutile |
| salage par hash | inutile : préfixe non monotone à 64 615 cardinalité |
| compression SNAPPY | bibliothèque native absente de l'image de base |
| parsing par regex | le payload précède `created_at` : on extrairait le mauvais champ |

## 6. Limitations assumées

1. **33 dépôts renommés** : leur historique est réparti entre deux noms.
2. **Étoiles = ajouts bruts**, pas variation nette : GH Archive n'enregistre pas les *unstars* (`action=started` à 100 %).
3. Le filtre `[bot]` ne détecte pas toute l'automation (dépôt à 1 167 événements sans suffixe bot). Sans effet sur le classement : ces comptes ne donnent pas d'étoiles.

## 7. Critères de recette (heure 2025-10-15-10)

| Étape | Valeur attendue |
|---|---|
| événements lus | 140 560 |
| robots écartés | 33 827 |
| étoiles brutes → dédupliquées | 3 712 → **3 695** |
| lignes dans `repo_hourly` | **64 648** |
| rang `2025101510#01` | **karpathy/nanochat** |
| latence de lecture du Top 10 | **< 1 s** |

## 8. Règles non négociables

1. `Schema.java` est le contrat : aucune modification sans accord.
2. La zone brute HDFS est **immuable** : le filtrage se fait à la lecture.
3. Écritures **idempotentes** : `Put` de totaux calculés.
4. Une ligne par couple (nom, id), même si tous ses événements sont des robots.