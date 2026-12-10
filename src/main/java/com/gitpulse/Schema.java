package com.gitpulse;

import java.nio.charset.StandardCharsets;

/**
 * CONTRAT DE SCHEMA HBase — reference unique de l'equipe GitPulse.
 * NE PAS MODIFIER sans accord : c'est ce qui garantit que les contributions fusionnent.
 */
public final class Schema {

    private Schema() {}

    // ================== Tables =============================================
    public static final String TABLE_REPO_HOURLY = "repo_hourly";
    public static final String TABLE_TOP_HOURLY  = "top_hourly";

    // ================== Familles de colonnes ==============================
    public static final byte[] CF_REPO = b("m");
    public static final byte[] CF_TOP  = b("t");

    // ================== Compteurs par type d'evenement ====================
    public static final byte[] Q_STARS      = b("s");
    public static final byte[] Q_PUSH       = b("p");
    public static final byte[] Q_CREATE     = b("c");
    public static final byte[] Q_DELETE     = b("d");
    public static final byte[] Q_PR         = b("pr");
    public static final byte[] Q_REVIEW     = b("pv");
    public static final byte[] Q_REV_COMM   = b("pc");
    public static final byte[] Q_ISSUES     = b("i");
    public static final byte[] Q_ISS_COMM   = b("ic");
    public static final byte[] Q_FORK       = b("f");
    public static final byte[] Q_RELEASE    = b("r");
    public static final byte[] Q_MEMBER     = b("mb");
    public static final byte[] Q_COMMIT_COMM= b("cc");
    public static final byte[] Q_GOLLUM     = b("g");
    public static final byte[] Q_PUBLIC     = b("pu");
    public static final byte[] Q_DISCUSSION = b("di");

    // ================== Audit =============================================
    public static final byte[] Q_BOT       = b("bot");
    public static final byte[] Q_STARS_RAW = b("sr");

    // ================== top_hourly ========================================
    public static final byte[] Q_NAME  = b("r");
    public static final byte[] Q_ID    = b("id");
    public static final byte[] Q_TOP_S = b("s");
    public static final byte[] Q_TOP_A = b("a");

    // ================== Cles ==============================================
    public static String repoKey(String ownerRepoLower, long repoId, String yyyyMMddHH) {
        return ownerRepoLower + "#" + repoId + "#" + yyyyMMddHH;
    }

    public static String repoPrefix(String ownerRepoLower) {
        return ownerRepoLower + "#";
    }

    public static String topKey(String yyyyMMddHH, int rank) {
        return yyyyMMddHH + "#" + String.format("%02d", rank);
    }

    public static String topPrefix(String yyyyMMddHH) {
        return yyyyMMddHH + "#";
    }

    // ================== Helpers ===========================================
    /** "2025-10-15T10:00:01Z" -> "2025101510" */
    public static String hourOfCreatedAt(String createdAt) {
        return createdAt.substring(0, 4)
             + createdAt.substring(5, 7)
             + createdAt.substring(8, 10)
             + createdAt.substring(11, 13);
    }

    public static String normalize(String ownerRepo) {
        return ownerRepo.toLowerCase();
    }

    /** Type GH Archive -> qualificateur, ou null si inconnu. */
    public static byte[] qualifierForType(String type) {
        switch (type) {
            case "WatchEvent":                   return Q_STARS;
            case "PushEvent":                    return Q_PUSH;
            case "CreateEvent":                  return Q_CREATE;
            case "DeleteEvent":                  return Q_DELETE;
            case "PullRequestEvent":             return Q_PR;
            case "PullRequestReviewEvent":       return Q_REVIEW;
            case "PullRequestReviewCommentEvent":return Q_REV_COMM;
            case "IssuesEvent":                  return Q_ISSUES;
            case "IssueCommentEvent":            return Q_ISS_COMM;
            case "ForkEvent":                    return Q_FORK;
            case "ReleaseEvent":                 return Q_RELEASE;
            case "MemberEvent":                  return Q_MEMBER;
            case "CommitCommentEvent":           return Q_COMMIT_COMM;
            case "GollumEvent":                  return Q_GOLLUM;
            case "PublicEvent":                  return Q_PUBLIC;
            case "DiscussionEvent":              return Q_DISCUSSION;
            default:                             return null;
        }
    }

    private static byte[] b(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }
}