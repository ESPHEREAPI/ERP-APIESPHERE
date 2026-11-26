# Conservation et visualisation des documents ASAC

Les nouvelles créations conservent la réponse ASAC JSON brute dans
ZEN_PRODUCTION_PAYLOAD.ASAC_RESPONSE_JSON (CLOB), avant toute perte des
propriétés inconnues par la désérialisation métier. Le lien global ZIP reste
également conservé. Le JSON brut est une archive de la réponse de création :
les changements d'état ultérieurs restent portés par les données métier.

Les liens individuels parent et enfant restent dans DOWNLOAD_LINK et
CHILD_DOWNLOAD_LINK de ZEN_CERTIFICATES_PAYLOAD. Les documents sont téléchargés
séparément et archivés dans PDF_BYTES (parent, colonne existante) et
CHILD_DOCUMENT_BYTES (enfant). Un échec de récupération du document est journalisé
sans supprimer la production ; la consultation réessaie le lien individuel.

GET /certificates/ref/{reference}/download reconnaît la référence du parent
ou celle de l'enfant. Il retourne le fichier archivé ou récupère son lien
individuel, jamais l'archive ZIP. PDF, JPEG et PNG sont pris en charge.
La liste des productions permet d'ouvrir l'attestation ou la Carte Rose ;
l'aperçu permet aussi de passer d'un document à l'autre.

## Mise en service

Appliquer la migration Flyway V21 avant l'utilisation du nouveau backend,
puis déployer le frontend compilé. Les tests unitaires n'appliquent aucune
migration à une base Oracle réelle.

Les anciennes productions restent lisibles, mais les informations autrefois
perdues ne sont pas reconstituées automatiquement. Leur récupération nécessite
une réponse ASAC existante ou une consultation auprès d'ASAC ; ne pas recréer
une attestation pour récupérer ses métadonnées.

Les champs inconnus sont conservés intégralement dans le CLOB, sans être tous
exposés dans le DTO de consultation. Ils pourront être exploités ultérieurement.

## Flottes

La présentation à trois panneaux est conservée. Deux onglets séparent les
attestations CIMA et les Cartes Roses. Imprimer tout le groupe ouvre un PDF
unique dans le lecteur du navigateur, où une seule commande Imprimer traite
tout le lot. Le PDF fusionné peut aussi être téléchargé. Les documents sont
récupérés par lots de quatre et assemblés dans l’ordre ; une erreur indique
la référence concernée et empêche la production silencieuse d’un lot incomplet.
