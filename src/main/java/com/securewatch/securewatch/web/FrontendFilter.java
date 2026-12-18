package com.securewatch.securewatch.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.HttpFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

/**
 * Sert le front-end Angular (SPA) embarqué dans le WAR.
 * <ul>
 *   <li>Ajoute les en-têtes de sécurité HTTP à toutes les réponses (API et statiques).</li>
 *   <li>Redirige en interne (forward) les routes profondes de la SPA, p. ex. {@code /incidents/42},
 *       vers {@code /index.html} afin qu'un rechargement de page ne produise pas de 404.</li>
 * </ul>
 * Les appels {@code /api/*} et les fichiers statiques (chemin contenant une extension) ne sont jamais réécrits.
 */
@WebFilter(filterName = "FrontendFilter", urlPatterns = "/*")
public class FrontendFilter extends HttpFilter {

    static final String INDEX = "/index.html";
    private static final String PREFIXE_API = "/api";

    /**
     * CSP stricte : aucun script inline, aucune ressource tierce (polices et icônes auto-hébergées).
     * 'unsafe-inline' pour les styles est requis par Angular Material (styles de composants injectés).
     */
    static final String CONTENT_SECURITY_POLICY = String.join("; ",
            "default-src 'self'",
            "script-src 'self'",
            "style-src 'self' 'unsafe-inline'",
            "img-src 'self' data:",
            "font-src 'self'",
            "connect-src 'self'",
            "object-src 'none'",
            "base-uri 'self'",
            "form-action 'self'",
            "frame-ancestors 'none'");

    @Override
    protected void doFilter(HttpServletRequest requete, HttpServletResponse reponse, FilterChain chaine)
            throws IOException, ServletException {

        ajouterEntetesSecurite(reponse);

        String chemin = requete.getRequestURI().substring(requete.getContextPath().length());
        if (estRouteSpa(requete.getMethod(), chemin)) {
            reponse.setHeader("Cache-Control", "no-cache");
            requete.getRequestDispatcher(INDEX).forward(requete, reponse);
            return;
        }
        chaine.doFilter(requete, reponse);
    }

    static void ajouterEntetesSecurite(HttpServletResponse reponse) {
        reponse.setHeader("Content-Security-Policy", CONTENT_SECURITY_POLICY);
        reponse.setHeader("X-Content-Type-Options", "nosniff");
        reponse.setHeader("X-Frame-Options", "DENY");
        reponse.setHeader("Referrer-Policy", "no-referrer");
        reponse.setHeader("Permissions-Policy", "camera=(), microphone=(), geolocation=()");
    }

    /**
     * Vrai si la requête vise une route de navigation Angular (et non l'API ni un fichier statique).
     *
     * @param methode méthode HTTP
     * @param chemin  chemin relatif au contexte de l'application, p. ex. {@code /incidents/42}
     */
    static boolean estRouteSpa(String methode, String chemin) {
        if (!"GET".equals(methode) && !"HEAD".equals(methode)) {
            return false;
        }
        if (chemin == null || chemin.isEmpty() || "/".equals(chemin) || INDEX.equals(chemin)) {
            return false;
        }
        if (chemin.equals(PREFIXE_API) || chemin.startsWith(PREFIXE_API + "/")) {
            return false;
        }
        String dernierSegment = chemin.substring(chemin.lastIndexOf('/') + 1);
        return !dernierSegment.contains(".");
    }
}
