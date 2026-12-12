package com.gitpulse.util;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.gitpulse.Schema;

public final class GhEvent {

    public final String id;
    public final String type;
    public final String actorLogin;
    public final long   repoId;
    public final String repoName;
    public final String createdAt;

    private static final JsonFactory FACTORY = new JsonFactory();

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
     * Parse une ligne JSON avec un parseur en flux. On ne lit que les champs du
     * NIVEAU RACINE (profondeur 1) et on saute tout le sous-arbre "payload" :
     * le created_at imbrique dans payload n'est donc jamais vu, quel que soit
     * l'ordre des champs. Une ligne invalide renvoie null, jamais d'exception.
     */
    public static GhEvent parse(String line) {
        if (line == null || line.isEmpty()) return null;
        String id = null, type = null, login = null, repoName = null, createdAt = null;
        long repoId = -1;

        try (JsonParser p = FACTORY.createParser(line)) {
            if (p.nextToken() != JsonToken.START_OBJECT) return null;

            while (p.nextToken() == JsonToken.FIELD_NAME) {
                String field = p.currentName();
                JsonToken t = p.nextToken();            // positionne sur la valeur
                switch (field) {
                    case "id":         id = p.getValueAsString();        break;
                    case "type":       type = p.getValueAsString();      break;
                    case "created_at": createdAt = p.getValueAsString(); break;
                    case "actor":
                        if (t == JsonToken.START_OBJECT) {
                            while (p.nextToken() == JsonToken.FIELD_NAME) {
                                String f = p.currentName();
                                p.nextToken();
                                if ("login".equals(f)) login = p.getValueAsString();
                                else p.skipChildren();
                            }
                        } else p.skipChildren();
                        break;
                    case "repo":
                        if (t == JsonToken.START_OBJECT) {
                            while (p.nextToken() == JsonToken.FIELD_NAME) {
                                String f = p.currentName();
                                p.nextToken();
                                if ("id".equals(f))        repoId = p.getValueAsLong(-1);
                                else if ("name".equals(f)) repoName = p.getValueAsString();
                                else p.skipChildren();
                            }
                        } else p.skipChildren();
                        break;
                    default:
                        p.skipChildren();               // payload, public, org...
                }
            }
        } catch (Exception e) {
            return null;                                // ligne tronquee / invalide
        }

        // 6 champs obligatoires + format de date exploitable par Schema.hourOfCreatedAt
        if (id == null || type == null || login == null || repoName == null
                || createdAt == null || repoId < 0
                || createdAt.length() < 13 || createdAt.charAt(4) != '-') {
            return null;
        }
        return new GhEvent(id, type, login, repoId, repoName, createdAt);
    }

    public boolean isBot()          { return actorLogin != null && actorLogin.endsWith("[bot]"); }
    public String repoNameLower()   { return Schema.normalize(repoName); }
    public String hour()            { return Schema.hourOfCreatedAt(createdAt); }
    public String rowKey()          { return Schema.repoKey(repoNameLower(), repoId, hour()); }
    public byte[] qualifier()       { return Schema.qualifierForType(type); }
    public boolean isStar()         { return "WatchEvent".equals(type); }
}