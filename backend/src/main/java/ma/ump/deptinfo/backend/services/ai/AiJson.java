package ma.ump.deptinfo.backend.services.ai;

import org.springframework.boot.json.JsonParser;
import org.springframework.boot.json.JsonParserFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * PGDI2026-105 : lecture tolérante de la réponse JSON demandée au modèle.
 * Les LLM entourent parfois le JSON de ```json … ``` ou d'une phrase : on extrait le premier objet.
 */
public final class AiJson {

    private static final JsonParser PARSER = JsonParserFactory.getJsonParser();

    private AiJson() {
    }

    public static Optional<Map<String, Object>> parseObject(String raw) {
        if (raw == null) return Optional.empty();
        int start = raw.indexOf('{');
        int end = raw.lastIndexOf('}');
        if (start < 0 || end <= start) return Optional.empty();
        try {
            return Optional.of(PARSER.parseMap(raw.substring(start, end + 1)));
        } catch (RuntimeException ex) {
            return Optional.empty();
        }
    }

    public static String string(Map<String, Object> map, String key, int max) {
        Object value = map.get(key);
        if (value == null) return "";
        return AiText.truncate(String.valueOf(value), max);
    }

    /** Texte long dont on garde la mise en forme (paragraphes). */
    public static String text(Map<String, Object> map, String key, int max) {
        Object value = map.get(key);
        if (value == null) return "";
        return AiText.truncateMultiline(String.valueOf(value), max);
    }

    /** Liste de textes non vides (au plus maxItems éléments de maxLength caractères). */
    public static List<String> strings(Map<String, Object> map, String key, int maxItems, int maxLength) {
        List<String> result = new ArrayList<>();
        Object value = map.get(key);
        if (value instanceof List<?> list) {
            for (Object item : list) {
                if (item == null) continue;
                String text = AiText.truncate(String.valueOf(item), maxLength);
                if (!text.isBlank()) result.add(text);
                if (result.size() >= maxItems) break;
            }
        } else if (value instanceof String text && !text.isBlank()) {
            result.add(AiText.truncate(text, maxLength));
        }
        return result;
    }

    public static Integer integer(Map<String, Object> map, String key) {
        Object value = map.get(key);
        if (value instanceof Number n) return n.intValue();
        if (value instanceof String s) {
            try {
                return (int) Math.round(Double.parseDouble(s.replaceAll("[^0-9.\\-]", "")));
            } catch (NumberFormatException ex) {
                return null;
            }
        }
        return null;
    }

    public static Long id(Object value) {
        if (value instanceof Number n) return n.longValue();
        if (value instanceof String s) {
            try {
                return Long.parseLong(s.trim());
            } catch (NumberFormatException ex) {
                return null;
            }
        }
        return null;
    }
}
