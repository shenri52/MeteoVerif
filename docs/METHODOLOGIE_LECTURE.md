# Méthodologie de lecture — MeteoVerif

Cette page explique les calculs affichés dans « En Bref » et la sélection des meilleurs créneaux. Elle décrit le fonctionnement actuel ; elle ne constitue pas une garantie météorologique.

## « En Bref » — prochaines 6 h et 12 h

Les horizons sont calculés à partir de l'heure de référence de l'application.

- **Température :** les valeurs valides disponibles sont regroupées sur toute la période, tous modèles confondus. Min et Max sont les extrêmes de ces valeurs.
- **Écart de température :** pour chaque heure où au moins deux modèles ont une valeur, calcul de la différence entre le maximum et le minimum des modèles ; l'écran affiche la plus grande différence horaire de la période.
- **Vent :** Min et Max sont les extrêmes des valeurs valides disponibles sur la période. L'écart est la plus grande différence entre modèles à une même heure.
- **Pluie :** chaque source n'est retenue que si ses intervalles de précipitations valides couvrent toute la période, sans trou ni chevauchement, exactement du début à la fin de l'horizon. Les cumuls complets disponibles sont ensuite comparés ; Min et Max indiquent leurs extrêmes et Écart leur différence.
- **Données incomplètes :** un cumul de pluie partiel, un intervalle qui déborde de l'horizon ou une comparaison impossible est écarté. L'écran affiche « — » lorsqu'aucune comparaison exploitable n'est disponible.

Les valeurs Min/Max mélangent les heures et les modèles : elles donnent une enveloppe des prévisions disponibles, pas une prévision unique ni une moyenne. L'écart compare les modèles à heure identique ; il ne correspond pas à l'amplitude min/max de toute la période.

## « Meilleurs créneaux pour sortir »

La recherche porte sur les prochaines 24 heures. Elle identifie des plages horaires continues d'au moins deux heures.

### Sources utilisées

Le calcul utilise les cinq sources disposant de précipitations horaires : Météo-France AROME, ARPEGE Europe, DWD ICON, UKMO Global et MET Norway (ECMWF HRES). Infoclimat GFS est exclu de ce calcul, car ses précipitations sont des cumuls sur trois heures et ne sont pas converties artificiellement en valeurs horaires.

### Conditions appliquées à chaque heure

Une heure est considérée favorable si toutes les conditions suivantes sont remplies :

1. Au moins trois modèles fournissent un signal de pluie exploitable.
2. Au moins 75 % des modèles disponibles ne prévoient pas de pluie. Le signal « sans pluie » repose sur le seuil de 0,1 mm et, lorsqu'une probabilité est fournie, une probabilité inférieure à 40 %.
3. Au moins trois modèles fournissent une vitesse de vent exploitable.
4. Le vent maximal parmi les valeurs disponibles est inférieur ou égal à 30 km/h.

Les heures favorables consécutives sont regroupées. Seuls les groupes d'au moins deux heures sont conservés.

### Classement et affichage

Jusqu'à trois créneaux sont affichés. Le classement privilégie d'abord les périodes les plus longues, puis celles dont le vent maximal est le plus faible, puis l'heure de début la plus proche. La température moyenne de la période peut être affichée à titre indicatif, mais elle ne participe pas à la sélection.

Si les données disponibles ne permettent pas de vérifier les critères, aucun créneau n'est proposé. Cela ne signifie pas nécessairement qu'il est impossible de sortir ; cela signifie que les critères de l'application ne sont pas suffisamment remplis ou documentés.

## Limites importantes

- Ces critères sont des repères simples de comparaison, pas une prévision garantie ni un conseil de sécurité.
- La couverture et la fraîcheur des données varient selon les modèles et les fournisseurs.
- Les phénomènes localisés ou dangereux ne sont pas tous capturés par ces critères simples.
- La vigilance officielle Météo-France doit toujours être consultée et n'est jamais remplacée par les meilleurs créneaux.
- Les cartes Confort et Risque constituent une évaluation distincte. Elles ne modifient pas le classement de l'algorithme historique des meilleurs créneaux.
