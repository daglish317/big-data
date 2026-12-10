package com.gitpulse.tools;

import com.gitpulse.Schema;
import org.apache.hadoop.conf.Configuration;
import org.apache.hadoop.hbase.HBaseConfiguration;
import org.apache.hadoop.hbase.TableName;
import org.apache.hadoop.hbase.client.*;
import org.apache.hadoop.hbase.util.Bytes;

import java.nio.charset.StandardCharsets;

/**
 * Verifie que les tables reelles correspondent au contrat Schema.
 * Sert aussi d'exemple de connexion HBase pour toute l'equipe.
 */
public final class CheckSchema {

    public static void main(String[] args) throws Exception {
        Configuration conf = HBaseConfiguration.create();
        int erreurs = 0;

        try (Connection conn = ConnectionFactory.createConnection(conf);
             Admin admin = conn.getAdmin()) {
            erreurs += check(admin, Schema.TABLE_REPO_HOURLY, Schema.CF_REPO, 12);
            erreurs += check(admin, Schema.TABLE_TOP_HOURLY,  Schema.CF_TOP,   1);
        }

        System.out.println("--- exemples de cles ---");
        System.out.println("repo  : " + Schema.repoKey(
                Schema.normalize("Karpathy/NanoChat"), 1073105947L, "2025101510"));
        System.out.println("top   : " + Schema.topKey("2025101510", 1));
        System.out.println("heure : " + Schema.hourOfCreatedAt("2025-10-15T10:00:01Z"));

        if (erreurs > 0) {
            System.out.println("ECHEC : " + erreurs + " anomalie(s)");
            System.exit(1);
        }
        System.out.println("SCHEMA CONFORME");
    }

    private static int check(Admin admin, String table, byte[] cf, int attendu) throws Exception {
        TableName tn = TableName.valueOf(table);
        String fam = Bytes.toString(cf);

        if (!admin.tableExists(tn)) {
            System.out.println("[KO] table absente : " + table);
            return 1;
        }

        TableDescriptor d = admin.getDescriptor(tn);

        boolean trouve = false;
        StringBuilder vues = new StringBuilder();
        for (ColumnFamilyDescriptor cfd : d.getColumnFamilies()) {
            if (vues.length() > 0) vues.append(",");
            vues.append(Bytes.toString(cfd.getName()));
            if (Bytes.equals(cfd.getName(), cf)) trouve = true;
        }

        if (!trouve) {
            System.out.println("[KO] " + table + " : famille '" + fam
                    + "' absente (presentes : " + vues + ")");
            return 1;
        }

        int n = admin.getRegions(tn).size();
        System.out.println("[" + (n == attendu ? "OK" : "KO") + "] " + table
                + " : famille " + fam + ", " + n + " regions (attendu " + attendu + ")");
        return (n == attendu) ? 0 : 1;
    }
}