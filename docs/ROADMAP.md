# Feuille de route — MeteoVerif

Mise à jour : 1er janvier 2027.

## État du projet

- Version technique présente sur `main` : **0.20.22**, versionCode **75**.
- La version 0.20.22 (versionCode 75) constitue la base actuellement publiée et validée sur le téléphone HONOR.
- La prochaine release visée est la **0.20.23** ; son tag sera `v0.20.23`, sous réserve de la validation finale du contenu et du bump de version.
- Aucune évolution fonctionnelle nouvelle n'est considérée comme engagée tant qu'elle n'a pas été explicitement retenue.

## Reste à faire

### Préparation de la release 0.20.23
- [ ] Regrouper les prochaines corrections et évolutions explicitement retenues dans une branche fonctionnelle dédiée.
- [ ] Mettre à jour README, À propos, architecture, méthodologie et feuille de route avec le comportement réellement livré.
- [ ] Vérifier la cohérence du code, des tests, de la documentation et des notes de release avant le bump de version.
- [ ] Préparer le bump de version dans une PR séparée, une fois le contenu fonctionnel arrêté.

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

## À étudier

- **WorkManager pour le mécanisme de mise à jour APK :** étudier une migration du flux actuel uniquement dans une intervention dédiée, sans la mélanger aux évolutions météo ou aux mises à jour de dépendances.
- **Nettoyage des APK téléchargés par le mécanisme intégré :** lors d'une future intervention sur le programme de mise à jour, vérifier que l'APK téléchargé est supprimé après confirmation d'une installation réussie. Ne pas confondre ces fichiers avec les APK de test téléchargés manuellement depuis les artefacts GitHub Actions.

## Évolutions déjà réalisées

### Évolutions antérieures déjà réalisées
- Tableau horaire : colonne des modèles fixe.
- Détail : sections des modèles repliables indépendamment, état mémorisé.
- Nom affiché : « Météo 24h ».
- En Bref 6 h/12 h : rafales maximales, nombre de sources avec pluie, heure et sources responsables des écarts.
- Présentation harmonisée des écarts température, pluie et vent ; libellés Min période, Max période, Écart modèles et explication des différences entre étendue et écart entre modèles (PR #140 fusionnée).
- Correction des quantités de pluie nulles et affichage des cumuls Infoclimat.
- Mise à jour intégrée, vérification du certificat de signature et contrôles de publication existants.

Aucune fiabilité statistique, archive météo, station d'observation, marée, sélection automatique du meilleur modèle, AROME 15 minutes, historique Météo-France ou scanner de sécurité supplémentaire n'est prévue : ces pistes ont été abandonnées ou exclues.

- **PR #187 — Comptage de vigilance :** un département n'est compté qu'au niveau maximal ; les recouvrements entre listes jaune, orange et rouge ne gonflent plus les totaux.
- **PR #188 — Avis de sortie :** correction des avis entièrement vides, évaluation sur 24 heures jour et nuit, conservation des créneaux évaluables d'une heure et distinction jour/nuit sans effet sur le classement météo.
- **PR #190 et #192 — Documentation des sorties :** mise à jour des explications sur les créneaux d'une heure et l'évaluation jour/nuit.
- **PR #191 — Cache météo :** réutilisation d'un cache uniquement lorsque ses échéances couvrent encore les créneaux demandés ; les données réutilisées sont signalées comme anciennes.
- **PR #193 — Phénomènes de vigilance :** extraction des phénomènes officiels pour aujourd'hui et demain, conservation de leur niveau individuel, affichage des seuls phénomènes non verts et ajout de ces informations aux explications des avis.
- **PR #194 — Préparation 0.20.22 :** versionName 0.20.22 et versionCode 75.

## Modification à contrôler lors du test final

Une seule session sur le téléphone HONOR, après vérification de l'APK officiel de la version 0.20.23.

- [ ] L'application s'installe et démarre sans régression.
- [ ] La vigilance départementale du jour et du lendemain correspond au bulletin officiel.
- [ ] Les phénomènes non verts sont affichés avec leur niveau individuel ; un département peut présenter plusieurs couleurs.
- [ ] Aucun phénomène vert n'est affiché.
- [ ] Si le détail officiel est incomplet ou non reconnu, l'application indique qu'il est indisponible au lieu d'afficher une liste partielle.
- [ ] Les explications « Pourquoi ? » reprennent les phénomènes officiels pertinents et leur niveau.
- [ ] Les avis couvrent les 24 heures, y compris la nuit, sans que le pictogramme jour/nuit change le classement météo.
- [ ] Les créneaux évaluables d'une heure sont conservés.
- [ ] Les heures isolées à éviter restent visibles et les heures dangereuses consécutives sont regroupées.
- [ ] Les périodes qui traversent minuit utilisent la vigilance de leur date respective.
- [ ] Les données météo en cache ne sont réutilisées que si leurs échéances correspondent encore aux heures demandées ; leur ancienneté est indiquée.
- [ ] Les tableaux, synthèses, détails des fournisseurs et fonctions existantes ne présentent pas de régression.

## Étapes à suivre à chaque nouvelle Release

### A — Assistant
1. Terminer les évolutions retenues et revoir le diff complet.
2. Mettre à jour la documentation en fonction du comportement réellement intégré.
3. Exécuter les tests Kotlin/Python, les compilations Android Debug et Release, les contrôles de dépendances et le scan Gitleaks sur l'historique complet.
4. Vérifier qu'aucun changement non demandé n'affecte les fournisseurs, les API, l'identité Android, la signature ou le mécanisme de mise à jour.
5. Fusionner les PR uniquement après réussite des contrôles.
6. Préparer le bump de version dans une PR distincte, puis attendre le build officiel de `main`.
7. Vérifier l'APK officiel, son identifiant Android `fr.meteoverif`, sa version, son certificat SHA-256 attendu (`9c7db8b25984308c3b50898a3ac51d3aa4cacff375f9801b26890a52172c1757`) et son empreinte.
8. Communiquer le titre, le tag et l'APK exacts à utiliser pour la release.

### B — Utilisateur
1. Publier la GitHub Release avec le titre et le tag communiqués.
2. Joindre l'APK officiel vérifié.

### C — Assistant puis utilisateur
1. Vérifier la réussite du workflow de publication et la présence de l'APK attaché.
2. Vérifier une dernière fois la signature, la version et l'empreinte.
3. Confirmer que l'APK est prêt pour installation.
4. L'utilisateur installe la version finale sur le téléphone HONOR et effectue une seule session de test.
5. L'assistant consigne les résultats et clôture les points validés.

## Règles de conservation

- Ne jamais modifier `main` directement : passer par une PR.
- Ne pas supprimer `main`, les tags ni l'historique des Releases.
- Ne supprimer une branche fusionnée qu'après vérification qu'elle est bien intégrée.
- Conserver la clé de signature officielle et ne jamais la remplacer.
- Ne pas réintroduire les évolutions explicitement abandonnées sans nouvelle demande.
