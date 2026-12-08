package ma.ump.deptinfo.backend.services.ai;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * PGDI2026-105 : petites fonctions de texte partagées par les agents IA (normalisation,
 * mots-clés, troncature sûre et neutralisation des balises utilisées pour délimiter les données).
 */
public final class AiText {

    private static final Set<String> STOP_WORDS = Set.of(
            "avec", "dans", "pour", "plus", "sans", "sous", "vers", "chez", "entre", "leur", "leurs",
            "cette", "votre", "notre", "nous", "vous", "elle", "elles", "sont", "etre", "avoir", "faire",
            "stage", "stagiaire", "projet", "mise", "place", "application", "applications", "etude", "partir",
            "the", "and", "with", "from", "this", "that", "your", "into", "for", "will", "about");

    private AiText() {
    }

    /** Minuscules, sans accents, espaces normalisés. */
    public static String normalize(String text) {
        if (text == null) return "";
        String noAccents = Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return noAccents.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }

    /** Mots significatifs (4 lettres et plus, hors mots vides), sans doublon. */
    public static Set<String> keywords(String text) {
        return Arrays.stream(normalize(text).split("[^a-z0-9+#]+"))
                .filter(w -> w.length() >= 4 || Set.of("ia", "ai", "ml", "web", "api", "iot", "erp", "sql", "bi").contains(w))
                .filter(w -> !STOP_WORDS.contains(w))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** Coupe proprement à max caractères (sur un espace si possible) et ajoute « … ». */
    public static String truncate(String text, int max) {
        if (text == null) return "";
        String clean = text.replaceAll("\\s+", " ").trim();
        if (clean.length() <= max) return clean;
        int cut = clean.lastIndexOf(' ', max - 1);
        return clean.substring(0, cut > max / 2 ? cut : max - 1).trim() + "…";
    }

    /** Comme truncate mais conserve les retours à la ligne (brouillons de réponse, lettres). */
    public static String truncateMultiline(String text, int max) {
        if (text == null) return "";
        String clean = text.replace("\r\n", "\n").replaceAll("[ \\t\\x0B\\f]+", " ")
                .replaceAll(" ?\n ?", "\n").replaceAll("\n{3,}", "\n\n").trim();
        if (clean.length() <= max) return clean;
        return clean.substring(0, max - 1).trim() + "…";
    }

    /**
     * Données externes insérées dans un prompt : on retire les chevrons pour qu'un texte ne puisse
     * pas refermer la balise de délimitation (&lt;donnees&gt;) et se faire passer pour une consigne.
     */
    public static String asData(String text, int max) {
        return truncate(text, max).replace('<', '‹').replace('>', '›');
    }
}
