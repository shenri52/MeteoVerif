# MeteoVerif — Comparaison de modèles météo

Application Android native et gratuite qui compare les prévisions météo de plusieurs modèles pour une ville choisie. Distribution directe par APK ; le projet n'est pas destiné au Google Play Store.

> **Projet personnel indépendant :** ce dépôt présente un projet développé à titre personnel et publié publiquement sur GitHub. Il n'est ni édité, ni sponsorisé, ni affilié à un service commercial, une application ou une entreprise existante portant un nom similaire. Il est également sans lien avec le projet **Verif (WFRT)**, outil distinct d'évaluation de prévisions météorologiques à partir d'observations. Les noms de services et fournisseurs cités dans le projet désignent uniquement les sources de données utilisées. Cette mention décrit l'indépendance du projet ; elle ne constitue pas une vérification d'antériorité, ne garantit pas la disponibilité du nom et ne remplace pas les recherches nécessaires sur les applications, dépôts, domaines et marques. Le code est consultable publiquement, mais le dépôt ne comporte pas de licence open source générale : voir la section « Licence du code source ».

## Application Android

- Prévisions sur 24 heures à partir de six modèles/produits de prévision : Météo-France AROME HD et ARPEGE Europe via Open-Meteo, ICON (DWD), Infoclimat GFS, MET Norway et UKMO Global.
- Accueil avec quatre synthèses des six, douze, vingt-quatre et quarante-huit prochaines heures (température, pluie, vent, min/max et écarts entre prévisions), ouvertes par défaut et repliables indépendamment ; leur état est mémorisé. La matrice horaire « Prochaines heures » suit le même fonctionnement, puis vient le détail horaire par fournisseur. La matrice est colorée selon la température et signale la pluie par une goutte ; pour Infoclimat, chaque goutte représente un cumul GFS sur trois heures et non trois prévisions horaires distinctes. L'heure de dernière récupération des données en cache est affichée pour chaque source.
- Cache local : les prévisions sont conservées temporairement pour respecter les fournisseurs et permettre un repli réseau limité. Les durées sont de 20 min pour Open-Meteo, 1 h pour Infoclimat et selon l'expiration HTTP de MET Norway (avec une limite locale de 3 h si le serveur ne précise rien). Les entrées expirées, invalides ou devenues inutiles sont purgées. L'application ne conserve que les données de la commune actuellement sélectionnée : dès qu'une autre commune est choisie (ou qu'une nouvelle position est utilisée), les caches des trois fournisseurs et leurs indicateurs de repli sont supprimés. Revenir à une ancienne commune déclenche donc une nouvelle récupération ; aucune collection de communes ni aucun historique météo ne sont conservés. Les quelques données de vigilance concernent uniquement aujourd'hui et demain pour le département sélectionné et expirent au plus tard après six heures.
- Écran « Sorties » : affiche les avis de sortie et les créneaux continus d'au moins une heure, évalués sur les 24 heures. Chaque avis combine le confort, la vigilance officielle, la pluie, le vent maximal et les températures ressenties ; les explications des facteurs déclencheurs sont affichées directement dans chaque créneau. Le pictogramme ☀️/🌙 indique le jour ou la nuit selon la commune, la date et le fuseau horaire, sans modifier l'évaluation météo. La vigilance officielle est vérifiée pour chaque date concernée ; les phénomènes non verts (jaune, orange ou rouge) sont détaillés séparément avec leur niveau propre lorsque le bulletin permet une extraction complète. Ils sont présentés en deux colonnes sous les boutons : aujourd'hui à gauche, demain à droite.
- Recherche de commune, sélection par toucher et localisation ponctuelle.
- Actualisation à l'ouverture, à la reprise et par action manuelle ; aucun suivi GPS permanent.
- Vérification automatique des nouvelles versions au lancement (au plus une fois par semaine), avec contrôle manuel depuis À propos ; téléchargement de l'APK et installation guidée par Android.

Les avis de sortie sont indicatifs : ils reposent sur les prévisions disponibles, avec des critères explicités dans l'écran et dans À propos. Ils ne constituent pas une garantie météorologique.

## Conditions d'utilisation des sources météo

L'application personnelle est gratuite et sans publicité. Open-Meteo (AROME, ARPEGE, ICON et UKMO) est soumis aux conditions de son API gratuite non commerciale ; AROME et ICON sont sous CC BY 4.0, tandis que UKMO est sous CC BY-SA 4.0 avec obligation de partage à l'identique pour les données et adaptations redistribuées. Infoclimat impose un usage non commercial et des limites de fréquence. MET Norway impose attribution, identification du client et respect du cache. Les attributions et liens de licence sont présentés dans À propos. Voir [le détail des conditions et attributions](docs/FOURNISSEURS.md).

## Compilation et installation

Le workflow `.github/workflows/build-apk.yml` compile les variantes Debug et Release personnelles et vérifie leur identifiant de paquet et leur certificat de signature. Le nom du fichier APK reste identique entre les versions : `MeteoVerif.apk`. Le numéro de version est porté par l'application et le tag de Release.

La nouvelle identité technique Android distribuée est `fr.meteoverif`. Elle nécessite une désinstallation de l'ancienne application avant installation ; la ville devra être sélectionnée à nouveau. Le certificat de signature reste strictement identique (SHA-256 `9c7db8b25984308c3b50898a3ac51d3aa4cacff375f9801b26890a52172c1757`) : ne jamais supprimer ou remplacer cette clé.

Les publications sont préparées directement par GitHub Actions : vérification de la version, compilation Release, contrôle du certificat, SHA-256 et création de la Release avec le nom fixe `MeteoVerif.apk`. Les mises à jour intégrées utilisent la dernière Release GitHub et nécessitent l'autorisation Android d'installer des applications provenant de cette source.

## Structure du dépôt

- `app/` : application Android Kotlin.
- `scripts/check_gradle_dependency_report.py` : contrôle des dépendances Gradle.
- `tests/` : tests unitaires des contrôles du dépôt.

## Données et sécurité

- Aucun jeton GitHub personnel n'est intégré à l'APK.
- La localisation Android est utilisée ponctuellement, uniquement à la demande ; aucune géolocalisation continue.
- La ville choisie et les préférences d'affichage sont conservées localement.
- Les réponses HTTP sont lues avec des limites de taille ; l'APK de mise à jour est vérifié puis installé depuis une copie privée.
- Les secrets de signature ne sont transmis qu'aux étapes shell qui en ont besoin.
- La politique de signalement des vulnérabilités est décrite dans [SECURITY.md](SECURITY.md).

## Documentation

- [Cahier des charges](docs/CAHIER_DES_CHARGES.md)
- [Architecture](docs/ARCHITECTURE.md)
- [Méthodologie de lecture des synthèses et des avis de sortie](docs/METHODOLOGIE_LECTURE.md)
- [Fournisseurs et conditions d'accès](docs/FOURNISSEURS.md)
- [Guide de configuration](docs/GUIDE_CONFIGURATION_API.md)
- [Compilation et Releases](docs/BUILD_ET_RELEASE.md)
- [Feuille de route](docs/ROADMAP.md)
- [Politique de sécurité](SECURITY.md)

## Licence du code source

Le dépôt ne contient volontairement aucun fichier `LICENSE`. Le code est protégé par le droit d'auteur : aucune licence générale n'autorise sa réutilisation, sa modification ou sa redistribution hors des droits prévus par la loi. Nuance liée au dépôt public : les conditions de GitHub autorisent les autres utilisateurs à consulter et à forker le dépôt sur GitHub ; cela ne constitue pas une licence générale pour reprendre le code dans un autre projet ou le redistribuer ailleurs. Les licences des données météo et des bibliothèques tierces restent indépendantes et doivent être respectées pour les éléments concernés.
