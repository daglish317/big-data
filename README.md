# GitPulse — Observatoire des tendances GitHub (Sujet B)

Chaîne de traitement Hadoop/HBase qui calcule, pour chaque heure, le Top 10 des dépôts
GitHub dont le nombre d'étoiles progresse le plus, et l'activité heure par heure de tout dépôt.

## Prérequis
- Docker Desktop, **4 Go de RAM alloués** (mode dev) ou 6-8 Go (mode démo 2 nœuds)
- Git
- Aucune archive binaire à télécharger : le Dockerfile récupère Hadoop 3.4.3 et HBase 2.6.7
  depuis les serveurs Apache et vérifie leur empreinte SHA-512.

## Installation (nouveau membre)
```bash
git clone <URL_DU_DEPOT>
cd gitpulse
docker compose build          # 1er build : 60-90 min (téléchargement des binaires)
docker compose up -d
docker compose ps
docker exec client bash /workspace/scripts/init-hdfs.sh