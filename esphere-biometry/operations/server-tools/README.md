# ESPHERE : exploitation du serveur

## Installation

Copier uniquement Manage-Esphere.ps1 dans C:\esphere, a cote du
esphere-config.ps1 existant. Ne pas remplacer la configuration, les JAR,
les certificats ou les cles. Utiliser Windows PowerShell administrateur.
Cet outil complementaire ne modifie pas les anciens scripts.

```powershell
cd C:\esphere
.\Manage-Esphere.ps1 -Action Status
.\Manage-Esphere.ps1 -Action Monitor
.\Manage-Esphere.ps1 -Action LogWindows
.\Manage-Esphere.ps1 -Action LogWindows -Service AuthService
.\Manage-Esphere.ps1 -Action Restart -Service Gateway
```

LogWindows ouvre explicitement des fenetres visibles, une par service,
avec stdout et stderr. Les fichiers applicatifs distincts (auth.log,
bon-manuel.log...) ne sont pas inclus : verifier logging.file.name si
les traces attendues ne figurent pas dans les consoles.

## Conflit du port 8080

```powershell
.\Manage-Esphere.ps1 -Action Port8080
```

Si le proprietaire est PID 4, l'outil cherche les sites IIS demarres avec
une liaison sur 8080. Start/Restart refuse de les arreter sans liste explicite.
Apres verification que le site n'est plus utilise, exemple :

```powershell
.\Manage-Esphere.ps1 -Action Restart -Service Gateway -AllowedIisSites 'Default Web Site'
```

Remplacer ce nom par le nom reel. Tous les sites concernes doivent etre
autorises. L'arret porte sur le site entier, donc aussi ses autres liaisons.
Le script ne tue jamais PID 4, ne fait pas iisreset, et ne stoppe pas HTTP
ou WinRM. Si un autre processus occupe 8080, il refuse de le tuer.
Les actions sont consignees dans logs\operations.log.

L'arret IIS n'est pas une suppression de liaison ni une desactivation
definitive. Si le site est relance, le conflit peut revenir.
Pour restaurer un site : arreter d'abord la Gateway via son gestionnaire
habituel, puis Import-Module WebAdministration et Start-Website -Name 'nom'.

## Demarrage et supervision

Start suit l'ordre du fichier de configuration et attend /actuator/health
avec status UP avant le service suivant (300 secondes par service).
Un endpoint protege ou absent donne UNVERIFIED : ne pas le confondre avec DOWN.
Le delai expire alors et le lancement global s'arrete, sans tuer le processus.
Les services deja en ecoute sont signales avec leur sante sans etre relances.
Monitor indique les conflits de port, les PID, la RAM et la sante HTTP.
Il exporte logs\monitor-latest.json ; il ne redemarre rien automatiquement.
Les anciens fichiers stdout/stderr sont archives avant un lancement direct.
Prevoir une politique de retention selon la capacite disque.

Si Esphere-NomDuService existe, l'outil utilise le service Windows existant
et ses parametres NSSM ; il ne lance pas une seconde JVM.
Sinon, il utilise Java en profil prod, sans activer le JMX non authentifie.
Pour la Gateway lancee directement, HTTP est impose (Apache termine HTTPS).
-UseGatewayHttps conserve la configuration SSL du JAR et effectue les sondes
en HTTPS ; le certificat doit etre valide pour l'adresse de sonde.
Les parametres NSSM existants ne sont pas corriges automatiquement : verifier
notamment SSL, profil, rotation des logs et identite du service avant usage.
Restart d'une JVM directe utilise un arret force ; preferer NSSM pour
beneficier de son mecanisme d'arret. Ne pas interrompre des operations metier.

## Recommandations

- Corriger le JAR des bons manuels qui s'enregistre comme AuthService.
- Utiliser NSSM pour l'autostart et une reprise sur crash avec temporisation.
- Limiter les interfaces de gestion au reseau d'administration.
- Superviser aussi Eureka, l'espace disque, les certificats et une requete
  metier de lecture via la Gateway ; UP ne prouve pas tous les parcours.
- Une supervision centralisee (metriques et alertes) reste a integrer.

## Validation et limites

Analyse syntaxique Windows PowerShell effectuee sur le script.
Les actions IIS/NSSM, le redemarrage Java et la sante des services doivent
etre valides sur le serveur : aucun acces a ce serveur n'a ete utilise.
L'archive de livraison contient uniquement cet outil et cette documentation.
Elle ne contient aucun certificat, cle privee, keystore ou configuration secrete.
