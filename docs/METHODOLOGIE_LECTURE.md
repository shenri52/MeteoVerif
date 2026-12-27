# Méthodologie de lecture — MeteoVerif

Cette page explique les calculs affichés dans « En Bref », les évaluations Confort/Risque et l'Avis de sortie. Elle décrit le fonctionnement de l'application ; elle ne constitue pas une garantie météorologique.

## « En Bref » — prochaines 6 h et 12 h

Les horizons sont calculés à partir de l'heure de référence de l'application.

- **Température :** les valeurs valides disponibles sont regroupées sur toute la période, tous modèles confondus. Min et Max sont les extrêmes de ces valeurs.
- **Écart de température :** pour chaque heure où au moins deux modèles ont une valeur, calcul de la différence entre le maximum et le minimum des modèles ; l'écran affiche la plus grande différence horaire de la période.
- **Vent :** Min et Max sont les extrêmes des valeurs valides disponibles sur la période. L'écart est la plus grande différence entre modèles à une même heure.
- **Pluie :** une source est comparable seulement si ses intervalles valides couvrent exactement toute la période, sans trou ni chevauchement. Les cumuls complets des sources comparables sont ensuite additionnés puis comparés.
- **Sources avec cumul complet :** le nombre affiché indique combien de sources sur les six disposent d'un cumul exploitable pour tout l'horizon.
- **Pluie prévue :** le rapport « x/y sources comparables » compte les cumuls complets supérieurs ou égaux à 0,1 mm. Il ne mesure pas un accord entre tous les modèles et ne signifie pas que les sources sont indépendantes.
- **Écart des cumuls de pluie :** différence entre le cumul complet le plus élevé et le plus faible. L'écran indique les deux montants et les sources correspondantes. Il faut au moins deux sources avec un cumul complet ; sinon l'écart est indisponible. Comme pour les autres indicateurs, l'écart apparaît dans la colonne « Écart ». Sa signification est toutefois propre à la pluie : il compare les cumuls totaux de l'horizon entre sources. Pour la température et le vent, l'écart affiché est la plus grande divergence entre sources observée à une même heure.
- **Données incomplètes :** un cumul partiel, un intervalle qui déborde de l'horizon ou une comparaison impossible est écarté. L'écran l'indique au lieu de présenter une valeur calculée à tort.

**Cas particulier d'Infoclimat :** GFS fournit ici des cumuls sur trois heures, pas trois quantités horaires distinctes. L'affichage dans la matrice conserve le comportement de la version 0.19.0 : le signal du cumul est reporté sur les trois heures couvertes. Il ne faut donc pas interpréter chaque goutte comme une quantité horaire indépendante. Dans le détail fournisseur, la valeur reste identifiée comme un cumul sur trois heures.

Les valeurs Min/Max mélangent les sources sur toute la période : elles donnent une enveloppe des cumuls disponibles, pas une prévision unique ni une moyenne.

## Confort et Risque

Les deux évaluations sont indépendantes et sont calculées à partir des variables réellement disponibles pour chaque modèle et chaque heure. Elles apparaissent dans chaque Avis de sortie, sous les libellés « Confort » et « Risques », avec leur explication respective.

- **Confort :** retient le niveau le moins favorable rencontré dans la période, en tenant compte du vent, de la chaleur ou du froid ressentis, de la pluie et des phénomènes signalés.
- **Risque :** retient le signal de risque le plus élevé crédible. Un signal défavorable d'un modèle n'est pas effacé par la moyenne ou l'accord des autres.
- **Vigilance officielle :** la vigilance départementale Météo-France est un plancher absolu. Le risque MeteoVerif peut être supérieur, jamais inférieur. Vert correspond au niveau 1, jaune au niveau 2, orange au niveau 3 et rouge au niveau 4.
- **Passage de minuit :** chaque heure utilise le bulletin officiel de sa propre date. Le bulletin du jour n'est jamais prolongé automatiquement au lendemain.
- **Vigilance indisponible :** si la vigilance correspondant à la date ou au département ne peut pas être vérifiée, le risque numérique n'est pas affiché et aucun avis de sortie rassurant n'est calculé.
- **Explications automatiques :** les phrases affichées sous les niveaux sont construites à partir des facteurs qui ont effectivement contribué au classement : vent, température ressentie, précipitations, phénomènes signalés et vigilance officielle. Si des données sont incomplètes, l'explication le précise.

Un bon confort ne compense jamais un risque. En cas de doute, le confort le moins favorable et le risque le plus élevé sont retenus séparément.

## Avis de sortie et créneaux

L'Avis de sortie est associé à chaque période continue d'au moins deux heures. Il combine les niveaux Confort et Risque calculés séparément, la vigilance officielle, les signaux horaires de pluie, le vent maximal et les températures ressenties.

- **Pluie :** au moins trois modèles horaires doivent fournir un signal exploitable. Une période favorable ou possible exige qu'au moins 75 % des modèles disponibles ne prévoient pas de pluie (seuil de 0,1 mm et probabilité inférieure à 40 % lorsqu'elle est fournie).
- **Vent :** au moins trois valeurs horaires doivent être disponibles ; le vent maximal retenu parmi elles ne doit pas dépasser 30 km/h pour qu'un avis puisse être favorable ou possible.
- **Température :** les niveaux de chaleur et de froid ressentis du moteur Confort/Risque sont réutilisés.
- **Confort et risque :** les deux niveaux restent indépendants. Un risque élevé ou très élevé ne peut pas être compensé par un bon confort.
- **Vigilance :** chaque heure doit disposer de la vigilance officielle de sa date. Une vigilance jaune impose au minimum le niveau de risque correspondant ; orange et rouge relèvent davantage le risque.

Les heures consécutives ayant le même avis sont regroupées. Les créneaux peuvent traverser minuit : la vigilance officielle est vérifiée séparément pour chaque date. Seules les périodes d'au moins deux heures sont conservées.

Les seuils sont des repères prudents de l'application, pas des seuils officiels ni une garantie de sécurité.

## Limites importantes

- Ces critères sont des repères simples de comparaison, pas une prévision garantie ni un conseil de sécurité.
- La couverture et la fraîcheur des données varient selon les modèles et les fournisseurs.
- Les phénomènes localisés ou dangereux ne sont pas tous capturés par ces critères simples.
- La vigilance officielle Météo-France reste prioritaire et n'est jamais remplacée par l'Avis de sortie.
- Les modèles automatiques ne sont pas validés par un prévisionniste humain dans l'application.
