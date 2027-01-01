# Feuille de route — MeteoVerif

Mise à jour : 1er janvier 2027.

## État de la version et stratégie de publication

- Version actuellement présente sur `main` : **0.20.20**, versionCode **73**.
- La prochaine version préparée est **0.20.21**, versionCode **74**, avec le tag attendu `v0.20.21`.
- La PR #188 (sorties sur 24 h et créneaux d'une heure) est fusionnée ; les contrôles de compilation, tests et sécurité ont réussi sur sa branche.
- La PR #189 porte uniquement le changement de version et doit être vérifiée après les évolutions fonctionnelles et la documentation.
- Aucun test sur le téléphone HONOR avant disponibilité et vérification de l'APK de Release final.
- Un seul test utilisateur sera demandé après la Release finale.

## Reste à faire

### 1. Finaliser le chantier intégré des six évolutions — Assistant
- [ ] Terminer la revue du moteur Confort/Risque, de l'Avis de sortie et de leurs interactions.
- [ ] Finaliser le traitement de la pluie persistante en séparant intensité, cumul réel et durée.
- [ ] Finaliser le regroupement des plages Favorables/Possibles, leur qualification par l'heure la moins favorable et la conservation des heures dangereuses isolées.
- [ ] Finaliser la distinction entre vent moyen compatible, vent instantané et rafales, avec attribution claire des sources.
- [ ] Finaliser l'évaluation thermique réelle/ressentie, l'usage de l'Humidex et du Windchill dans leurs domaines valides, et l'explication de la durée d'exposition.
- [ ] Finaliser les explications Confort/Risque/Avis de sortie avec les valeurs, unités, sources et incertitudes réellement déclencheuses.
- [ ] Finaliser le vote de pluie par familles indépendantes, sans double vote des produits d'une même famille et sans masquer un signal dangereux valide.
- [ ] Vérifier que les six règles restent cohérentes ensemble, notamment dans les cas de désaccord entre modèles, de données manquantes et de vigilance officielle.
- [ ] Mettre à jour la documentation, les tests et la feuille de route avec les décisions réellement intégrées.
- [ ] Relecture complète du diff et tests de non-régression avant création d'une PR intégrée.

### 2. Contrôles techniques — Assistant
- [ ] Tests unitaires Kotlin, y compris toutes les limites et transitions des niveaux.
- [ ] Tests Python de contrôle du dépôt et des workflows.
- [ ] Build Android Debug.
- [ ] Build Android Release.
- [ ] Vérification des dépendances et de leurs versions.
- [ ] Scan Gitleaks sur l'historique complet.
- [ ] Vérification de l'absence de changement non demandé dans les fournisseurs, les API, la mise à jour intégrée et l'identité Android.
- [ ] Vérification du maintien du plancher de vigilance Météo-France à chaque heure et date locale.
- [ ] Revue des tests de non-régression des fonctionnalités déjà validées.
- [ ] Fusion des PR uniquement après réussite des contrôles.

### 3. Préparer et publier la version finale
- [ ] Préparer le bump final **0.20.0 / versionCode 55** dans une PR séparée, après la fusion du chantier intégré.
- [ ] Faire réussir tous les contrôles de cette PR.
- [ ] Fusionner le bump final.
- [ ] Attendre le build officiel de `main`.
- [ ] Vérifier l'identifiant Android `fr.meteoverif`, le nom `MeteoVerif.apk`, la version et le certificat officiel SHA-256 attendu : `9c7db8b25984308c3b50898a3ac51d3aa4cacff375f9801b26890a52172c1757`.
- [ ] Vérifier l'artefact officiel et son empreinte.
- [ ] Communiquer à l'utilisateur le titre, le tag et la cible exacts de la Release.
- [ ] **Utilisateur :** créer la GitHub Release finale et joindre l'APK officiel.
- [ ] **Assistant :** vérifier la réussite du workflow de publication, la signature et l'APK attaché.
- [ ] **Utilisateur :** installer cette version finale sur le téléphone HONOR et effectuer une seule session de test.
- [ ] **Assistant :** consigner les résultats et clôturer les points validés.

Aucune publication intermédiaire de v0.19.6 ne doit être préparée.

## Evolution à terminer

Les six évolutions ci-dessous constituent **un seul chantier cohérent**. Elles doivent être analysées, développées, testées et relues ensemble. Aucune ne doit être considérée terminée uniquement parce qu'une partie du code a été modifiée. Les seuils non validés ne doivent pas être inventés.

### 1. Pluie persistante — intensité, cumul et durée
- Réexaminer la dégradation provoquée par une pluie faible mais persistante.
- Distinguer explicitement :
  - l'intensité moyenne en mm/h calculée à partir de la durée réelle du cumul ;
  - le cumul réellement prévu sur l'intervalle fourni ;
  - la durée pendant laquelle des intervalles successifs indiquent des précipitations.
- Éviter les faux positifs dus à une pluie très faible, sans masquer une pluie réellement gênante.
- Conserver les intervalles réels : un cumul sur trois heures ne doit jamais être ventilé artificiellement sur trois heures horaires.
- Étudier les pistes de 0,5 mm/h et 2 mm sans les considérer comme des seuils validés.
- La persistance doit reposer sur au moins deux intervalles distincts, consécutifs et mesurables ; un seul cumul de trois heures ne prouve pas une pluie continue.
- La durée doit dégrader le confort de manière progressive, sans transformer automatiquement une bruine en niveau maximal.
- Un signal persistant peut relever le risque au minimum au niveau modéré, mais ne constitue pas un risque d'inondation.
- Vérifier les conséquences sur Confort, Risque, Avis de sortie, les explications et les cumuls affichés.
- Tester pluie faible persistante, pluie modérée persistante, pluie forte brève, cumul nul avec probabilité positive, données manquantes, intervalles qui se chevauchent et intervalles non contigus.

### 2. Créneaux de sortie — regroupement, durée et heures à éviter
- Regrouper les heures Favorables et Possibles consécutives dans des plages cohérentes, même si leur avis horaire diffère.
- Qualifier chaque plage selon son heure la moins favorable ; ne pas présenter une plage comme Favorable si une de ses heures est seulement Possible.
- Séparer les plages défavorables des plages de sortie acceptables afin qu'une seule heure dangereuse ne dégrade pas artificiellement toute une longue plage.
- Conserver explicitement les heures isolées dangereuses sous la forme « Heure à éviter ».
- Regrouper aussi les heures défavorables consécutives en période à éviter.
- Une seule heure consécutive évaluée suffit pour afficher une période.
- Évaluer les 24 heures, y compris la nuit ; le jour/nuit ne modifie pas le classement météo.
- Séparer les périodes aux transitions jour/nuit uniquement pour afficher le bon pictogramme.
- Gérer correctement les passages à minuit et les changements de date de vigilance.
- Chaque heure doit utiliser la vigilance officielle correspondant à sa propre date.
- Les heures avec vigilance ou données essentielles manquantes interrompent une plage ; elles ne sont jamais interprétées comme Favorables.
- Clarifier les heures à éviter et les raisons de leur classement.
- Vérifier que les créneaux proposés correspondent aux conditions réelles sur toute leur durée.

### 3. Vent et rafales — compatibilité des sources et prudence
- Clarifier que MET Norway est actuellement la seule source intégrée fournissant un vent moyen sur 10 minutes compatible avec les seuils Beaufort.
- Ne pas classer les valeurs instantanées Open-Meteo avec des seuils conçus pour un vent moyen de 10 minutes.
- Conserver néanmoins les valeurs instantanées comme signaux indépendants ; ne jamais laisser une valeur dangereuse disparaître dans une moyenne.
- Distinguer le vent moyen et les rafales dans les calculs, les cartes et les explications.
- Conserver la définition propre à chaque rafale : maximum sur 3 secondes pour MET Norway, maximum de l'heure précédente à durée inconnue pour Open-Meteo.
- Conserver le signal fort existant autour de 100 km/h pour les rafales, en précisant qu'il s'agit d'un repère intérieur des terres et non d'un seuil universel.
- Ne pas inventer de seuils intermédiaires de rafales tant que les définitions ne sont pas comparables.
- Réexaminer le rôle de MET Norway lorsqu'il est la seule source compatible et afficher clairement cette limite.
- Vérifier la cohérence entre Avis de sortie et Confort.
- Le repère actuel de 30 km/h dans l'Avis de sortie est un critère de confort opérationnel, pas un seuil officiel de danger ; le conserver distinct des seuils de risque.
- Aucun signal dangereux valide provenant d'un seul modèle ne doit être masqué.

### 4. Confort thermique — température réelle, ressentie et durée
- Rendre le niveau « Très favorable » accessible lorsque les conditions le permettent, sans dégrader artificiellement le risque.
- Réexaminer l'intervalle actuel 0–20 °C classé uniformément « Favorable ».
- Utiliser l'Humidex strictement au-dessus de 15 °C lorsque température et humidité sont valides, conformément à l'indication de Météo-France sur le domaine d'affichage de cet indice.
- Distinguer les niveaux de confort des niveaux de risque Humidex : inconfort et danger ne sont pas la même évaluation.
- Conserver le Windchill uniquement dans le domaine documenté de la formule et avec un vent moyen compatible.
- Distinguer température réelle, température ressentie fournie par le modèle, Humidex et Windchill ; ne pas additionner des indices qui comptent déjà le vent ou l'humidité.
- Étudier l'humidité et la durée d'exposition sans inventer de seuil médical individuel.
- Sur une plage, retenir la condition thermique la moins favorable rencontrée.
- Vérifier que le niveau annoncé correspond aux conditions ressenties et que le risque reste indépendant du confort.
- Aucun nouveau seuil thermique ne doit être activé sans justification et tests.

### 5. Explications des évaluations — traçabilité et cohérence
- Corriger les formulations confuses et les doubles négations.
- Expliquer clairement les raisons des niveaux Favorable, Possible ou À éviter.
- Donner des valeurs vérifiables lorsque c'est pertinent : température réelle, Humidex/Windchill, intensité de pluie, vent moyen compatible, rafales, heure et source.
- Distinguer les valeurs brutes des indices calculés et des seuils utilisés.
- Indiquer explicitement lorsqu'une seule source est compatible avec un calcul.
- Faire correspondre chaque explication aux facteurs qui ont réellement déclenché le niveau.
- Ne pas attribuer une cause à un modèle qui n'a pas fourni la donnée correspondante.
- Signaler les données manquantes, incompatibles ou de définition inconnue.
- Respecter systématiquement la règle du confort le moins favorable et du risque le plus élevé en cas de doute.
- Ne jamais permettre au confort de compenser un risque.

### 6. Majorité des modèles — familles indépendantes
- Réexaminer la règle actuelle des 75 % par fournisseur, qui peut compter plusieurs fois une même famille.
- Étudier et appliquer un vote par familles météorologiques :
  - Météo-France : AROME et ARPEGE ;
  - ECMWF : MET Norway / HRES ;
  - DWD : ICON ;
  - UKMO : Global ;
  - NOAA : GFS / Infoclimat.
- Une famille ne dispose que d'un seul vote par heure, même si elle fournit plusieurs produits.
- Une famille vote « pluie » dès qu'un de ses modèles disponibles prévoit de la pluie ; elle ne vote « sec » que si tous ses modèles disponibles sont secs.
- Appliquer le repère de 75 % aux familles disponibles, avec au moins trois familles ayant des données horaires compatibles.
- Traiter séparément les données manquantes et les sources incompatibles ; ne pas les convertir en vote sec.
- Le GFS Infoclimat sur trois heures ne doit pas être injecté dans un vote horaire si son intervalle n'est pas compatible avec l'heure ; conserver son cumul réel sur sa période.
- Ne jamais laisser une majorité masquer un signal dangereux valide d'un seul modèle.
- Le vote familial sert à l'Avis de sortie ; le moteur Confort/Risque continue de retenir le signal valide le plus défavorable sans moyenne ni vote majoritaire.
- Tester les cas de famille représentée par plusieurs modèles, familles manquantes, sources incompatibles et désaccords.

### Vérification croisée obligatoire des six évolutions
- Une pluie persistante peut dégrader le confort sans que son faible cumul soit assimilé à un danger d'inondation.
- Un vote de familles favorable ne doit jamais effacer une rafale dangereuse ou un orage identifié.
- Une plage Favorable/Possible doit être séparée des heures dangereuses, et recevoir le niveau de son heure la moins favorable.
- Un bon confort thermique ne peut jamais compenser une vigilance officielle élevée ou un signal de risque.
- Les explications doivent refléter les règles réellement appliquées, pas une interprétation simplifiée.
- Une donnée absente ne doit jamais être comptée comme une absence de danger.
- Les passages à minuit doivent préserver le découpage des vigilances par date.

## Évolutions déjà réalisées et retirées de la liste
- Tableau horaire : colonne des modèles fixe.
- Détail : sections des modèles repliables indépendamment, état mémorisé.
- Nom affiché : « Météo 24h ».
- En Bref 6 h/12 h : rafales maximales, nombre de sources avec pluie, heure et sources responsables des écarts.
- Présentation harmonisée des écarts température, pluie et vent ; libellés Min période, Max période, Écart modèles et explication des différences entre étendue et écart entre modèles (PR #140 fusionnée).
- Correction des quantités de pluie nulles et affichage des cumuls Infoclimat.
- Mise à jour intégrée, vérification du certificat de signature et contrôles de publication existants.

Aucune fiabilité statistique, archive météo, station d'observation, marée, sélection automatique du meilleur modèle, AROME 15 minutes, historique Météo-France ou scanner de sécurité supplémentaire n'est prévue : ces pistes ont été abandonnées ou exclues.

## Modification à contrôler lors du test final

Une seule session de test sur le téléphone HONOR, après vérification de la Release finale par l'assistant.

### A. Présentation des écarts En Bref — correction PR #140
- [ ] En Bref 6 h et 12 h affichent les libellés « Min période », « Max période » et « Écart modèles ».
- [ ] Les écarts de température, pluie et vent sont chiffrés et cohérents.
- [ ] Les modèles responsables sont indiqués sans répétition des quantités dans leurs noms.
- [ ] La présentation harmonisée suit le format « Écart [métrique] max : [valeur] [unité] à [heure] ([modèle A] / [modèle B]). »
- [ ] Les écarts ne sont pas confondus avec Max période moins Min période.
- [ ] La pluie n'est comparée que sur des intervalles strictement compatibles ; aucun cumul de trois heures n'est artificiellement ventilé.

### B. Pluie persistante
- [ ] Une pluie faible persistante ne devient pas automatiquement Déconseillée.
- [ ] La dégradation du confort dépend à la fois de l'intensité et de la persistance.
- [ ] Le risque conserve au minimum le niveau prévu par la règle de persistance.
- [ ] Une pluie intense brève conserve son signal défavorable.
- [ ] Les cumuls et leurs intervalles restent exacts.

### C. Créneaux de sortie
- [ ] Les heures Favorables et Possibles voisines sont regroupées.
- [ ] Chaque plage reçoit le niveau de son heure la moins favorable.
- [ ] Les périodes défavorables sont séparées des plages acceptables.
- [ ] Les créneaux d'une seule heure sont affichés lorsqu'ils sont évaluables.
- [ ] Les heures de nuit peuvent être favorables, avec précautions ou à éviter selon la météo.
- [ ] Les pictogrammes ☀️/🌙 correspondent au lever/coucher du soleil de la commune et de la date.
- [ ] Les heures isolées dangereuses sont visibles et les heures dangereuses consécutives sont regroupées.
- [ ] Les transitions jour/nuit ne modifient pas le classement météo.
- [ ] Les périodes traversant minuit sont cohérentes.
- [ ] La vigilance officielle appliquée correspond à chaque date.

### D. Vent et rafales
- [ ] MET Norway est identifié comme seule moyenne de vent compatible avec les seuils actuels.
- [ ] Les vents instantanés ne sont pas présentés comme des moyennes sur 10 minutes.
- [ ] Vent moyen et rafales restent distincts.
- [ ] Les valeurs de rafales et leur définition sont correctement expliquées.
- [ ] Un signal dangereux d'un seul modèle reste visible.
- [ ] Le repère de 30 km/h est compris comme critère de confort de sortie, pas comme vigilance officielle.

### E. Confort thermique
- [ ] Le niveau Très favorable est accessible lorsque les conditions et les indices le permettent.
- [ ] Les valeurs de température réelle et ressentie ne sont pas confondues.
- [ ] Humidex et Windchill sont calculés uniquement dans leurs domaines documentés.
- [ ] L'humidité est prise en compte pour l'Humidex.
- [ ] Les indices ne sont pas additionnés ni comptés deux fois.
- [ ] La durée et les pires heures d'une plage sont correctement prises en compte.

### F. Explications
- [ ] Les raisons affichées correspondent exactement aux facteurs déclencheurs.
- [ ] Les valeurs, unités, heures et sources sont vérifiables.
- [ ] Les données manquantes ou incompatibles sont signalées.
- [ ] Aucune explication ne laisse entendre qu'une donnée absente signifie « aucun danger ».
- [ ] Les niveaux Confort et Risque restent indépendants.

### G. Majorité des modèles
- [ ] AROME et ARPEGE ne comptent que comme une famille Météo-France.
- [ ] MET Norway, DWD/ICON, UKMO et NOAA/GFS sont affectés à leur famille respective lorsque leurs données sont compatibles.
- [ ] Le seuil de 75 % est appliqué aux familles disponibles et non au nombre brut de fournisseurs.
- [ ] Une famille vote pluie si un de ses modèles disponibles prévoit de la pluie.
- [ ] Une donnée manquante ou un intervalle incompatible n'est pas compté comme sec.
- [ ] Un signal dangereux isolé n'est jamais masqué par la majorité.

### H. Confort et Risque — validation finale après les six évolutions
- [ ] Les deux évaluations sont affichées séparément.
- [ ] Le confort retient la condition la moins favorable.
- [ ] Le risque retient le niveau le plus élevé.
- [ ] La vigilance officielle Météo-France reste un plancher absolu, par heure et par date.
- [ ] Une vigilance officielle indisponible ne produit aucun risque numérique rassurant.
- [ ] Avec une vigilance verte, si aucune donnée compatible ne couvre le vent, la température ou la pluie et qu'aucun signal de risque modéré ou supérieur n'est détecté, le risque reste non évaluable ; tout danger déjà détecté reste affiché malgré une autre couverture manquante. Une vigilance jaune/orange/rouge conserve son plancher officiel.
- [ ] Un vent instantané sans moyenne compatible ne reçoit pas artificiellement un seuil de vent moyen ; si aucun autre signal de vent exploitable ne permet l'évaluation, le risque n'est pas présenté comme rassurant.
- [ ] Un bon confort ne compense jamais un risque élevé.
- [ ] En cas de doute, le confort est moins favorable et le risque plus élevé, séparément.

Les points précédemment confirmés (interface générale, tableau horaire, détail repliable et autres contrôles déjà validés) restent retirés de la liste et ne doivent pas être redemandés.

## Étapes à suivre à chaque nouvelle Release

### A — Assistant
1. Terminer les corrections demandées et revoir le diff complet.
2. Exécuter les tests Kotlin/Python, les compilations Debug/Release, l'audit des dépendances et le scan Gitleaks complet.
3. Vérifier l'identifiant Android, la version, le certificat et les artefacts disponibles.
4. Fusionner uniquement les PR dont les contrôles sont réussis.
5. Attendre le build officiel de `main`.
6. Vérifier l'APK officiel, son certificat SHA-256 et son empreinte.
7. Donner le titre exact, le tag exact et la cible de la Release.

### B — Utilisateur
1. Créer et publier la Release GitHub avec le titre et le tag fournis.
2. Joindre l'APK officiel préparé et vérifié.

### C — Assistant puis utilisateur
1. Vérifier que le workflow de publication a réussi.
2. Vérifier l'identifiant Android `fr.meteoverif`, le certificat officiel attendu et le SHA-256 de l'APK.
3. Confirmer que l'APK est prêt pour installation.
4. L'utilisateur installe la version finale et effectue une seule session de test sur HONOR.
5. L'assistant consigne le résultat, retire les tâches terminées du reste à faire et ne prépare que la suite autorisée.

## Règles de conservation
- Ne pas supprimer `main`, les tags ni l'historique des Releases.
- Ne supprimer aucune branche sans présenter la liste et obtenir l'autorisation.
- Conserver la clé de signature officielle.
- Ne pas ajouter de nouvelles fonctionnalités sans demande explicite.
