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

## Cache local et rétention

Les réponses météo sont stockées dans les SharedPreferences propres à chaque fournisseur, avec une durée de vie courte : 20 minutes pour Open-Meteo, 1 heure pour Infoclimat et l'expiration annoncée par MET Norway (à défaut, 3 heures au maximum). Le cache n'est réutilisé après un échec réseau que si ses échéances couvrent encore la fenêtre de prévision demandée ; les données hors fenêtre ne sont pas prolongées. À chaque accès fournisseur, le nettoyage supprime les entrées expirées, mal formées ou sans échéance exploitable. L'application ne conserve qu'une seule commune active : lors d'un changement réel de coordonnées (sélection manuelle ou nouvelle position GPS), les caches Open-Meteo, Infoclimat, MET Norway et leurs indicateurs de repli sont intégralement vidés. Revenir à une ancienne commune provoque une nouvelle récupération réseau ; les prévisions des communes précédentes ne sont pas conservées.

La vigilance est stockée séparément sous forme d'un petit ensemble de champs fixes pour le département sélectionné et les deux dates utiles (aujourd'hui et demain), jamais comme un historique quotidien. Les lectures valides ne sont réutilisables que six heures au maximum ; les dates dépassées et les détails expirés sont supprimés lors du prochain traitement. Aucun historique de prévisions ou de vigilance n'est conservé.

## Vigilance officielle Météo-France

L'écran Sorties affiche la vignette officielle départementale Météo-France dans une WebView. Le code départemental est déterminé à partir des coordonnées de la ville sélectionnée par l'API Découpage administratif de geo.api.gouv.fr, puis mémorisé localement. La vignette distante reste indépendante de l'avis de sortie. La WebView n'autorise que les navigations HTTPS vers l'hôte officiel vigilance.meteofrance.fr et bloque le contenu mixte. Un bouton ouvre la page officielle du département dans le navigateur. Sa couleur reprend le niveau maximal officiel du jour lu sur la page accessible Météo-France. Une lecture valide est rafraîchie après 15 minutes ; si une nouvelle lecture échoue, la dernière lecture valide du même département et de la même date est conservée au maximum six heures, avec son heure. Au-delà, le niveau reste indisponible plutôt que de supposer le vert. Le même bulletin accessible fournit, pour aujourd'hui et demain, les phénomènes associés au département dans les listes rouge, orange et jaune. L'application conserve le niveau propre à chaque phénomène : un même département peut donc présenter, par exemple, un phénomène orange et un autre jaune. Seuls les phénomènes non verts sont affichés sous les boutons de vigilance du jour et du lendemain. Si un libellé est inconnu ou si l'extraction est incomplète, le détail entier est déclaré indisponible plutôt que présenté partiellement. Les instantanés de phénomènes sont mis en cache séparément pour le même département et la même date, pendant au maximum six heures.

## Résumé « En Bref »

Pour les horizons de 6 h et 12 h, les températures et les vents affichent les minima et maxima parmi les valeurs disponibles de tous les modèles et de toutes les heures de la période. L'écart est la différence maximale entre modèles à une même heure. Pour la pluie, une source n'est retenue que si ses intervalles valides couvrent exactement toute la période, de façon continue ; les cumuls complets disponibles sont ensuite comparés avec attribution des sources min/max. Les intervalles incomplets ou débordant de l'horizon sont ignorés. Le compteur distingue le nombre de sources avec cumul complet du nombre de ces sources dont le cumul atteint 0,1 mm. Les cumuls Infoclimat sur trois heures conservent l'affichage historique de la version 0.19.0 : le signal couvre les trois heures de la fenêtre. Les cumuls ne sont jamais ventilés artificiellement.

## Avis de sortie et créneaux

L'avis est établi heure par heure sur les 24 prochaines heures. Une seule heure consécutive évaluée constitue une période affichable. Il combine le confort météo et la vigilance officielle Météo-France, qui restent deux informations indépendantes. Les avis sont « Bonne sortie », « Avec précautions », « À éviter » et « Avis non évaluable ». Les cartes affichent « Confort » et « Vigilance » ; les explications détaillent les facteurs réellement déclencheurs. Le jour et la nuit sont déterminés selon le lever et le coucher du soleil de la commune et de la date ; les pictogrammes ☀️/🌙 ne changent jamais l'évaluation météo. Les périodes peuvent être séparées à une transition jour/nuit pour afficher le bon pictogramme.

Le vote horaire utilise quatre familles indépendantes : Météo-France (AROME/ARPEGE), ECMWF (MET Norway), DWD (ICON) et UKMO. Infoclimat/GFS n'apporte pas de vote horaire, car ses précipitations sont des cumuls sur trois heures ; son intervalle réel n'est pas ventilé artificiellement. Pour évaluer une heure ordinaire sous vigilance verte, les données nécessaires doivent être disponibles dans au moins deux familles pour la pluie, le vent et la température, ainsi que pour le confort thermique. Une intensité de pluie d'au moins 0,3 mm/h (ou un signal de pluie lorsque l'intensité manque) dans une famille peut imposer des précautions. Un cumul supérieur à 1 mm pour une famille sur la période regroupée peut également faire passer une période autrement favorable en « Avec précautions ». Le vent maximal toutes sources confondues supérieur à 28 km/h, un confort défavorable ou un niveau thermique défavorable peut aussi imposer des précautions. Une vigilance jaune impose des précautions ; une vigilance orange ou rouge conduit à éviter la sortie. Les signaux explicites de danger restent prioritaires : forte pluie d'au moins 2,5 mm/h dans deux familles, phénomène dangereux, niveau thermique maximal ou rafale d'au moins 100 km/h conduisent à « À éviter », même si la vigilance est indisponible. Sans vigilance vérifiée, l'avis ordinaire reste non évaluable. Chaque heure utilise le bulletin officiel correspondant à sa date. Les heures de nuit sont évaluées comme celles de jour ; une transition jour/nuit peut séparer deux périodes pour conserver le bon pictogramme.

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
