# Méthodologie de lecture — MeteoVerif

Cette page explique les calculs affichés dans « En Bref », les évaluations Confort et Vigilance et l'Avis de sortie. Elle décrit le fonctionnement de l'application ; elle ne constitue pas une garantie météorologique.

## Synthèses — prochaines 6 h, 12 h et 24 h

Les trois cartes sont calculées à partir de l'heure de référence de l'application. Elles sont ouvertes par défaut et peuvent être repliées ou dépliées indépendamment. L'état de chaque carte est mémorisé entre les lancements de l'application. La matrice horaire « Prochaines heures » suit le même fonctionnement.

- **Température :** Min et Max correspondent aux valeurs finies disponibles dans les créneaux de l'horizon, tous modèles retenus confondus.
- **Pluie :** les cumuls affichés reproduisent les quantités effectivement visibles dans la matrice horaire. Une quantité n'est retenue que si son heure d'affichage appartient à l'horizon et si la cellule de température correspondante est exploitable. Lorsqu'une source fournit plusieurs valeurs pour une même heure affichée, la dernière valeur retenue par la matrice est utilisée.
- **Infoclimat :** les précipitations GFS sont des cumuls sur trois heures. La carte reprend le montant à l'heure où la matrice le représente ; elle ne le répartit pas artificiellement sur trois heures.
- **Vent :** le vent moyen sur 10 minutes de MET Norway et le vent instantané fourni par les modèles Open-Meteo sont présentés séparément, car leurs définitions ne sont pas directement comparables. Les rafales sont présentées comme un maximum.
- **Écarts entre modèles :** l'écart de température et l'écart de vent instantané sont calculés entre modèles comparables au même instant. Pour la pluie, l'écart compare les montants de sources différentes sur un intervalle strictement identique et valide, situé dans l'horizon.
- **Sources annonçant de la pluie :** le compteur porte sur les sources disposant d'un cumul affichable ; une source est comptée comme annonçant de la pluie à partir de 0,1 mm. Ce compteur ne constitue pas un vote indépendant entre modèles.
- **Données absentes :** les valeurs non finies, négatives ou non disponibles sont écartées. Les tirets signalent qu'aucune valeur exploitable n'est disponible pour l'indicateur concerné.

Les minima et maxima sont une enveloppe des valeurs disponibles, pas une prévision unique ni une moyenne. Les cartes résument les données affichées ; la matrice horaire et le détail par fournisseur restent disponibles pour examiner les échéances et les valeurs individuelles.

## Confort et vigilance officielle

Le confort est calculé à partir des prévisions. La vigilance est reprise directement du bulletin officiel départemental Météo-France. Elles apparaissent séparément dans chaque Avis de sortie, sous les libellés « Confort » et « Vigilance ».

- **Confort :** retient le niveau le moins favorable rencontré dans la période, en tenant compte du vent, de la chaleur ou du froid ressentis, de la pluie et des phénomènes signalés.
- **Vigilance officielle :** le niveau affiché est exactement celui du bulletin Météo-France pour le département et la date concernés : vert, jaune, orange ou rouge. Aucun risque indépendant n'est calculé à partir des modèles et la vigilance n'est ni relevée ni abaissée par le confort.
- **Passage de minuit :** chaque heure utilise le bulletin officiel de sa propre date. Le bulletin du jour n'est jamais prolongé automatiquement au lendemain.
- **Vigilance indisponible :** si le bulletin correspondant à la date ou au département ne peut pas être vérifié, la vigilance reste non évaluée et aucun avis de sortie rassurant n'est calculé. La dernière lecture valable peut être réutilisée pendant six heures, avec son heure de lecture.
- **Phénomènes officiels :** le détail reprend les phénomènes publiés par Météo-France pour le département, séparément pour aujourd'hui et demain : vent, pluie-inondation, orages, crues, neige-verglas, canicule, grand froid, avalanches et vagues-submersion. Un même département peut avoir des phénomènes à plusieurs niveaux ; chaque niveau est conservé. Seuls les phénomènes jaunes, orange ou rouges sont affichés. Un détail incomplet ou contenant un libellé inconnu reste indisponible.
- **Explications automatiques :** les phrases affichées sous les niveaux sont construites à partir des facteurs qui ont effectivement contribué au classement : vent, température ressentie, précipitations, phénomènes signalés et vigilance officielle. Si des données sont incomplètes, l'explication le précise.

Le confort et la vigilance restent indépendants : un bon confort ne peut jamais modifier une vigilance jaune, orange ou rouge. En cas de doute, le confort le moins favorable est retenu ; la vigilance reste celle du bulletin officiel.

## Avis de sortie et créneaux

L'Avis de sortie est évalué heure par heure sur les 24 prochaines heures. Une période continue d'une heure suffit pour être affichée. Il combine le confort, la vigilance officielle et les signaux horaires de pluie, le vent maximal, les températures ressenties et les phénomènes dangereux. Les heures de jour comme de nuit sont évaluées ; les pictogrammes ☀️/🌙 indiquent uniquement le moment de la journée et ne modifient pas le classement météo.

- **Vote horaire :** quatre familles sont utilisées : Météo-France (AROME/ARPEGE), ECMWF (MET Norway), DWD (ICON) et UKMO. Infoclimat/GFS n'est pas compté dans le vote horaire, car ses cumuls de pluie portent sur trois heures ; son cumul reste traité sur son intervalle réel.
- **Couverture :** au moins deux familles indépendantes doivent fournir les données nécessaires pour la pluie, le vent et les températures.
- **Pluie :** un signal horaire de pluie à partir de 0,3 mm/h peut imposer des précautions. Un cumul supérieur à 1 mm sur le créneau, confirmé au sein d'une même famille de modèles, peut également déclencher les précautions ; il est désormais mentionné dans l'explication.
- **Vent :** le vent maximal ne déclenche les précautions qu'au-dessus de 28 km/h (soit dès 29 km/h pour une valeur entière). Une valeur de 22 km/h ne suffit donc pas à elle seule.
- **Température et confort :** les niveaux de chaleur et de froid du moteur de confort sont réutilisés. Le niveau le moins favorable reste retenu.
- **Vigilance :** une vigilance jaune impose des précautions, quel que soit le phénomène jaune. C'est un choix conservateur : l'application ne connaît ni le parcours ni l'exposition exacte de la promenade (par exemple proximité d'un cours d'eau en cas de crues ou exposition à la chaleur en cas de canicule). Orange ou rouge conduit à éviter la sortie. Une vigilance indisponible ou des données essentielles manquantes ne produisent aucun avis rassurant.

Les heures consécutives de même catégorie sont regroupées selon l'avis le moins favorable. Une seule heure évaluée suffit. Les heures dangereuses isolées sont conservées et les heures dangereuses consécutives sont regroupées en une plage continue. Une transition jour/nuit peut séparer les périodes uniquement pour adapter le pictogramme ; elle ne change pas l'avis météo. Chaque heure utilise le bulletin Météo-France correspondant à sa propre date.

Les seuils sont des repères prudents de l'application, pas des seuils officiels ni une garantie de sécurité.

## Limites importantes

- Ces critères sont des repères simples de comparaison, pas une prévision garantie ni un conseil de sécurité.
- La couverture et la fraîcheur des données varient selon les modèles et les fournisseurs.
- Les phénomènes localisés ou dangereux ne sont pas tous capturés par ces critères simples.
- La vigilance officielle Météo-France reste prioritaire et n'est jamais remplacée par l'Avis de sortie.
- Les modèles automatiques ne sont pas validés par un prévisionniste humain dans l'application.
