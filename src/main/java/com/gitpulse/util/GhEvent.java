package com.gitpulse.util;

import com.gitpulse.Schema;

/**
 * Un evenement GH Archive, apres extraction des champs utiles.
 *
 * CONTRAT — ce que l'implementation DOIT garantir (issu de l'etude 5V) :
 *  - createdAt est celui du NIVEAU RACINE, jamais celui imbrique dans payload
 *    (mesure : payload precede created_at dans le JSON ; 283727 evenements verifies)
 *  - repoName est la casse d'origine ; repoNameLower() sert a la cle de ligne
 *  - une ligne invalide renvoie null : le job ne doit JAMAIS planter pour une ligne
 *  - les 6 champs sont obligatoires (mesure : 0 champ manquant sur 283727 lignes)
 *
 * Emplacement de M2. Les autres membres codent contre cette API sans la modifier.
 */
public final class GhEvent {

    public final String id;
    public final String type;
    public final String actorLogin;
    public final long   repoId;
    public final String repoName;
    public final String createdAt;

    public GhEvent(String id, String type, String actorLogin,
                   long repoId, String repoName, String createdAt) {
        this.id = id;
        this.type = type;
        this.actorLogin = actorLogin;
        this.repoId = repoId;
        this.repoName = repoName;
        this.createdAt = createdAt;
    }

    /**
     * Parse une ligne JSON. Renvoie null si la ligne est invalide ou incomplete.
     * M2 : utiliser Jackson (deja present dans l'image), pas de regex.
     */
    public static GhEvent parse(String line) {
        // TODO M2 : ObjectMapper.readTree(line), lire les 6 champs au niveau racine,
        //           retourner null en cas d'exception ou de champ absent.
        throw new UnsupportedOperationException("a implementer par M2");
    }

    /** Acteur automatisse declare : suffixe [bot]. */
    public boolean isBot() {
        return actorLogin != null && actorLogin.endsWith("[bot]");
    }

    public String repoNameLower() {
        return Schema.normalize(repoName);
    }

    /** Heure de l'evenement, format yyyyMMddHH, derivee de createdAt racine. */
    public String hour() {
        return Schema.hourOfCreatedAt(createdAt);
    }

    /** Cle de ligne repo_hourly. */
    public String rowKey() {
        return Schema.repoKey(repoNameLower(), repoId, hour());
    }

    /** Qualificateur de comptage, ou null si type inconnu. */
    public byte[] qualifier() {
        return Schema.qualifierForType(type);
    }

    /** Vrai si cet evenement est une etoile. */
    public boolean isStar() {
        return "WatchEvent".equals(type);
    }
}