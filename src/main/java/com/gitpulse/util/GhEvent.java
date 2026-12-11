package com.gitpulse.util;

import com.gitpulse.Schema;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.zip.GZIPInputStream;

/**
 * Un événement GH Archive, réduit aux 6 champs utiles de l'étude 5V :
 * id, type, actor.login, repo.id, repo.name, created_at.
 *
 * <p>Pourquoi un parseur JSON et pas une regex ?
 * Les champs ne sont pas à une position fixe et le même nom de clé existe à
 * plusieurs niveaux. Un PullRequestEvent contient par exemple
 * {@code payload.pull_request.created_at} (date de création de la PR, parfois
 * vieille de plusieurs jours) AVANT le {@code created_at} de la racine
 * (date de l'événement). Une regex du type {@code "created_at":"(...)"} prend la
 * première occurrence, donc la mauvaise. Idem pour {@code "id"}, {@code "login"},
 * {@code "name"}. Le parseur, lui, connaît la profondeur : on ne lit que les clés
 * de niveau racine (et actor/repo), et le {@code payload} est sauté sans être lu.
 *
 * <p>Contrat : {@link #parse(String)} ne lève jamais d'exception non contrôlée.
 * Une ligne invalide lève {@link InvalidEventException} (contrôlée) avec la raison,
 * à compter dans un Counter Hadoop par le mapper ; {@link #tryParse(String)}
 * renvoie {@code null} à la place.
 */
public final class GhEvent {

    private static final JsonFactory FACTORY = new JsonFactory(); // thread-safe, réutilisable

    private final String id;
    private final String type;
    private final String actorLogin;
    private final long repoId;
    private final String repoName;
    private final Instant createdAt;
    private final String createdAtRaw;

    private GhEvent(String id, String type, String actorLogin,
                    long repoId, String repoName, Instant createdAt, String createdAtRaw) {
        this.id = id;
        this.type = type;
        this.actorLogin = actorLogin;
        this.repoId = repoId;
        this.repoName = repoName;
        this.createdAt = createdAt;
        this.createdAtRaw = createdAtRaw;
    }

    public String getId()          { return id; }
    public String getType()        { return type; }
    public String getActorLogin()  { return actorLogin; }
    public long getRepoId()        { return repoId; }
    public String getRepoName()    { return repoName; }
    /** created_at de la RACINE de l'événement (UTC). */
    public Instant getCreatedAt()  { return createdAt; }

    /** Compte automatisé : login finissant par « [bot] » (cf. énoncé). */
    public boolean isBot() { return actorLogin.endsWith("[bot]"); }

    /** Heure UTC « yyyyMMddHH » (ex. 2025101510), via Schema : même définition que les clés HBase. */
    public String getHour() { return Schema.hourOfCreatedAt(createdAtRaw); }

    /** created_at tel que publié (chaîne ISO), pour recopie sans perte. */
    public String getCreatedAtRaw() { return createdAtRaw; }

    @Override
    public String toString() {
        return id + "\t" + type + "\t" + actorLogin + "\t" + repoId + "\t" + repoName + "\t" + createdAtRaw;
    }

    /** Ligne invalide : la raison permet de ventiler les compteurs (JSON cassé, champ manquant…). */
    public static final class InvalidEventException extends Exception {
        private static final long serialVersionUID = 1L;
        public InvalidEventException(String reason) { super(reason); }
        public InvalidEventException(String reason, Throwable cause) { super(reason, cause); }
    }

    /** Version « jamais d'exception » : renvoie null si la ligne est invalide. */
    public static GhEvent tryParse(String line) {
        try {
            return parse(line);
        } catch (InvalidEventException e) {
            return null;
        }
    }

    /**
     * Extrait les 6 champs d'une ligne JSON Lines.
     *
     * @throws InvalidEventException si la ligne est vide, n'est pas un objet JSON valide,
     *         ou si l'un des 6 champs manque / est mal typé.
     */
    public static GhEvent parse(String line) throws InvalidEventException {
        if (line == null || line.trim().isEmpty()) {
            throw new InvalidEventException("ligne vide");
        }
        String id = null, type = null, login = null, repoName = null, createdRaw = null;
        Long repoId = null;

        try (JsonParser p = FACTORY.createParser(line)) {
            if (p.nextToken() != JsonToken.START_OBJECT) {
                throw new InvalidEventException("la ligne n'est pas un objet JSON");
            }
            while (p.nextToken() == JsonToken.FIELD_NAME) {
                String key = p.getCurrentName();
                JsonToken v = p.nextToken();            // positionne sur la valeur
                switch (key) {
                    case "id":         id = scalarText(v, p); break;
                    case "type":       type = scalarText(v, p); break;
                    case "created_at": createdRaw = scalarText(v, p); break;
                    case "actor":      // objet : on ne retient que login
                        if (v == JsonToken.START_OBJECT) {
                            while (p.nextToken() == JsonToken.FIELD_NAME) {
                                String k = p.getCurrentName();
                                JsonToken t = p.nextToken();
                                if ("login".equals(k)) login = scalarText(t, p); else p.skipChildren();
                            }
                        } else p.skipChildren();
                        break;
                    case "repo":       // objet : id + name
                        if (v == JsonToken.START_OBJECT) {
                            while (p.nextToken() == JsonToken.FIELD_NAME) {
                                String k = p.getCurrentName();
                                JsonToken t = p.nextToken();
                                if ("id".equals(k)) {
                                    String s = scalarText(t, p);
                                    repoId = (s == null) ? null : Long.valueOf(s.trim());
                                } else if ("name".equals(k)) repoName = scalarText(t, p);
                                else p.skipChildren();
                            }
                        } else p.skipChildren();
                        break;
                    default:           // payload, public, org… : sautés sans être lus
                        p.skipChildren();
                }
            }
            if (p.currentToken() != JsonToken.END_OBJECT) {
                throw new InvalidEventException("JSON tronqué");
            }
            if (p.nextToken() != null) {
                throw new InvalidEventException("texte après l'objet JSON");
            }
        } catch (InvalidEventException e) {
            throw e;
        } catch (IOException e) {               // JsonParseException hérite d'IOException
            String m = String.valueOf(e.getMessage());
            int nl = m.indexOf('\n');
            throw new InvalidEventException("JSON invalide : " + (nl >= 0 ? m.substring(0, nl) : m), e);
        } catch (NumberFormatException e) {
            throw new InvalidEventException("repo.id non numérique", e);
        } catch (RuntimeException e) {          // filet de sécurité : jamais plantant
            throw new InvalidEventException("erreur inattendue : " + e, e);
        }

        requirePresent("id", id);
        requirePresent("type", type);
        requirePresent("actor.login", login);
        requirePresent("repo.name", repoName);
        requirePresent("created_at", createdRaw);
        if (repoId == null) throw new InvalidEventException("champ manquant : repo.id");

        Instant ts;
        try {
            ts = Instant.parse(createdRaw);
        } catch (RuntimeException e) {
            throw new InvalidEventException("created_at illisible : " + createdRaw, e);
        }
        return new GhEvent(id, type, login, repoId, repoName, ts, createdRaw);
    }

    /** Texte d'une valeur scalaire (chaîne ou nombre) ; null si JSON null ; erreur si objet/tableau. */
    private static String scalarText(JsonToken t, JsonParser p) throws IOException, InvalidEventException {
        switch (t) {
            case VALUE_STRING:
            case VALUE_NUMBER_INT:
                return p.getText();
            case VALUE_NULL:
                return null;
            default:
                p.skipChildren();
                throw new InvalidEventException("type JSON inattendu pour un champ scalaire");
        }
    }

    private static void requirePresent(String name, String v) throws InvalidEventException {
        if (v == null || v.isEmpty()) throw new InvalidEventException("champ manquant : " + name);
    }

    /**
     * Outil de vérification : {@code java com.gitpulse.util.GhEvent fichier.json[.gz] [N]} affiche les N premières
     * lignes valides en TSV (id, type, login, repo.id, repo.name, created_at) ; les lignes
     * invalides vont sur stderr. Sert à comparer avec un parseur indépendant (voir scripts/).
     */
    public static void main(String[] args) throws IOException {
        int max = args.length > 1 ? Integer.parseInt(args[1]) : Integer.MAX_VALUE;
        InputStream in = new java.io.FileInputStream(args[0]);
        if (args[0].endsWith(".gz")) in = new GZIPInputStream(in);
        java.io.PrintStream out = new java.io.PrintStream(System.out, false, "UTF-8");
        java.io.PrintStream err = new java.io.PrintStream(System.err, true, "UTF-8");
        int ok = 0, bad = 0;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            int n = 0;
            while ((line = r.readLine()) != null && n++ < max) {
                try {
                    out.println(parse(line));
                    ok++;
                } catch (InvalidEventException e) {
                    bad++;
                    err.println("INVALIDE ligne " + n + " : " + e.getMessage());
                }
            }
        }
        out.flush();
        err.println("valides=" + ok + " invalides=" + bad);
    }
}
