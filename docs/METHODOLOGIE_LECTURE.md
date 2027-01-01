# Méthodologie de lecture — MeteoVerif

Cette page décrit les calculs réellement utilisés par l'application. Les avis restent indicatifs et ne constituent ni une prévision garantie ni un conseil de sécurité.

## Synthèses — prochaines 6 h, 12 h, 24 h et 48 h

Les cartes sont calculées à partir de l'heure de référence de l'application. Elles présentent les valeurs disponibles dans chaque horizon ; elles ne constituent pas une prévision unique ni une moyenne entre modèles.

- **Température :** les minima et maxima sont calculés à partir des valeurs finies disponibles dans l'horizon.
- **Pluie :** les quantités affichées suivent les données effectivement représentées dans la matrice horaire. Les cumuls Infoclimat/GFS restent des cumuls sur trois heures ; ils ne sont pas répartis artificiellement en valeurs horaires.
- **Vent :** le vent moyen sur 10 minutes de MET Norway reste distinct du vent instantané fourni par les modèles Open-Meteo. Les rafales sont affichées séparément.
- **Écarts entre modèles :** une comparaison n'est faite qu'entre données compatibles portant sur le même instant ou le même intervalle réel.
- **Données absentes ou invalides :** les valeurs non finies, négatives ou indisponibles sont écartées. Un tiret signifie qu'aucune valeur exploitable n'est disponible pour l'indicateur.

## Vigilance officielle Météo-France

La vigilance départementale est reprise du bulletin officiel accessible de Météo-France ; elle n'est pas calculée à partir des modèles météo.

- **Niveau départemental :** l'application reprend le niveau officiel maximal du département pour aujourd'hui et, séparément, pour demain. Elle ne suppose jamais que le niveau du jour s'applique au lendemain.
- **Phénomènes :** le détail reprend les phénomènes publiés pour le département dans les listes jaune, orange et rouge. Chaque phénomène conserve son niveau propre : un même département peut donc avoir plusieurs phénomènes de couleurs différentes. Seuls les phénomènes non verts sont affichés.
- **Détail incomplet :** si un libellé est inconnu ou si l'extraction du bulletin est incomplète, le détail des phénomènes est déclaré indisponible dans son ensemble ; l'application n'affiche pas une liste partielle comme si elle était complète.
- **Cache :** une lecture valide du niveau et les détails associés sont conservés au maximum six heures pour le même département et la même date. Une donnée plus ancienne ou correspondant à une autre date n'est pas réutilisée.
- **Indépendance :** la vigilance officielle et le confort météo sont deux informations distinctes. Dans le résumé de chaque avis, « Confort » et « Vigilance » sont affichés côte à côte ; la vigilance correspond au niveau officiel départemental maximal. Le détail des phénomènes et de leur niveau propre apparaît en complément dans « Pourquoi ? ». Le confort ne peut ni abaisser ni remplacer le niveau officiel.
- **Disposition :** sous les boutons de vigilance, les phénomènes sont répartis en deux colonnes : aujourd'hui à gauche, demain à droite. Les dates étant déjà indiquées au-dessus des boutons, elles ne sont pas répétées dans les listes.

## Confort et explications

Le confort est évalué à partir des prévisions horaires disponibles, notamment le vent, les rafales, la pluie, la température ressentie et les phénomènes météo. Le niveau le moins favorable rencontré est conservé ; une moyenne ne doit pas effacer un signal défavorable crédible. Les explications affichées sont construites à partir des indicateurs qui ont effectivement contribué à la dégradation et précisent, lorsque disponible, la valeur, l'unité et la source.

## Avis de sortie et créneaux

L'avis est évalué heure par heure sur les 24 prochaines heures, de jour comme de nuit. Une seule heure consécutive évaluée suffit pour afficher une période. Les pictogrammes ☀️ et 🌙 indiquent uniquement le moment de la journée ; ils ne modifient jamais l'évaluation météo.

- **Familles utilisées pour le vote horaire :** Météo-France (AROME/ARPEGE), ECMWF (MET Norway), DWD (ICON) et UKMO. AROME et ARPEGE ne constituent donc qu'une seule famille. Infoclimat/GFS n'est pas compté dans le vote horaire, car ses cumuls portent sur trois heures ; son intervalle réel peut toutefois contribuer aux éléments de confort et aux explications, sans être transformé en pluie horaire.
- **Couverture minimale :** sous vigilance verte, l'évaluation ordinaire exige des données compatibles dans au moins deux familles pour les signaux de pluie, de vent et de température, ainsi qu'une couverture suffisante du confort thermique. Si cette couverture manque, l'avis ordinaire reste non évaluable plutôt que d'être considéré comme favorable.
- **Pluie horaire :** une intensité connue d'au moins 0,3 mm/h dans une famille peut imposer des précautions. Si l'intensité n'est pas disponible, le signal de pluie fourni par la source est conservé. Une intensité connue inférieure à 0,3 mm/h ne dégrade pas à elle seule l'avis.
- **Cumul sur la période :** un cumul supérieur à 1 mm dans une famille sur la période regroupée peut faire passer une période dont les avis horaires étaient favorables en « Avec précautions ». Les cumuls restent associés à leurs intervalles réels.
- **Vent et thermique :** un vent maximal toutes sources confondues supérieur à 28 km/h, un confort défavorable ou un niveau thermique défavorable peut imposer des précautions. Le vent instantané n'est pas présenté comme un vent moyen sur dix minutes.
- **Signaux conduisant à « À éviter » :** vigilance orange ou rouge ; forte pluie d'au moins 2,5 mm/h prévue par au moins deux familles ; phénomène dangereux identifié ; niveau thermique maximal ; ou rafale d'au moins 100 km/h. Ces signaux explicites restent visibles même lorsque la vigilance officielle est indisponible.
- **Vigilance jaune :** elle impose « Avec précautions », quel que soit le phénomène, par prudence puisque l'application ne connaît ni le parcours ni l'exposition réelle de la sortie.
- **Vigilance indisponible :** en l'absence de vigilance officielle vérifiable, l'avis ordinaire est non évaluable. Un signal explicite de danger reste néanmoins classé « À éviter » et n'est pas masqué par l'indisponibilité.
- **Regroupement :** les heures consécutives évaluables sont regroupées par catégorie générale (sortie acceptable ou période à éviter), puis la période reçoit le niveau le moins favorable de ses heures. Une transition jour/nuit peut séparer deux périodes uniquement pour afficher le bon pictogramme. Les heures dangereuses isolées sont conservées et les heures dangereuses consécutives sont regroupées.

Les seuils sont des repères opérationnels de l'application, pas des seuils officiels ni une garantie de sécurité. La vigilance officielle et les consignes des autorités restent prioritaires.

## Limites importantes

- La couverture et la fraîcheur des données varient selon les modèles et les fournisseurs.
- Les phénomènes localisés ou dangereux ne sont pas tous capturés par ces critères simples.
- Les modèles automatiques ne sont pas validés par un prévisionniste humain dans l'application.
