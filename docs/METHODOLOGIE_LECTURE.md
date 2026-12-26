# Méthodologie de lecture — MeteoVerif

Cette page explique les calculs affichés dans « En Bref », les évaluations Confort/Risque et l'Avis de sortie. Elle décrit le fonctionnement de l'application ; elle ne constitue pas une garantie météorologique.

## « En Bref » — prochaines 6 h et 12 h

Les horizons sont calculés à partir de l'heure de référence de l'application.

- **Température :** les valeurs valides disponibles sont regroupées sur toute la période, tous modèles confondus. Min et Max sont les extrêmes de ces valeurs.
- **Écart de température :** pour chaque heure où au moins deux modèles ont une valeur, calcul de la différence entre le maximum et le minimum des modèles ; l'écran affiche la plus grande différence horaire de la période.
- **Vent :** Min et Max sont les extrêmes des valeurs valides disponibles sur la période. L'écart est la plus grande différence entre modèles à une même heure.
- **Pluie :** chaque source n'est retenue que si ses intervalles de précipitations valides couvrent toute la période, sans trou ni chevauchement, exactement du début à la fin de l'horizon. Les cumuls complets disponibles sont ensuite comparés ; Min et Max indiquent leurs extrêmes et Écart leur différence.
- **Données incomplètes :** un cumul de pluie partiel, un intervalle qui déborde de l'horizon ou une comparaison impossible est écarté. L'écran affiche « — » lorsqu'aucune comparaison exploitable n'est disponible.

Les valeurs Min/Max mélangent les heures et les modèles : elles donnent une enveloppe des prévisions disponibles, pas une prévision unique ni une moyenne. L'écart compare les modèles à heure identique ; il ne correspond pas à l'amplitude min/max de toute la période.

## Confort et Risque

Les deux évaluations sont indépendantes et sont calculées à partir des variables réellement disponibles pour chaque modèle et chaque heure. Elles ne sont plus présentées dans une rubrique séparée de l’application : elles apparaissent dans chaque Avis de sortie, sous les libellés « Confort » et « Risques », avec leur explication respective.

- **Confort :** retient le niveau le moins favorable rencontré dans la période, en tenant compte du vent, de la chaleur ou du froid ressentis, de la pluie et des phénomènes signalés.
- **Risque :** retient le signal de risque le plus élevé crédible. Un signal défavorable d'un modèle n'est pas effacé par la moyenne ou l'accord des autres.
- **Vigilance officielle :** la vigilance départementale Météo-France est un plancher absolu. Le risque MeteoVerif peut être supérieur, jamais inférieur. Vert correspond au niveau 1, jaune au niveau 2, orange au niveau 3 et rouge au niveau 4.
- **Passage de minuit :** chaque heure utilise le bulletin officiel de sa propre date. Le bulletin du jour n'est jamais prolongé automatiquement au lendemain.
- **Vigilance indisponible :** si la vigilance correspondant à la date ou au département ne peut pas être vérifiée, le risque numérique n'est pas affiché et aucun avis de sortie rassurant n'est calculé.
- **Explications automatiques :** les phrases affichées sous les niveaux sont construites à partir des facteurs qui ont effectivement contribué au classement : vent, température ressentie, précipitations, phénomènes signalés et vigilance officielle. Si des données sont incomplètes, l'explication le précise.

Un bon confort ne compense jamais un risque. En cas de doute, le confort le moins favorable et le risque le plus élevé sont retenus séparément.

## Avis de sortie et créneaux

L'Avis de sortie est associé à chaque période continue d'au moins deux heures. Il ne remplace pas les cartes Confort et Risque : il les utilise, avec les signaux horaires de pluie, le vent maximal, les températures ressenties et la vigilance officielle.

### Conditions examinées

- **Pluie :** au moins trois modèles horaires doivent fournir un signal exploitable. Une période favorable ou possible exige qu'au moins 75 % des modèles disponibles ne prévoient pas de pluie (seuil de 0,1 mm et probabilité inférieure à 40 % lorsqu'elle est fournie). Pour être favorable, aucun des modèles horaires disponibles ne doit signaler de pluie ; une minorité de signaux de pluie conduit à « Possible avec précautions ».
- **Vent :** au moins trois valeurs horaires doivent être disponibles ; le vent maximal retenu parmi elles ne doit pas dépasser 30 km/h pour qu'un avis puisse être favorable ou possible.
- **Température :** les niveaux de chaleur et de froid ressentis du moteur Confort/Risque sont réutilisés. Une chaleur ou un froid marqué dégrade l'avis ; un extrême défavorable peut rendre la sortie déconseillée.
- **Confort et risque :** les deux niveaux restent indépendants. Un risque élevé ou très élevé ne peut pas être compensé par un bon confort.
- **Vigilance :** chaque heure doit disposer de la vigilance officielle de sa date. Une vigilance jaune impose au minimum le niveau de risque correspondant ; orange et rouge relèvent davantage le risque.

### Les quatre niveaux

1. **Favorable :** confort favorable, risque très faible, aucun modèle horaire disponible ne signale de pluie, vent maximal au plus égal à 30 km/h et absence d'extrême thermique détecté.
2. **Possible avec précautions :** au moins 75 % des modèles ne prévoient pas de pluie et le risque reste au plus modéré, mais un facteur appelle à la prudence (par exemple vigilance jaune ou signal de pluie minoritaire).
3. **Peu favorable :** moins de 75 % des modèles écartent la pluie, vent supérieur à 30 km/h, confort dégradé ou risque élevé.
4. **Déconseillée :** confort ou risque très défavorable, risque très élevé ou phénomène dangereux identifié.

Si les données essentielles ou la vigilance officielle manquent, l'application affiche qu'aucun avis fiable ne peut être établi plutôt que de produire une appréciation rassurante.

### Regroupement des périodes

Les heures consécutives ayant le même avis sont regroupées. Les créneaux peuvent traverser minuit : la vigilance officielle est vérifiée séparément pour chaque date. Seules les périodes d'au moins deux heures sont conservées. Jusqu'à trois périodes sont affichées, en privilégiant le meilleur niveau d'avis, puis la durée et la proximité.

Les seuils sont des repères prudents de l'application, pas des seuils officiels ni une garantie de sécurité.

## Limites importantes

- Ces critères sont des repères simples de comparaison, pas une prévision garantie ni un conseil de sécurité.
- La couverture et la fraîcheur des données varient selon les modèles et les fournisseurs.
- Les phénomènes localisés ou dangereux ne sont pas tous capturés par ces critères simples.
- La vigilance officielle Météo-France reste prioritaire et n'est jamais remplacée par l'Avis de sortie.
- L'Avis de sortie réutilise les évaluations Confort et Risque ; il ne les moyenne pas et ne peut pas abaisser le plancher officiel.
- Les modèles automatiques ne sont pas validés par un prévisionniste humain dans l'application.

