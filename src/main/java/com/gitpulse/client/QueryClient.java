package com.gitpulse.client;

import com.gitpulse.Schema;
import org.apache.hadoop.conf.Configuration;
import org.apache.hadoop.hbase.HBaseConfiguration;
import org.apache.hadoop.hbase.TableName;
import org.apache.hadoop.hbase.client.*;
import org.apache.hadoop.hbase.util.Bytes;

/**
 * Emplacement de M6.
 *
 * CLI FIGEE :
 *   QueryClient top <yyyyMMddHH>
 *   QueryClient repo <nom> [heureDebut] [heureFin]
 *
 * CONTRAINTE TP : lecture < 1 s. Afficher la latence MESUREE a chaque requete.
 *
 * IMPORTANT : la cle est nom#id#heure. L'id etant entre le nom et l'heure, une
 * plage horaire N'EST PAS un scan contigu : balayer le prefixe nom# puis filtrer
 * les heures cote client (au plus 3 ids x 24 h = 72 lignes, negligeable).
 *
 * CAS DEGRADES : heure non traitee ou depot inconnu -> message clair, pas d'exception.
 *
 * RECETTE : Top 10 en < 1 s (reference : get de smoke test = 0,095 s).
 */
public final class QueryClient {

    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            System.err.println("usage: QueryClient top <heure> | repo <nom> [debut] [fin]");
            System.exit(2);
        }
        Configuration conf = HBaseConfiguration.create();

        try (Connection conn = ConnectionFactory.createConnection(conf)) {
            long t0 = System.nanoTime();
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
                    System.exit(2);
            }
            System.out.printf("latence : %.3f s%n", (System.nanoTime() - t0) / 1e9);
        }
    }

    private static void top(Connection conn, String heure) throws Exception {
        // TODO M6 : Scan sur Schema.TABLE_TOP_HOURLY
        //   scan.setRowPrefixFilter(Bytes.toBytes(Schema.topPrefix(heure)))
        //   scan.setLimit(10)
        //   lire CF_TOP : Q_NAME, Q_ID, Q_TOP_S, Q_TOP_A
        //   afficher rang, depot, etoiles, activite
        //   si aucun resultat : "heure non traitee : <heure>"
    }

    private static void repo(Connection conn, String nom, String debut, String fin) throws Exception {
        // TODO M6 : Scan sur Schema.TABLE_REPO_HOURLY
        //   scan.setRowPrefixFilter(Bytes.toBytes(Schema.repoPrefix(Schema.normalize(nom))))
        //   pour chaque ligne : extraire l'heure (dernier segment apres '#')
        //   si debut/fin fournis, ne garder que debut <= heure <= fin
        //   afficher heure + compteurs non nuls de CF_REPO
        //   si aucun resultat : "depot inconnu : <nom>"
    }
}