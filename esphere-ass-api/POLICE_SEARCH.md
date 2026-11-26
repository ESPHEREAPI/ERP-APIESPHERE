# Recherche de police dans ZEN_ATTDIG_ASAC

## Chemin actif vérifié le 19 septembre 2026

`CertificateService.checkPolice` appelle actuellement
`ZenAttdigAsacRepository.findByPoliceDecompose(codeinte, numepoli, numeaven)`.
La requête native interroge les sources de la vue. Les agrégats de
`v_ch_affaire_garantie` sont filtrés par intermédiaire, police et avenant avant
agrégation ; `hist_risque` est filtré par intermédiaire et police.
Sans suffixe d'avenant, seuls les avenants NULL ou 0 sont retenus.
Les filtres métier existants restent présents : date comptable depuis le
1er janvier 2024, catégories 1010 à 1114 et sortquit = 1.

Les alias CYLINDREE et PAYLOAD_CAPACITY correspondent aux colonnes de l'entité.
La charge utile reste NULL car la requête fournie n'en expose pas la valeur.
Les quatre propriétés Boolean reçoivent des valeurs numériques 0/1.
Le délai JDBC demandé est de 90 secondes, sans limite de nombre de véhicules.
La syntaxe utilise un littéral DATE compatible Oracle 11g.

Les tests contrôlent les colonnes retournées et la présence des filtres ; ils
ne remplacent pas une exécution sur Oracle. Le mapping JPA conserve également
sa limite existante : l'immatriculation seule sert d'identifiant d'entité.

## Historique : variante JDBC conservée, non appelée par checkPolice

La description ci-dessous concerne `ZenAttdigAsacSearchRepository`, conservé
dans le projet mais non utilisé par le chemin actif indiqué ci-dessus.

Le formulaire et GET /certificates/check conservent le même contrat.
La variante ZenAttdigAsacSearchRepository exécute :

    SELECT z.* FROM ZEN_ATTDIG_ASAC z
    WHERE z.NUMERO_DE_POLICE = ?

La valeur est liée par PreparedStatement. Les espaces extérieurs et autour des
tirets sont supprimés, les zéros significatifs sont conservés. Le format est
intermédiaire-police ou intermédiaire-police-avenant. Le numéro doit correspondre
exactement à celui exposé par la vue. Sans avenant, on recherche le numéro de base,
sans mélanger automatiquement les renouvellements ou choisir un avenant arbitraire.

Aucun filtre de date, catégorie ou sortquit n'est ajouté par Java. La vue peut
néanmoins contenir ses propres filtres. Une absence de résultat retourne toujours
productions vide, compatible avec le formulaire existant.

Les lignes sont converties en objets ZenAttdigAsac hors cache d'identité JPA :
une plaque répétée ou absente ne fusionne pas les lignes. Les annotations Column
fournissent la correspondance ; les colonnes complémentaires absentes de la vue
restent nulles et ne sont plus recalculées à partir des anciennes jointures Java.

## Volume et exploitation

Le filtre est exécuté dans Oracle. Fetch size 256 réduit les échanges réseau ;
il ne limite pas le nombre de véhicules renvoyés. Le délai SQL maximal est de
90 secondes par défaut (police.search.timeout-seconds, borné entre 1 et 110). Le tri est effectué en Java après filtrage. Le résultat complet de la police est retourné pour conserver les
flottes. Les 10 000 lignes d'un test simulé ne sont pas une mesure de performance
sur Oracle réel.

Avant déploiement, confirmer la définition et les colonnes de la vue ou du synonyme
avec le DBA, ainsi qu'un numéro réel avec et sans avenant. Si le filtre est lent,
examiner le plan d'exécution : un index éventuel doit concerner la table source
appropriée (ou une vue matérialisée), pas une vue Oracle ordinaire. Aucune migration
ni création d'index sur le schéma legacy n'a été exécutée.

Le backend doit être reconstruit puis redémarré pour utiliser ce nouveau chemin.
Aucune modification du frontend AdminLTE/Angular n'est nécessaire.
