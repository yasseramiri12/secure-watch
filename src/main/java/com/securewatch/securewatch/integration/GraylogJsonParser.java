package com.securewatch.securewatch.integration;

import com.securewatch.securewatch.exception.GraylogException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Parseur et sérialiseur JSON léger conforme RFC 8259 sans dépendance externe.
 */
public final class GraylogJsonParser {

    private final String texte;
    private int index;

    private GraylogJsonParser(String texte) {
        this.texte = texte;
        this.index = 0;
    }

    public static Map<String, Object> parseObject(String json) {
        if (json == null || json.isBlank()) {
            throw new GraylogException("Réponse JSON Graylog vide.");
        }
        GraylogJsonParser parser = new GraylogJsonParser(json);
        Object racine = parser.lireValeur();
        parser.ignorerEspaces();
        if (parser.index != parser.texte.length()) {
            throw new GraylogException("Caractères inattendus en fin de réponse JSON Graylog.");
        }
        if (!(racine instanceof Map<?, ?> map)) {
            throw new GraylogException("La réponse JSON Graylog doit être un objet.");
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> resultat = (Map<String, Object>) map;
        return resultat;
    }

    public static String toJson(Object valeur) {
        StringBuilder sb = new StringBuilder();
        ecrireJson(valeur, sb);
        return sb.toString();
    }

    private static void ecrireJson(Object valeur, StringBuilder sb) {
        if (valeur == null) {
            sb.append("null");
        } else if (valeur instanceof String texte) {
            sb.append('"').append(escapeJson(texte)).append('"');
        } else if (valeur instanceof Number || valeur instanceof Boolean) {
            sb.append(valeur);
        } else if (valeur instanceof Map<?, ?> map) {
            sb.append('{');
            boolean premier = true;
            for (Map.Entry<?, ?> entree : map.entrySet()) {
                if (!premier) {
                    sb.append(',');
                }
                premier = false;
                sb.append('"').append(escapeJson(String.valueOf(entree.getKey()))).append("\":");
                ecrireJson(entree.getValue(), sb);
            }
            sb.append('}');
        } else if (valeur instanceof Iterable<?> iterable) {
            sb.append('[');
            boolean premier = true;
            for (Object element : iterable) {
                if (!premier) {
                    sb.append(',');
                }
                premier = false;
                ecrireJson(element, sb);
            }
            sb.append(']');
        } else {
            sb.append('"').append(escapeJson(String.valueOf(valeur))).append('"');
        }
    }

    public static String escapeJson(String valeur) {
        if (valeur == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(valeur.length() + 16);
        for (int i = 0; i < valeur.length(); i++) {
            char c = valeur.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }

    private Object lireValeur() {
        ignorerEspaces();
        if (index >= texte.length()) {
            throw new GraylogException("Fin prématurée du JSON Graylog.");
        }
        char c = texte.charAt(index);
        return switch (c) {
            case '{' -> lireObjet();
            case '[' -> lireTableau();
            case '"' -> lireChaine();
            case 't', 'f' -> lireBooleen();
            case 'n' -> lireNull();
            default -> {
                if (c == '-' || (c >= '0' && c <= '9')) {
                    yield lireNombre();
                }
                throw new GraylogException("Jeton JSON invalide à la position " + index + ".");
            }
        };
    }

    private Map<String, Object> lireObjet() {
        consommer('{');
        ignorerEspaces();
        Map<String, Object> map = new LinkedHashMap<>();
        if (regarder('}')) {
            index++;
            return map;
        }
        while (true) {
            ignorerEspaces();
            if (index >= texte.length() || texte.charAt(index) != '"') {
                throw new GraylogException("Clé de propriété JSON attendue à la position " + index + ".");
            }
            String cle = lireChaine();
            ignorerEspaces();
            consommer(':');
            Object valeur = lireValeur();
            map.put(cle, valeur);
            ignorerEspaces();
            if (regarder(',')) {
                index++;
            } else if (regarder('}')) {
                index++;
                return map;
            } else {
                throw new GraylogException("Séparateur ',' ou '}' attendu dans l'objet JSON.");
            }
        }
    }

    private List<Object> lireTableau() {
        consommer('[');
        ignorerEspaces();
        List<Object> liste = new ArrayList<>();
        if (regarder(']')) {
            index++;
            return liste;
        }
        while (true) {
            liste.add(lireValeur());
            ignorerEspaces();
            if (regarder(',')) {
                index++;
            } else if (regarder(']')) {
                index++;
                return liste;
            } else {
                throw new GraylogException("Séparateur ',' ou ']' attendu dans le tableau JSON.");
            }
        }
    }

    private String lireChaine() {
        consommer('"');
        StringBuilder sb = new StringBuilder();
        while (index < texte.length()) {
            char c = texte.charAt(index++);
            if (c == '"') {
                return sb.toString();
            }
            if (c == '\\') {
                if (index >= texte.length()) {
                    throw new GraylogException("Séquence d'échappement JSON incomplète.");
                }
                char esc = texte.charAt(index++);
                switch (esc) {
                    case '"' -> sb.append('"');
                    case '\\' -> sb.append('\\');
                    case '/' -> sb.append('/');
                    case 'b' -> sb.append('\b');
                    case 'f' -> sb.append('\f');
                    case 'n' -> sb.append('\n');
                    case 'r' -> sb.append('\r');
                    case 't' -> sb.append('\t');
                    case 'u' -> {
                        if (index + 4 > texte.length()) {
                            throw new GraylogException("Séquence unicode JSON invalide.");
                        }
                        String hex = texte.substring(index, index + 4);
                        try {
                            sb.append((char) Integer.parseInt(hex, 16));
                        } catch (NumberFormatException e) {
                            throw new GraylogException("Code hexadécimal unicode JSON invalide.", e);
                        }
                        index += 4;
                    }
                    default -> throw new GraylogException("Caractère d'échappement JSON invalide : \\" + esc);
                }
            } else {
                sb.append(c);
            }
        }
        throw new GraylogException("Chaîne JSON non fermée.");
    }

    private Number lireNombre() {
        int debut = index;
        if (regarder('-')) {
            index++;
        }
        if (index >= texte.length() || !Character.isDigit(texte.charAt(index))) {
            throw new GraylogException("Nombre JSON invalide à la position " + debut + ".");
        }
        while (index < texte.length() && Character.isDigit(texte.charAt(index))) {
            index++;
        }
        boolean flottant = false;
        if (index < texte.length() && texte.charAt(index) == '.') {
            flottant = true;
            index++;
            if (index >= texte.length() || !Character.isDigit(texte.charAt(index))) {
                throw new GraylogException("Partie décimale JSON invalide.");
            }
            while (index < texte.length() && Character.isDigit(texte.charAt(index))) {
                index++;
            }
        }
        if (index < texte.length() && (texte.charAt(index) == 'e' || texte.charAt(index) == 'E')) {
            flottant = true;
            index++;
            if (index < texte.length() && (texte.charAt(index) == '+' || texte.charAt(index) == '-')) {
                index++;
            }
            if (index >= texte.length() || !Character.isDigit(texte.charAt(index))) {
                throw new GraylogException("Exposant numérique JSON invalide.");
            }
            while (index < texte.length() && Character.isDigit(texte.charAt(index))) {
                index++;
            }
        }
        String brut = texte.substring(debut, index);
        try {
            return flottant ? Double.parseDouble(brut) : Long.parseLong(brut);
        } catch (NumberFormatException e) {
            throw new GraylogException("Nombre JSON hors limites : " + brut, e);
        }
    }

    private Boolean lireBooleen() {
        if (texte.startsWith("true", index)) {
            index += 4;
            return Boolean.TRUE;
        }
        if (texte.startsWith("false", index)) {
            index += 5;
            return Boolean.FALSE;
        }
        throw new GraylogException("Booléen JSON invalide à la position " + index + ".");
    }

    private Object lireNull() {
        if (texte.startsWith("null", index)) {
            index += 4;
            return null;
        }
        throw new GraylogException("Jeton 'null' JSON invalide à la position " + index + ".");
    }

    private void ignorerEspaces() {
        while (index < texte.length()) {
            char c = texte.charAt(index);
            if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
                index++;
            } else {
                break;
            }
        }
    }

    private boolean regarder(char attendu) {
        return index < texte.length() && texte.charAt(index) == attendu;
    }

    private void consommer(char attendu) {
        if (index >= texte.length() || texte.charAt(index) != attendu) {
            throw new GraylogException("Caractère JSON '" + attendu + "' attendu à la position " + index + ".");
        }
        index++;
    }
}
