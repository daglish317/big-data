package gitpulse.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * VERSION PROVISOIRE (M3) de la tâche M2 d'Enopa : à REMPLACER par sa version.
 * Elle existe seulement pour que M3 compile et se teste seul.
 *
 * L'API que M3 attend d'un GhEvent :
 *   - GhEvent.parse(String ligne)  -> l'événement, ou null si la ligne est invalide
 *                                     (JSON cassé, champ obligatoire absent) ; ne lève jamais d'exception
 *   - getId(), getType(), getActorLogin(), getRepoId(), getRepoName(), getCreatedAt()
 *
 * Si l'API d'Enopa est différente, seul AggregateMapper/HourAggregator (appel à parse
 * et aux getters) est à adapter.
 *
 * Point important du sujet : created_at est lu au NIVEAU RACINE de l'événement,
 * pas dans le payload (certains payloads contiennent leur propre created_at).
 */
public final class GhEvent {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final String id;
    private final String type;
    private final String actorLogin;
    private final long repoId;
    private final String repoName;
    private final String createdAt;

    private GhEvent(String id, String type, String actorLogin, long repoId,
                    String repoName, String createdAt) {
        this.id = id;
        this.type = type;
        this.actorLogin = actorLogin;
        this.repoId = repoId;
        this.repoName = repoName;
        this.createdAt = createdAt;
    }

    /** @return l'événement, ou null si la ligne est vide, n'est pas du JSON valide ou manque un champ. */
    public static GhEvent parse(String line) {
        if (line == null || line.isEmpty()) {
            return null;
        }
        try {
            JsonNode root = MAPPER.readTree(line);
            if (root == null || !root.isObject()) {
                return null;
            }
            String id = text(root.get("id"));
            String type = text(root.get("type"));
            String login = text(root.path("actor").get("login"));
            String repoName = text(root.path("repo").get("name"));
            String createdAt = text(root.get("created_at"));   // racine, pas payload
            JsonNode repoIdNode = root.path("repo").get("id");
            if (id == null || type == null || login == null || repoName == null
                    || createdAt == null || repoIdNode == null || !repoIdNode.canConvertToLong()) {
                return null;
            }
            return new GhEvent(id, type, login, repoIdNode.asLong(), repoName, createdAt);
        } catch (Exception e) {
            return null;
        }
    }

    private static String text(JsonNode n) {
        if (n == null || n.isNull() || n.isMissingNode()) {
            return null;
        }
        String s = n.asText();
        return s.isEmpty() ? null : s;
    }

    public String getId() { return id; }
    public String getType() { return type; }
    public String getActorLogin() { return actorLogin; }
    public long getRepoId() { return repoId; }
    public String getRepoName() { return repoName; }
    public String getCreatedAt() { return createdAt; }
}
