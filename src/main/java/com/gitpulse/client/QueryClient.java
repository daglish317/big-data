package com.gitpulse.client;

import com.gitpulse.Schema;
import org.apache.hadoop.conf.Configuration;
import org.apache.hadoop.hbase.CellUtil;
import org.apache.hadoop.hbase.HBaseConfiguration;
import org.apache.hadoop.hbase.TableName;
import org.apache.hadoop.hbase.Cell;
import org.apache.hadoop.hbase.client.*;
import org.apache.hadoop.hbase.util.Bytes;

import java.util.TreeMap;

/**
 * CLI :  QueryClient top <yyyyMMddHH>
 *        QueryClient repo <nom> [heureDebut] [heureFin]
 * La latence est mesuree DANS la JVM (connexion + requete), pas le demarrage de `hbase`.
 */
public final class QueryClient {

    public static void main(String[] args) {
        if (args.length < 2) {
            System.err.println("usage: QueryClient top <heure> | repo <nom> [debut] [fin]");
            System.exit(2);
        }
        int code = 0;
        Configuration conf = HBaseConfiguration.create();
        long t0 = System.nanoTime();
        try (Connection conn = ConnectionFactory.createConnection(conf)) {
            long t1 = System.nanoTime();
            switch (args[0]) {
                case "top":
                    top(conn, args[1]);
                    break;
                case "repo":
                    repo(conn, args[1],
                         args.length > 2 ? args[2] : null,
                         args.length > 3 ? args[3] : null);
                    break;
                default:
                    System.err.println("commande inconnue : " + args[0]);
                    code = 2;
            }
            long t2 = System.nanoTime();
            System.out.printf("latence : %.3f s  (connexion %.3f s + requete %.3f s)%n",
                    (t2 - t0) / 1e9, (t1 - t0) / 1e9, (t2 - t1) / 1e9);
        } catch (Exception e) {
            System.err.println("HBase indisponible ou erreur de lecture : " + e.getMessage());
            code = 1;
        }
        System.exit(code);
    }

    private static boolean heureValide(String h) {
        return h != null && h.matches("\\d{10}");
    }

    private static void top(Connection conn, String heure) throws Exception {
        if (!heureValide(heure)) {
            System.out.println("heure invalide : format attendu yyyyMMddHH (ex. 2025101510)");
            return;
        }
        try (Table t = conn.getTable(TableName.valueOf(Schema.TABLE_TOP_HOURLY))) {
            Scan scan = new Scan();
            scan.setRowPrefixFilter(Bytes.toBytes(Schema.topPrefix(heure)));
            scan.setLimit(10);
            scan.setCaching(10);

            int n = 0;
            try (ResultScanner rs = t.getScanner(scan)) {
                for (Result r : rs) {
                    String row = Bytes.toString(r.getRow());
                    String rang = row.substring(row.indexOf('#') + 1);
                    System.out.printf("%s  %-45s etoiles=%s  activite=%s%n",
                            rang,
                            Bytes.toString(r.getValue(Schema.CF_TOP, Schema.Q_NAME)),
                            Bytes.toString(r.getValue(Schema.CF_TOP, Schema.Q_TOP_S)),
                            Bytes.toString(r.getValue(Schema.CF_TOP, Schema.Q_TOP_A)));
                    n++;
                }
            }
            if (n == 0) System.out.println("heure non traitee : " + heure);
        }
    }

    private static void repo(Connection conn, String nom, String debut, String fin) throws Exception {
        if ((debut != null && !heureValide(debut)) || (fin != null && !heureValide(fin))) {
            System.out.println("heures invalides : format attendu yyyyMMddHH");
            return;
        }
        // cle = nom#id#heure : l'id s'intercale, donc scan du prefixe nom# puis filtre client
        TreeMap<String, String> lignes = new TreeMap<>();   // tri : heure puis id
        try (Table t = conn.getTable(TableName.valueOf(Schema.TABLE_REPO_HOURLY))) {
            Scan scan = new Scan();
            scan.setRowPrefixFilter(Bytes.toBytes(Schema.repoPrefix(Schema.normalize(nom))));

            try (ResultScanner rs = t.getScanner(scan)) {
                for (Result r : rs) {
                    String row = Bytes.toString(r.getRow());
                    int last = row.lastIndexOf('#');
                    int prev = row.lastIndexOf('#', last - 1);
                    String heure = row.substring(last + 1);
                    String id = row.substring(prev + 1, last);

                    if (debut != null && heure.compareTo(debut) < 0) continue;
                    if (fin != null && heure.compareTo(fin) > 0) continue;

                    StringBuilder sb = new StringBuilder();
                    for (Cell c : r.rawCells()) {
                        String v = Bytes.toString(CellUtil.cloneValue(c));
                        if ("0".equals(v)) continue;
                        sb.append(Bytes.toString(CellUtil.cloneQualifier(c)))
                          .append('=').append(v).append(' ');
                    }
                    lignes.put(heure + "#" + id, heure + "  (id " + id + ")  " + sb.toString().trim());
                }
            }
        }
        if (lignes.isEmpty()) {
            System.out.println("depot inconnu ou sans activite sur la plage : " + nom);
            return;
        }
        lignes.values().forEach(System.out::println);
        System.out.println("(" + lignes.size() + " ligne(s) ; codes : s=etoiles p=push pr=PR i=issues f=fork bot=robots ...)");
    }
}