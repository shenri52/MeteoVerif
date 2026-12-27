# Architecture actuelle

## Vue d'ensemble

Application Android native Kotlin, sans serveur applicatif personnel. Les prévisions sont récupérées directement auprès des fournisseurs météo et conservées dans le cache local des clients pour respecter leurs conditions d'accès.

## Application Android

- `MainActivity.kt` : navigation, écrans Résumé, Détail, Sorties, À propos, recherche de ville et localisation ponctuelle. La présentation et les parcours restent gérés ici.
- `ForecastCardData.kt` : préparation commune des échéances, normalisation des précipitations, intervalles et signal pluie, sans dépendance Android ni interface.
- `WeatherValueValidation.kt` : contrôles partagés des nombres reçus des fournisseurs météo et de leurs caches.
- `CitySearchClient.kt` : géocodage Open-Meteo pour les communes françaises.
- `DepartmentLookup.kt` : rattachement des coordonnées de la ville au département français via l'API officielle geo.api.gouv.fr ; le champ `admin1` du géocodeur Open-Meteo n'est pas assimilé à un département.
- `OpenMeteoClient.kt` : prévisions AROME France HD, ICON EU et UKMO Global, avec timestamps Unix/UTC, unités explicites, validation numérique et récupération après cache invalide.
- `InfoclimatClient.kt` : prévisions GFS Infoclimat et cumuls de précipitations sur trois heures ; l'actualisation manuelle peut contourner le cache local, tout en conservant la limitation de fréquence du fournisseur.
- `MetNorwayClient.kt` : prévisions MET Norway, avec conversion des vitesses de vent, validation des valeurs, récupération après cache invalide et respect de l'expiration HTTP annoncée par le fournisseur.
- `UpdateSecurity.kt` et `BoundedIo.kt` : validation cryptographique des mises à jour et lecture réseau bornée.

Les échéances sont affichées en heure locale et les comparaisons utilisent les instants UTC. Les données manquantes restent absentes et ne sont pas inventées. Les clients appliquent les contrôles numériques communs avant de transmettre les valeurs à la couche de comparaison. Les données de précipitations sont préparées une seule fois dans `ForecastCardData` : quantité brute validée, quantité arrondie pour l'affichage, probabilité, bornes d'intervalle, durée et signal pluie. Les vues effectuent ensuite uniquement leurs agrégations propres (cumuls, regroupements horaires et sélection des créneaux).

## Vigilance officielle Météo-France

L'écran Sorties affiche la vignette officielle départementale Météo-France dans une WebView. Le code départemental est déterminé à partir des coordonnées de la ville sélectionnée par l'API Découpage administratif de geo.api.gouv.fr, puis mémorisé localement. La vignette distante reste indépendante des évaluations de risque MeteoVerif et se met à jour selon le rythme du service officiel. Un bouton ouvre la page officielle du département dans le navigateur ; son adresse est construite à partir du nom officiel du département fourni par geo.api.gouv.fr. Sa couleur reprend le niveau maximal officiel du jour lu sur la page accessible Météo-France. Le niveau est mis en cache 15 minutes. Si la page ne peut pas être interprétée de façon fiable, le bouton reste neutre plutôt que d'afficher un faux niveau vert.

## Résumé « En Bref »

Pour les horizons de 6 h et 12 h, les températures et les vents affichent les minima et maxima parmi les valeurs disponibles de tous les modèles et de toutes les heures de la période. L'écart est la différence maximale entre modèles à une même heure. Pour la pluie, une source n'est retenue que si ses intervalles valides couvrent exactement toute la période, de façon continue ; les cumuls complets disponibles sont ensuite comparés avec attribution des sources min/max. Les intervalles incomplets ou débordant de l'horizon sont ignorés. Le compteur distingue le nombre de sources avec cumul complet du nombre de ces sources dont le cumul atteint 0,1 mm. Les cumuls Infoclimat sur trois heures conservent l'affichage historique de la version 0.19.0 : le signal couvre les trois heures de la fenêtre. Les cumuls ne sont jamais ventilés artificiellement.

## Avis de sortie et créneaux

L'avis est établi pour des périodes continues d'au moins deux heures. Il combine les niveaux Confort et Risque calculés séparément, la vigilance officielle Météo-France, les signaux horaires de pluie, le vent maximal et les températures ressenties. Les quatre niveaux sont Favorable, Possible avec précautions, Peu favorable et Déconseillée. Les explications de Confort et de Risque apparaissent directement dans chaque créneau ; il n'existe plus de rubrique d'affichage séparée.

Le calcul exige au moins trois modèles horaires exploitables pour la pluie, le vent et les températures. Une majorité d'au moins 75 % de modèles sans pluie est nécessaire pour éviter un classement défavorable lié à la pluie ; le vent supérieur à 30 km/h dégrade l'avis. Les extrêmes thermiques sont évalués à partir des indicateurs de chaleur et de froid déjà utilisés par le moteur Confort/Risque. Les créneaux peuvent traverser minuit et la vigilance officielle est vérifiée séparément pour chaque date.

## Mise à jour Android

Au lancement (au plus une fois par semaine) et sur demande depuis À propos, l'application interroge la dernière Release GitHub, compare le numéro de version, télécharge l'APK avec DownloadManager puis lance l'installateur Android. Android peut demander une autorisation explicite d'installation pour cette application. La mise à jour conserve le même identifiant de paquet et le même certificat de signature.

## Workflows GitHub Actions

- `build-apk.yml` : compilation Debug et Release, tests unitaires Kotlin/Python, contrôle du certificat et publication d'artefacts.
- `release-apk.yml` : compilation et publication d'une Release à partir d'un tag `v*`.
- `maintenance-review.yml` : revue des dépendances, scan complet de l’historique Git et vérification périodique de la clé de signature.
- `nettoyage.yml` : suppression automatique des anciens runs après 7 jours, en conservant au moins le dernier run de chaque workflow.

## Données locales et permissions

L'application demande Internet et l'accès ponctuel à la localisation approximative. Elle ne demande pas de localisation en arrière-plan. Aucun secret fournisseur n'est requis ni stocké par l'application. Les préférences et la ville sélectionnée sont stockées dans SharedPreferences ; les réponses des fournisseurs sont mises en cache localement. `allowBackup=false` est défini dans le manifeste.

L'autorisation `REQUEST_INSTALL_PACKAGES` sert uniquement à l'installation guidée des mises à jour APK depuis les Releases GitHub. Elle doit être confirmée par l'utilisateur dans les paramètres Android si le système l'exige.

## Points de validation

- Vérifier les permissions effectives et les données locales pendant l'audit de sécurité.
- Vérifier les dépendances Gradle et les actions GitHub référencées.
- Contrôler les erreurs réseau, valeurs nulles, unités et fuseaux.
- Valider les parcours et les dimensions sur un appareil Android réel.
