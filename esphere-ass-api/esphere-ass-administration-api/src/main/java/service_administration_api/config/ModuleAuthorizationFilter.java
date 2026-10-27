package service_administration_api.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import service_administration_api.service.ModuleAccessService;

/**
 * Contrôle d'autorisation par module — portail ESPHERE (Administration) uniquement.
 *
 * JwtAuthFilter vérifie déjà que la requête est authentifiée, mais SecurityConfig
 * n'exige rien de plus (anyRequest().authenticated()) : n'importe quel utilisateur
 * connecté pouvait jusqu'ici appeler n'importe quel endpoint /poste-travail ou
 * /admin-agences, peu importe ses droits réels de menu (MENU_PROFIL_USER /
 * MENU_POSTE_TRAVAIL). Ce filtre ajoute la vérification manquante en réutilisant
 * ModuleAccessService, déjà responsable du même calcul pour l'affichage des menus.
 *
 * Portée volontairement restreinte au portail ESPHERE : ne touche pas /auth/**
 * (login partagé avec PAYLOAD), /certificates/** ni /stock/** (PAYLOAD).
 */
@Component
public class ModuleAuthorizationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(ModuleAuthorizationFilter.class);
    private static final String REQUIRED_MODULE = "admin";

    @Autowired
    private ModuleAccessService moduleAccessService;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
            HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        String path = request.getServletPath();

        if (isProtectedAdminEndpoint(path)) {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            String username = auth != null ? auth.getName() : null;

            if (username == null) {
                // Pas encore authentifié à ce stade — SecurityConfig gèrera le 401 en aval.
                chain.doFilter(request, response);
                return;
            }

            List<String> modules = moduleAccessService.getModulesForUser(username);
            if (!modules.contains(REQUIRED_MODULE)) {
                log.warn("Accès refusé : {} n'a pas le module '{}' requis pour {} {}",
                    username, REQUIRED_MODULE, request.getMethod(), path);
                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                response.setCharacterEncoding("UTF-8");
                response.getWriter().write("""
                    {"success":false,"message":"Accès refusé : vous n'avez pas les droits pour cette action.","errorCode":"MODULE_FORBIDDEN"}
                    """);
                return;
            }
        }

        chain.doFilter(request, response);
    }

    /** Endpoints Administration ESPHERE nécessitant le module 'admin'. */
    private boolean isProtectedAdminEndpoint(String path) {
        if (path.startsWith("/poste-travail")) return true;
        // /admin-agences/by-username/** : auto-lookup utilisé par l'enrichissement de
        // session PAYLOAD pour SON PROPRE compte — pas un écran d'administration.
        if (path.startsWith("/admin-agences") && !path.startsWith("/admin-agences/by-username/")) return true;
        return false;
    }
}
