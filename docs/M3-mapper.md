# M3 — Mapper : filtrage et agrégation (Achley)

## Fichiers
| Fichier | Rôle |
|---|---|
| `src/main/java/gitpulse/jobs/AggregateMapper.java` | Le mapper Hadoop (livrable M3) : lit les lignes, émet 1 paire par (dépôt, heure), expose les compteurs |
| `src/main/java/gitpulse/jobs/HourAggregator.java` | La logique (robots, déduplication, agrégation), sans Hadoop : testable seule |
| `src/main/java/gitpulse/util/Metric.java` | Format de la valeur émise = **contrat avec M4** (encodage/décodage) |
| `src/main/java/gitpulse/util/GhEvent.java` | **Version provisoire** de M2 (Enopa) : à remplacer par la sienne |
| `src/main/java/gitpulse/jobs/MapperCheckJob.java` | Job « map seul » pour valider M3 sur YARN sans attendre M4 |
| `src/main/java/gitpulse/jobs/LocalAggregateCheck.java` | Même vérification hors cluster, en quelques secondes |
| `scripts/build.sh` | Compile et produit `target/gitpulse.jar` dans le conteneur `client` |

## Contrat avec M4
- **Clé émise** : `nom#id#heure`, par exemple `karpathy/nanochat#1048261204#2025101510`
  (heure = `AAAAMMJJHH` en UTC, prise dans le `created_at` de la racine).
- **Valeur émise** : texte `s=81,p=3,b=2` (seuls les compteurs non nuls).
  `s` étoiles · `p` push · `f` forks · `r` pull requests · `i` issues · `c` commentaires ·
  `o` autres · `b` événements de robots.
- Le reducer appelle `Metric.decodeInto(valeur, tableau)` pour chaque valeur reçue et somme.
- Un dépôt n'ayant que des robots est quand même émis (`b=10`) : M4 doit écrire une ligne
  pour chaque couple (nom, id).

## Lancer
```bash
docker exec client bash /workspace/scripts/build.sh

# Vérification rapide hors cluster (secondes)
docker exec client bash -c 'hdfs dfs -cat /gitpulse/raw/2025-10-15/2025-10-15-10.json.gz | gunzip \
  | java -cp "/workspace/target/classes:$(hadoop classpath)" gitpulse.jobs.LocalAggregateCheck karpathy/nanochat'

# Vrai job MapReduce sur YARN (compteurs + comparaison à la référence heure 10)
docker exec client hadoop jar /workspace/target/gitpulse.jar gitpulse.jobs.MapperCheckJob \
  /gitpulse/raw/2025-10-15/2025-10-15-10.json.gz /gitpulse/tmp/m3-check --h10
```
Résultat attendu (heure 10) : 140 560 lus · 33 827 robots · 3 712 étoiles brutes · 3 695 dédupliquées.
Les « paires (dépôt, heure) » doivent valoir **64 648**, soit le `count 'repo_hourly'` attendu par M4.

## Décisions de conception
- **Robot** = login qui finit par `[bot]`. Ses événements sont comptés (compteur `ROBOTS`, colonne `b`)
  mais pas ajoutés à l'activité du dépôt. Les étoiles de robots ne sont donc ni « brutes » ni « dédupliquées ».
- **Étoile** = `WatchEvent`. Doublon = même (acteur, dépôt par `repo.id`, heure).
- **Ligne invalide** = JSON illisible, champ obligatoire absent ou `created_at` mal formé :
  comptée dans `LIGNES_INVALIDES`, jamais une exception.
- **Agrégation en mémoire** (« in-mapper combining ») : tout est émis dans `cleanup()`.
  ≈ 65 000 entrées, quelques dizaines de Mo, pour un tas de 410 Mo (`mapred-site.xml`).

## À expliquer à la soutenance
**Pourquoi filtrer avant le shuffle ?** Le shuffle écrit les paires sur disque, les envoie par le réseau
puis les trie. Chaque enregistrement évité en amont économise ces trois coûts. Ici, ~140 000 lignes
deviennent ~65 000 paires, dont les 34 000 événements de robots (24 %) qui ne sont plus que des compteurs.

**Pourquoi la déduplication est-elle exacte ?** Un `.json.gz` n'est pas découpable : Hadoop ne peut pas
le couper en blocs lus par plusieurs mappers, donc **un seul mapper lit toute l'heure**. Son `Set` en mémoire
voit tous les doublons possibles de cette heure. Avec un fichier découpable, deux mappers pourraient
chacun voir une des deux étoiles identiques et les compter toutes les deux.
Limite : un doublon dont les deux étoiles tombent dans deux heures différentes n'est pas détecté.

## Test réalisé
Compilé avec l'API Hadoop (client 3.3.4) et exécuté en mode local sur un fichier `.json.gz` synthétique
de 310 lignes (champs dans les deux ordres, `created_at` piège dans le payload, robots, doublons, 6 lignes
invalides, dépôt 100 % robots) : tous les compteurs correspondent aux valeurs calculées à l'avance.
Les valeurs de l'heure 10 (140 560 / 33 827 / 3 712 / 3 695) restent à confirmer sur le vrai fichier.
