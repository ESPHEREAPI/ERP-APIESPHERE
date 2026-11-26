# Lot 1 : accès aux prestations et navigation

Non déployé. Validation locale uniquement ; recette réelle à effectuer avant production.

## Livrables
- esphere-validation-service/target/esphere-validation-service.jar
- ../biometry-adminLTE-v2/dist/biometry/browser (contenu complet)

## Configuration indispensable
Le service de validation vérifie lui-même la signature et l'expiration du JWT.
Configurer esphere.jwt.secret (ou JWT_SECRET) avec exactement la clé utilisée par AuthService/Gateway.
Utiliser la configuration privée du serveur : ne pas copier de secret dans le dépôt ni dans un message.
Sans clé, les opérations protégées répondent 503 AUTH_CONFIGURATION_REQUIRED.
Ne pas déployer ce JAR tant que cette configuration n'est pas prête.

## Portée
Les routes de liste, détail, bon, décision, encaissement, soumission et compteurs du ValidationController sont contrôlées.
Les rôles SERVICE_SANTE et SUP_ADMIN conservent la recherche multi-prestataires.
Consultations : rattachement par visite. Ordonnances/examens : rattachement par prestation.
La soumission de consultation vérifie la visite ; ordonnance/examen conservent le parcours de visite externe mais imposent l'établissement auteur authentifié.
Le frontend désactive le filtre prestataire pour les prestataires et impose sa valeur à chaque recherche.
AppComponent n'instancie plus l'ancien minuteur ; TokenTimerService conserve l'expiration JWT.

## Limites et travaux suivants
Ce lot ne constitue pas une sécurisation générale de toutes les API : Reporting, Media, recherche de visite, consommation et autres endpoints restent à auditer/protéger séparément.
Les alertes sonores et l'harmonisation des compteurs ne sont pas corrigées dans ce lot.
Les tests utilisent des doublures de dépôts ; ils ne prouvent pas la compatibilité avec les données et la configuration de production.

## Recette avant bascule
1. Sauvegarder JAR, configuration privée et frontend actuels ; disposer d'un environnement de recette.
2. Configurer la clé puis démarrer le service de validation sur la recette.
3. Prestataire A : vérifier ses listes, détails, bons et encaissement d'une prestation de test validée.
4. Avec le jeton A, tenter le code/ID du prestataire B : listes explicites, détail, bon, compteur, encaissement doivent être refusés 403 ; aucune écriture ne doit se produire.
5. Sans jeton et avec jeton expiré : refus 401 sur ces opérations. Sans prestId pour un prestataire : refus 403.
6. SS et SUP_ADMIN : recherche de A, B et tous ; validation/rejet sur données de test.
7. Frontend : réinitialisation/pagination restent sur A ; rester sur une prestation plus de six minutes sans retour accueil ; expiration réelle et déconnexion volontaire fonctionnent.
8. Vérifier le parcours SecuVerif vers le navigateur en recette, sans modifier sa configuration de production.
9. Déployer ensemble le JAR configuré et le frontend après recette, puis Ctrl+F5. Ne redémarrer que ValidationService.

Retour arrière : restaurer les versions sauvegardées du JAR/frontend/configuration, redémarrer uniquement ValidationService. Aucun changement de schéma dans ce lot.
