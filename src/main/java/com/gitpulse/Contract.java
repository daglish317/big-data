package com.gitpulse;

import java.util.Arrays;

/**
 * Conventions entre jobs. Complement de Schema (layout HBase).
 * NE PAS MODIFIER sans accord collectif.
 */
public final class Contract {

    private Contract() {}

    // ---- Compteurs Hadoop ---------------------------------------------------
    public static final String COUNTER_GROUP   = "GitPulse";
    public static final String C_EVENTS_READ   = "EVENTS_READ";
    public static final String C_BOT_EVENTS    = "BOT_EVENTS";
    public static final String C_STARS_RAW     = "STARS_RAW";
    public static final String C_STARS_DEDUP   = "STARS_DEDUP";
    public static final String C_BAD_LINES     = "BAD_LINES";
    public static final String C_ROWS_EMITTED  = "ROWS_EMITTED";
    public static final String C_HOUR_MISMATCH = "HOUR_MISMATCH";

    // ---- Ordre canonique des compteurs -------------------------------------
    public static final byte[][] QUALIFIERS = {
        Schema.Q_STARS, Schema.Q_PUSH, Schema.Q_CREATE, Schema.Q_DELETE,
        Schema.Q_PR, Schema.Q_REVIEW, Schema.Q_REV_COMM, Schema.Q_ISSUES,
        Schema.Q_ISS_COMM, Schema.Q_FORK, Schema.Q_RELEASE, Schema.Q_MEMBER,
        Schema.Q_COMMIT_COMM, Schema.Q_GOLLUM, Schema.Q_PUBLIC, Schema.Q_DISCUSSION,
        Schema.Q_BOT, Schema.Q_STARS_RAW
    };
    public static final int N = QUALIFIERS.length;

    public static int indexOf(byte[] q) {
        for (int i = 0; i < N; i++) {
            if (Arrays.equals(QUALIFIERS[i], q)) return i;
        }
        return -1;
    }

    public static String encode(long[] v) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < N; i++) {
            if (i > 0) sb.append(',');
            sb.append(v[i]);
        }
        return sb.toString();
    }

    public static long[] decode(String s) {
        String[] p = s.split(",");
        long[] v = new long[N];
        for (int i = 0; i < N && i < p.length; i++) v[i] = Long.parseLong(p[i]);
        return v;
    }

    public static void addInto(long[] target, long[] src) {
        for (int i = 0; i < N; i++) target[i] += src[i];
    }

    // ---- Valeur du shuffle : "<vecteurCSV>\t<nomAffichage>" -----------------
    // Le nom d'affichage doit voyager : la rowKey est en minuscules et ne permet
    // pas de retrouver la casse d'origine exigee par top_hourly:t:r.
    public static String value(long[] v, String displayName) {
        return encode(v) + "\t" + displayName;
    }

    public static long[] vectorOf(String value) {
        return decode(value.substring(0, value.indexOf('\t')));
    }

    public static String displayOf(String value) {
        return value.substring(value.indexOf('\t') + 1);
    }

    // ---- Staging (M4 -> M5) : stars \t nomAffichage \t repoId \t activite ----
    public static String stagingLine(long stars, String displayName, long repoId, long activity) {
        return stars + "\t" + displayName + "\t" + repoId + "\t" + activity;
    }

    public static String[] parseStaging(String line) {
        return line.split("\t");
    }

    /** "2025-10-15-3.json.gz" -> "2025101503" (heure non paddingee dans l'URL). */
    public static String hourFromFileName(String path) {
        String base = path.substring(path.lastIndexOf('/') + 1).replace(".json.gz", "");
        String[] p = base.split("-");
        return p[0] + p[1] + p[2] + String.format("%02d", Integer.parseInt(p[3]));
    }
}