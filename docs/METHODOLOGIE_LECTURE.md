# Méthodologie de lecture — MeteoVerif

Cette page explique les calculs affichés dans « En Bref », les évaluations Confort et Vigilance et l'Avis de sortie. Elle décrit le fonctionnement de l'application ; elle ne constitue pas une garantie météorologique.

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

## Confort et vigilance officielle

Le confort est calculé à partir des prévisions. La vigilance est reprise directement du bulletin officiel départemental Météo-France. Elles apparaissent séparément dans chaque Avis de sortie, sous les libellés « Confort » et « Vigilance ».

- **Confort :** retient le niveau le moins favorable rencontré dans la période, en tenant compte du vent, de la chaleur ou du froid ressentis, de la pluie et des phénomènes signalés.
- **Vigilance officielle :** le niveau affiché est exactement celui du bulletin Météo-France pour le département et la date concernés : vert, jaune, orange ou rouge. Aucun risque indépendant n'est calculé à partir des modèles et la vigilance n'est ni relevée ni abaissée par le confort.
- **Confort :** retient séparément le niveau le moins favorable rencontré dans les prévisions. Il ne modifie jamais la vigilance officielle.
- **Passage de minuit :** chaque heure utilise le bulletin officiel de sa propre date. Le bulletin du jour n'est jamais prolongé automatiquement au lendemain.
- **Vigilance indisponible :** si le bulletin correspondant à la date ou au département ne peut pas être vérifié, la vigilance reste non évaluée et aucun avis de sortie rassurant n'est calculé. La dernière lecture valable peut être réutilisée pendant six heures, avec son heure de lecture.
- **Explications automatiques :** les phrases affichées sous les niveaux sont construites à partir des facteurs qui ont effectivement contribué au classement : vent, température ressentie, précipitations, phénomènes signalés et vigilance officielle. Si des données sont incomplètes, l'explication le précise.

Le confort et la vigilance restent indépendants : un bon confort ne peut jamais modifier une vigilance jaune, orange ou rouge. En cas de doute, le confort le moins favorable est retenu ; la vigilance reste celle du bulletin officiel.

## Avis de sortie et créneaux

L'Avis de sortie est associé à chaque période continue d'au moins deux heures. Il combine le confort, la vigilance officielle et les signaux horaires de pluie, le vent maximal, les températures ressenties et les phénomènes dangereux. Les créneaux proposés sont entièrement en journée : la nuit n'est pas proposée.

- **Vote horaire :** quatre familles sont utilisées : Météo-France (AROME/ARPEGE), ECMWF (MET Norway), DWD (ICON) et UKMO. Infoclimat/GFS n'est pas compté dans le vote horaire, car ses cumuls de pluie portent sur trois heures ; son cumul reste traité sur son intervalle réel.
- **Couverture :** au moins deux familles indépendantes doivent fournir les données nécessaires pour la pluie, le vent et les températures.
- **Pluie :** un signal horaire de pluie à partir de 0,3 mm/h peut imposer des précautions. Un cumul supérieur à 1 mm sur le créneau, confirmé au sein d'une même famille de modèles, peut également déclencher les précautions ; il est désormais mentionné dans l'explication.
- **Vent :** le vent maximal ne déclenche les précautions qu'au-dessus de 28 km/h (soit dès 29 km/h pour une valeur entière). Une valeur de 22 km/h ne suffit donc pas à elle seule.
- **Température et confort :** les niveaux de chaleur et de froid du moteur de confort sont réutilisés. Le niveau le moins favorable reste retenu.
- **Vigilance :** une vigilance jaune impose des précautions, quel que soit le phénomène jaune. C'est un choix conservateur : l'application ne connaît ni le parcours ni l'exposition exacte de la promenade (par exemple proximité d'un cours d'eau en cas de crues ou exposition à la chaleur en cas de canicule). Orange ou rouge conduit à éviter la sortie. Une vigilance indisponible ou des données essentielles manquantes ne produisent aucun avis rassurant.

Les heures consécutives sont regroupées selon l'avis le moins favorable. Une période doit comporter au moins deux heures continues et ne traverse pas la nuit. Chaque heure utilise le bulletin Météo-France correspondant à sa propre date.

Les seuils sont des repères prudents de l'application, pas des seuils officiels ni une garantie de sécurité.

## Limites importantes

- Ces critères sont des repères simples de comparaison, pas une prévision garantie ni un conseil de sécurité.
- La couverture et la fraîcheur des données varient selon les modèles et les fournisseurs.
- Les phénomènes localisés ou dangereux ne sont pas tous capturés par ces critères simples.
- La vigilance officielle Météo-France reste prioritaire et n'est jamais remplacée par l'Avis de sortie.
- Les modèles automatiques ne sont pas validés par un prévisionniste humain dans l'application.
