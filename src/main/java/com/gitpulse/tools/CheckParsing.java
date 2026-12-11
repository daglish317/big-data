package com.gitpulse.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gitpulse.util.GhEvent;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

/**
 * Valide GhEvent (parseur en flux) sur les N premieres lignes d'un fichier horaire reel.
 *
 * Reference independante : lecture arborescente (readTree) puis acces direct aux champs
 * de la RACINE. Pour chaque ligne valide on compare les 6 champs un par un.
 * On mesure aussi combien de lignes une regex naive sur "created_at" aurait faussees
 * (preuve chiffree pour le rapport : pourquoi un parseur plutot qu'une regex).
 *
 * Usage : CheckParsing <fichier.json[.gz]> [N=100]
 */
public final class CheckParsing {

    private static final Pattern NAIVE_CREATED = Pattern.compile("\"created_at\":\"([^\"]+)\"");

    public static void main(String[] args) throws Exception {
        String path = args[0];
        int max = args.length > 1 ? Integer.parseInt(args[1]) : 100;
        ObjectMapper om = new ObjectMapper();

        int lues = 0, valides = 0, invalides = 0, ecartsChamps = 0, regexFausses = 0, payloadAvant = 0;

        InputStream in = new FileInputStream(path);
        if (path.endsWith(".gz")) in = new GZIPInputStream(in);
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while (lues < max && (line = r.readLine()) != null) {
                lues++;
                GhEvent e = GhEvent.tryParse(line);
                if (e == null) { invalides++; continue; }
                valides++;

                JsonNode root = om.readTree(line);
                String[] exp = {
                    root.get("id").asText(), root.get("type").asText(),
                    root.get("actor").get("login").asText(),
                    String.valueOf(root.get("repo").get("id").asLong()),
                    root.get("repo").get("name").asText(),
                    root.get("created_at").asText()
                };
                String[] got = {
                    e.getId(), e.getType(), e.getActorLogin(),
                    String.valueOf(e.getRepoId()), e.getRepoName(), e.getCreatedAtRaw()
                };
                String[] noms = {"id", "type", "actor.login", "repo.id", "repo.name", "created_at"};
                for (int i = 0; i < 6; i++) {
                    if (!exp[i].equals(got[i])) {
                        ecartsChamps++;
                        System.out.println("ECART ligne " + lues + " " + noms[i]
                                + " attendu=" + exp[i] + " obtenu=" + got[i]);
                    }
                }

                Matcher m = NAIVE_CREATED.matcher(line);
                if (m.find() && !m.group(1).equals(exp[5])) regexFausses++;
                if (line.indexOf("\"created_at\"") != line.lastIndexOf("\"created_at\"")) payloadAvant++;
            }
        }

        System.out.println("lignes lues          : " + lues);
        System.out.println("valides / invalides  : " + valides + " / " + invalides);
        System.out.println("ecarts sur 6 champs  : " + ecartsChamps + "  (attendu : 0)");
        System.out.println("lignes avec plusieurs created_at : " + payloadAvant);
        System.out.println("regex naive (1re occurrence) fausse sur : " + regexFausses + " ligne(s)");
        if (ecartsChamps > 0) { System.out.println("ECHEC"); System.exit(1); }
        System.out.println("PARSING CONFORME");
    }
}
