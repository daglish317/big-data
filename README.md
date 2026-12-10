# GitPulse — Observatoire des tendances GitHub (Sujet B)

Chaîne Hadoop 3.4.3 / HBase 2.6.7 : Top 10 horaire des dépôts GitHub dont les étoiles
progressent le plus, et activité heure par heure de n'importe quel dépôt.

## Prérequis
- Docker Desktop (WSL2), **6 Go de RAM** alloués au minimum (8 Go pour le mode démo)
- Git. Rien d'autre : aucune archive n'est dans le dépôt.

## Installation (nouveau membre)
```bash
git clone https://github.com/daglish317/big-data.git
cd big-data/gitpulse        # adapter selon la racine du dépôt
docker compose build        # télécharge Hadoop + HBase (~900 Mo), reprise automatique
docker compose up -d
docker compose ps           # attendre que tout soit "healthy" (~1-2 min)
docker exec client bash /workspace/scripts/init-hdfs.sh
docker exec client bash /workspace/scripts/check-cluster.sh
```

Si le téléchargement est interrompu : relancer `docker compose build`. Le fichier partiel
est conservé dans un cache Docker et le téléchargement **reprend** où il s'était arrêté.

### Connexion lente : mode hors-ligne
Une seule personne télécharge, puis partage les 2 archives (clé USB, Drive...).
Chacun les dépose dans `vendor/` **avec ces noms exacts** (elles ne sont jamais commitées) :
```
vendor/hadoop-3.4.3.tar.gz
vendor/hbase-2.6.7-hadoop3-bin.tar.gz     # variante "hadoop3" obligatoire
```
Le build les détecte et ne télécharge rien.

## Modes
| Mode | Commande | Conteneurs |
|---|---|---|
| Dev (1 DataNode/NodeManager/RegionServer) | `docker compose up -d` | 9 |
| Démo (2 nœuds de chaque, exigé par le sujet) | `docker compose --profile demo up -d` | 12 |

En mode dev, `dfs.replication=2` avec un seul DataNode affiche des « Under replicated
blocks » : c'est normal, cela disparaît en mode démo.

## Interfaces web
NameNode 9870 · YARN 8088 · HistoryServer 19888 · HBase Master 16010 · RegionServer 16030

## Réinitialiser
```bash
docker compose down        # garde les données
docker compose down -v     # EFFACE HDFS, HBase, ZooKeeper
```