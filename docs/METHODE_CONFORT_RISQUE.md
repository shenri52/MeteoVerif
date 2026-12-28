# Méthode Confort / Risque — spécification de travail

Mise à jour : 26 décembre 2026.

## Objectif et limites

La fonctionnalité évalue les conditions météo prévues sur les prochaines 24 heures et repère des créneaux continus d'au moins deux heures. Elle ne constitue ni une prévision officielle, ni un bulletin de vigilance, ni une expertise humaine. Les résultats sont des estimations automatisées à partir de modèles numériques.

MeteoVerif ne dispose d'aucune relecture ou validation par un prévisionniste. Plusieurs modèles concordants ne remplacent pas cette expertise. À l'inverse, Météo-France indique que la Vigilance est déterminée de manière collégiale par ses prévisionnistes, en croisant les modèles, les scénarios et la sensibilité locale des territoires. Le niveau officiel est donc un garde-fou de sécurité obligatoire.

Les niveaux MeteoVerif sont des indicateurs météorologiques généraux. Ils ne constituent pas un avis médical, ne garantissent pas la sécurité d'une activité et ne remplacent pas les consignes officielles.

## Deux évaluations indépendantes

- **Confort :** quatre niveaux, de Très favorable à Déconseillé. Il décrit l'agrément des conditions.
- **Risque :** quatre niveaux, de Très faible à Très élevé. Il décrit les dangers météorologiques potentiels.

Un bon confort ne peut jamais diminuer le risque. Le niveau de risque d'un créneau est déterminé séparément, à partir du phénomène le plus défavorable et de l'heure la plus défavorable du créneau.

## Plancher officiel Météo-France — règle impérative

Correspondance directe de la vigilance départementale maximale : vert → risque 1 ; jaune → risque 2 ; orange → risque 3 ; rouge → risque 4.

Pour chaque heure, le risque MeteoVerif est au minimum égal au niveau officiel applicable à la date locale et au département. Il peut lui être égal ou supérieur, jamais inférieur. Si les modèles calculent un niveau inférieur, il est relevé au niveau officiel. Une bonne moyenne ou l'accord de plusieurs modèles ne peut pas abaisser ce plancher.

Le calcul doit sélectionner le bulletin du bon jour et vérifier la date inscrite dans l'en-tête de chaque bulletin. Un en-tête absent, périmé ou dont la date ne correspond pas au jour attendu rend ce niveau indisponible. Un créneau qui traverse minuit doit utiliser la vigilance d'aujourd'hui pour les heures d'aujourd'hui et celle de demain pour les heures de demain, y compris au changement d'année. Ne jamais prolonger automatiquement le bulletin du jour au lendemain.

Si le niveau officiel applicable n'est pas disponible ou ne peut pas être interprété sans ambiguïté, ne pas supposer le vert et ne pas afficher de niveau de risque numérique : afficher « Risque non évaluable — vigilance officielle indisponible ». Les données de prévision peuvent rester consultables, mais aucune carte ne doit laisser croire que le plancher a été vérifié.

Avec une vigilance verte, si aucune donnée compatible ne permet d'évaluer au moins un phénomène essentiel (vent, température ou pluie) et qu'aucun signal de risque modéré ou supérieur n'a été détecté, le risque reste non évaluable. Un signal de risque modéré ou supérieur déjà détecté reste affiché même si une autre couverture manque. Une vigilance jaune, orange ou rouge conserve son niveau officiel comme plancher, même si les modèles sont incomplets.

## Agrégation prudente des modèles

1. Préserver les données de chaque modèle et leur horodatage exact ; ne pas calculer une moyenne globale pour décider du risque.
2. Évaluer séparément chaque phénomène et chaque variable pertinente.
3. Un signal dangereux valide d'un modèle ne doit pas être effacé par des modèles plus favorables. L'expliquer comme signal isolé si les autres modèles divergent.
4. En cas d'incertitude ou de désaccord, retenir le confort moins favorable et le risque plus élevé.
5. Une donnée absente n'est jamais interprétée comme une condition sûre. Si une variable indispensable manque, limiter la conclusion et l'indiquer.
6. Ne pas traiter les modèles comme des votes statistiquement indépendants : identifier le modèle réel derrière chaque flux et ses limites.
7. Évaluer la durée : un phénomène bref et un phénomène persistant ne doivent pas être décrits comme équivalents, sans pour autant ignorer une rafale ou un épisode intense de courte durée.

## Phénomènes et repères chiffrés proposés

Les seuils ci-dessous sont des repères opérationnels proposés pour MeteoVerif. Ils ne sont pas des seuils officiels français de vigilance, ne prédisent pas à eux seuls les dommages et devront être testés sur des cas réels avant toute activation. Les seuils de confort et de risque sont distincts.

### Vent

Évaluer séparément le vent moyen et les rafales. Pour chaque heure, conserver le maximum des signaux de risque valides, sans substituer une moyenne de modèles au signal le plus défavorable. Distinguer inconfort et danger, et tenir compte de la durée du vent soutenu.

Météo-France distingue le vent moyen (moyenne sur 10 minutes, mesurée à 10 m) et la rafale maximale. Un vent moyen atteignant 89 km/h correspond au début de la force 10 Beaufort et est qualifié de vent violent, mais Météo-France précise que le seuil varie selon les régions, notamment sur les littoraux et dans le Sud-Est. Pour les rafales, Météo-France indique environ 100 km/h dans l'intérieur des terres, avec des seuils plus élevés dans certaines régions. Ces valeurs sont des repères de danger, pas des seuils universels pour tous les départements ni des seuils d'inconfort.

Depuis juin 2026, Météo-France qualifie les rafales observées à partir du maximum des moyennes sur 3 secondes. Les variables de vent utilisées par MeteoVerif n'ont toutefois pas toutes la même définition selon leur fournisseur :

- **Open-Meteo** décrit `wind_speed_10m` comme une valeur instantanée à 10 m et `wind_gusts_10m` comme le maximum de l'heure précédente. Sa documentation générale ne précise pas la durée de moyennage utilisée pour cette rafale. Il ne faut donc pas lui attribuer automatiquement la définition Météo-France de 3 secondes.
- **MET Norway / Locationforecast** décrit `wind_speed` comme un vent moyen sur 10 minutes à 10 m et `wind_speed_of_gust` comme la rafale maximale de la période, moyennée sur 3 secondes à 10 m. Cette définition de durée est cohérente avec la référence de rafale 3 secondes de Météo-France, mais ne garantit pas une équivalence complète des méthodes de prévision.
- Pour toute autre source ou évolution d'API, vérifier la documentation de la variable réellement consommée avant de lui attribuer une définition.

**Compatibilité avec les seuils :** les plages Beaufort ci-dessous décrivent un vent moyen, et ne doivent être appliquées qu'à une variable dont la définition est compatible avec une moyenne de référence sur 10 minutes à 10 m. Dans l'intégration actuelle, la variable MET Norway répond à cette définition. La vitesse Open-Meteo est documentée comme instantanée : elle ne doit pas être classée directement avec les seuils Beaufort de vent moyen. La sémantique du vent Infoclimat doit être vérifiée avant tout classement. Une valeur non compatible reste consultable comme signal brut, mais ne reçoit pas artificiellement un niveau Beaufort.

Les rafales Open-Meteo sont le maximum de l'heure précédente, sans durée de moyennage documentée. Une valeur d'environ 100 km/h ou plus peut être conservée comme signal d'alerte fort, mais ne doit pas être présentée comme une rafale observée moyenne sur 3 secondes. Les valeurs inférieures ne doivent pas recevoir de seuil intermédiaire inventé. Si la sémantique d'une variable est inconnue, l'incertitude doit être signalée et ne doit jamais être interprétée comme une absence de danger.

**Confort lié au vent moyen — repères Beaufort :**

| Niveau | Vent moyen | Libellé MeteoVerif |
|---|---:|---|
| 1 | 0 à 19 km/h | Très favorable |
| 2 | 20 à 28 km/h | Favorable |
| 3 | 29 à 38 km/h | Peu favorable |
| 4 | 39 km/h et plus | Très gênant |

Ces limites reprennent des plages de la force Beaufort à titre de repères de gêne générale. Elles ne signifient pas qu'une activité est automatiquement déconseillée à partir de 39 km/h.

**Risque lié au vent moyen — repères Beaufort et danger :**

| Niveau | Vent moyen |
|---|---:|
| 1 | Moins de 50 km/h |
| 2 | 50 à 61 km/h |
| 3 | 62 à 88 km/h |
| 4 | 89 km/h et plus |

Une rafale prévue d'environ 100 km/h ou plus dans l'intérieur des terres constitue un signal de danger fort et peut relever le risque au niveau 4. Ce repère doit être contextualisé selon la région. Les rafales inférieures restent conservées comme signal séparé ; aucune moyenne horaire ne doit effacer leur maximum. Les seuils intermédiaires propres aux rafales ne sont pas fixés tant que leur définition n'est pas homogène entre fournisseurs.

Conserver la valeur, l'unité, l'heure, la source et la sémantique documentée de chaque variable. Une absence de rafales chez un fournisseur ne signifie pas rafales nulles. Ne pas inventer une correction littorale, montagnarde ou régionale sans donnée géographique fiable et règle documentée. Le niveau officiel Météo-France reste le plancher.

Sources vent :
- Météo-France, « Vent : quels dangers et comment s'en protéger » : https://meteofrance.com/vigilance-et-securite/vent-quels-dangers-et-comment-sen-proteger
- Vigilance Météo-France, « Dangers météorologiques Vent » : https://vigilance.meteofrance.fr/fr/dangers-meteorologiques-vent
- Météo-France, « Comment la Vigilance est-elle élaborée ? » : https://meteofrance.com/vigilance-et-securite/comment-la-vigilance-de-meteo-france-est-elle-elaboree
- Météo-France, « Météo-France adopte une nouvelle référence pour les rafales » : https://meteofrance.fr/missions/observer-prevoir/meteo-france-adopte-une-nouvelle-reference-pour-les-rafales
- Open-Meteo, documentation des variables de prévision : https://open-meteo.com/en/docs
- MET Norway, Locationforecast data model : https://docs.api.met.no/doc/locationforecast/datamodel

### Température : chaleur et froid

La température ressentie dépend de la température de l'air, du vent, de l'humidité, du rayonnement solaire, mais aussi des vêtements, de l'activité et de l'acclimatation. Un indice ressenti reste donc une approximation pour une personne moyenne.

La température apparente Open-Meteo combine refroidissement éolien, humidité relative et rayonnement solaire. Elle n'est pas identique à l'Humidex ni au Windchill. Pour éviter de compter deux fois le vent ou l'humidité, ne pas additionner ces indices ni les traiter comme des mesures interchangeables.

**Chaleur — Humidex comme repère complémentaire :**

L'Humidex combine température de l'air et humidité (via le point de rosée). La formule de référence d'Environnement et Changement climatique Canada est :

- Humidex = T + 0,5555 × (e − 10)
- e = 6,11 × exp(5417,753 × (1/273,15 − 1/Td))
- T est la température de l'air en °C ; Td est le point de rosée en kelvins ; e est la pression de vapeur en hPa.

Le point de rosée peut être calculé à partir de la température et de l'humidité relative disponibles. L'implémentation peut calculer directement la pression de vapeur par l'approximation de Magnus : e = (HR / 100) × 6,112 × exp(17,62 × T / (243,12 + T)), avec HR en pourcentage et T en °C. Cette approximation est ensuite injectée dans la formule Humidex ci-dessus. L'Humidex ne prend pas en compte le rayonnement solaire ni le vent. Il sert donc d'indicateur de chaleur humide, pas de mesure complète du stress thermique. Les catégories canadiennes grand public fournissent les repères suivants :

| Niveau | Humidex | Interprétation |
|---|---:|---|
| Repère de risque | Humidex | Interprétation |
|---|---:|---|
| 1 — très faible | Moins de 30 | Peu ou pas de risque identifié par cet indice |
| 2 — modéré | 30 à 39 | Inconfort lié à la chaleur humide |
| 3 — élevé | 40 à 45 | Grand inconfort ; efforts à limiter |
| 4 — très élevé | 46 et plus | Danger possible lié à la chaleur |

Pour le confort, MeteoVerif distingue davantage les niveaux : moins de 20 = Très favorable ; de 20 à moins de 30 = Favorable ; de 30 à moins de 40 = Peu favorable ; 40 et plus = Déconseillé. Cette graduation décrit l'inconfort et ne modifie pas séparément les catégories de risque ci-dessus.

Ces repères proviennent d'Environnement Canada ; ils ne sont pas les seuils de vigilance canicule français. Ils ne remplacent pas les seuils biométéorologiques départementaux de Météo-France.

**Froid — Windchill comme repère d'exposition :**

Le Windchill combine température de l'air et vitesse du vent à 10 m. La formule canadienne standard est documentée pour une température de l'air inférieure ou égale à 0 °C et un vent d'au moins 5 km/h :

W = 13,12 + 0,6215 × T − 11,37 × V^0,16 + 0,3965 × T × V^0,16

Pour un vent supérieur à 0 et inférieur à 5 km/h, Environnement Canada documente une formule distincte :

W = T + [(-1,59 + 0,1345 × T) / 5] × V

Par vent nul, W = T. T est la température de l'air en °C ; V est la vitesse du vent à 10 m en km/h. Le résultat est un indice sans unité, exprimé sur une échelle comparable à des degrés Celsius. Ne pas appliquer les formules hors de leur domaine documenté. Les catégories canadiennes de risque d'exposition au froid donnent les repères suivants :

| Niveau de risque | Windchill |
|---|---:|
| 1 — faible | −9 et plus |
| 2 — modéré | −10 à −27 |
| 3 — élevé | −28 à −39 |
| 4 — très élevé ou plus | −40 et moins |

Ces catégories concernent le risque d'exposition au froid, notamment pour la peau exposée ; elles ne sont pas une vigilance française et ne remplacent pas les protections adaptées à la durée d'exposition. Pour le seul classement du confort, utiliser les repères plus progressifs suivants : niveau 1 au-dessus de 0 ; niveau 2 de −1 à −9 ; niveau 3 de −10 à −27 ; niveau 4 à −28 et moins. Cette transposition décrit l'inconfort thermique, pas le niveau de risque sanitaire. Entre 0 °C et 15 °C inclus à la borne haute (0 °C exclu), faute d'un indice froid ou chaud adapté dans cette méthode, la contribution thermique reste Favorable (confort 2, risque 1). Au-dessus de 15 °C, l'Humidex est calculé si l'humidité est valide ; sous 15 °C, aucun indice de chaleur n'est appliqué. Cette limite de calcul s'appuie sur l'indication de Météo-France selon laquelle l'Humidex est affiché au-dessus de 15 °C. Cette convention n'est pas un seuil de vigilance et ne signifie pas que les autres phénomènes sont sans danger.

**Application dans MeteoVerif :**

- Calculer Humidex strictement au-dessus de 15 °C lorsque les données nécessaires sont disponibles, conformément au domaine d'affichage indiqué par Météo-France ; la formule et les catégories de référence restent celles documentées par Environnement et Changement climatique Canada.
- Calculer Windchill uniquement dans son domaine documenté et uniquement avec une vitesse du vent à 10 m dont la définition temporelle est compatible avec la formule. Utiliser la formule standard à partir de 5 km/h, la formule basse vitesse entre 0 et 5 km/h et la température de l'air par vent nul. Dans l'intégration actuelle, la variable MET Norway est compatible ; la vitesse instantanée Open-Meteo ne doit pas être utilisée directement dans cette formule. Vérifier la sémantique Infoclimat avant utilisation. Ne jamais utiliser les rafales à la place du vent moyen.
- Pour les sources sans vent moyen compatible, ne pas inventer de Windchill numérique. La température apparente Open-Meteo reste un signal de contrôle, mais ses seuils ne sont pas ceux du Windchill ; si elle diverge fortement des autres indicateurs, signaler l'incertitude sans la convertir arbitrairement en niveau.
- Évaluer séparément chaleur et froid ; retenir le signal thermique le plus défavorable pour le niveau de confort et le plus élevé pour le risque.
- Les sources Open-Meteo fournissent aussi une température apparente, mais cet indice n'est pas interchangeable avec Humidex ou Windchill. Le conserver comme information de contrôle, sans lui appliquer directement les seuils de ces deux indices ni additionner leurs effets.
- MET Norway et Infoclimat ne fournissent pas actuellement de température apparente dans l'intégration. L'absence de cette variable ne vaut pas absence de risque ; les indices calculables à partir des autres variables disponibles restent évalués.
- La vigilance canicule et grand froid est départementale et prend en compte la durée, le climat local et les conséquences sanitaires. La vigilance officielle reste le plancher obligatoire.

Sources température :
- Météo-France, « Qu'est-ce que la température ressentie ? » : https://meteofrance.com/meteo-a-z/quest-ce-que-la-temperature-ressentie
- Météo-France, « Qu'est-ce que la Vigilance canicule ? » : https://meteofrance.com/vigilance-et-securite/quest-ce-que-la-vigilance-canicule
- Ministère de la Santé, gestion sanitaire des vagues de chaleur : https://sante.gouv.fr/sante-et-environnement/risques-climatiques/article/la-gestion-sanitaire-des-vagues-de-chaleur
- Météo-France, « Qu'est-ce qu'une vague de froid ? » : https://meteofrance.com/meteo-a-z/quest-ce-quune-vague-de-froid
- Vigilance Météo-France, dangers météorologiques grand froid : https://vigilance.meteofrance.fr/fr/dangers-meteorologiques-grand-froid
- Environnement et Changement climatique Canada, Humidex : https://www.canada.ca/fr/services/environnement/meteo/conditionsdangereuses/humidex.html
- Environnement et Changement climatique Canada, formule Humidex et Windchill : https://www.canada.ca/en/environment-climate-change/services/climate-change/canadian-centre-climate-services/display-download/technical-documentation-climate-normals.html
- Environnement et Changement climatique Canada, risques liés au Windchill : https://www.canada.ca/en/services/environment/weather/severeweather/wind-chill-index.html

### Pluie et phénomènes associés

La pluie doit être évaluée selon son intensité, son cumul sur la durée réellement fournie, sa persistance et, lorsqu'elle existe, sa probabilité. La classification de référence utilisée ici pour l'intensité de pluie est un repère opérationnel d'observation, pas une prévision d'inondation :

| Intensité moyenne | Cumul équivalent sur une heure |
|---|---:|
| Faible | Jusqu'à 2,5 mm/h |
| Modérée | Plus de 2,5 à moins de 7,6 mm/h |
| Forte | 7,6 à moins de 50 mm/h |
| Très forte | 50 mm/h et plus |

Les valeurs de 50 mm/h et 100 mm en une heure correspondent à des épisodes très intenses ; Météo-France indique que les événements les plus violents peuvent atteindre 100 mm en une heure. Ces repères ne constituent pas des seuils universels d'inondation. Les conséquences dépendent notamment des sols, du relief, de l'état des bassins versants, des cours d'eau, de l'urbanisation et des réseaux d'évacuation.

**Traitement des sources et des intervalles :**

- Open-Meteo fournit un cumul de précipitations sur l'heure précédente, pour l'intervalle qui se termine à l'horodatage ; la probabilité correspond à une probabilité de dépasser 0,1 mm sur cette même heure.
- La documentation MET Norway prévoit des périodes de 1, 6 ou 12 heures selon l'échéance. **L'intégration actuelle de MeteoVerif ne lit toutefois que `next_1_hours` pour la quantité de pluie** ; cet intervalle commence à l'horodatage. Elle ne consomme pas actuellement la probabilité de pluie MET Norway. Ne pas supposer que les périodes de 6 ou 12 heures sont déjà intégrées.
- Infoclimat / GFS fournit actuellement un cumul sur trois heures. Le conserver comme cumul de trois heures ; ne jamais le répartir artificiellement sur trois heures horaires.
- Pour comparer les intensités, un cumul peut être rapporté à la durée réelle de son intervalle comme **intensité moyenne de période**. Cette moyenne ne doit jamais être présentée comme une intensité instantanée ni masquer un pic possible. Le niveau calculé sur un intervalle est associé aux heures réellement couvertes par cet intervalle ; le cumul lui-même n'est jamais ventilé artificiellement sur ces heures.
- Conserver en parallèle le cumul réel de la période et sa durée. Les cumuls sur 3 h, 6 h ou 12 h ne sont pas interchangeables avec un cumul horaire.
- La probabilité est une information distincte du cumul. Ne jamais multiplier le cumul par la probabilité et ne jamais assimiler une faible probabilité à une absence de pluie. Une probabilité indisponible doit être signalée comme telle.

**Proposition de classement MeteoVerif pour la pluie :**

- Confort : niveau 1 sans pluie notable ; niveau 2 pour une pluie faible ; niveau 3 pour une pluie modérée ; niveau 4 pour une pluie forte. La persistance ajoute un seul niveau de gêne à l'évaluation fondée sur l'intensité, sans transformer automatiquement une bruine en niveau 4. Elle n'est retenue que si au moins deux intervalles consécutifs distincts indiquent chacun au moins 0,1 mm et couvrent ensemble au moins deux heures ; un seul cumul sur trois heures ne prouve pas une pluie continue.
- Risque : niveau 1 jusqu'à 2,5 mm/h ; niveau 2 de plus de 2,5 à moins de 7,6 mm/h ; niveau 3 de 7,6 à moins de 50 mm/h ; niveau 4 à partir de 50 mm/h. Appliquer ce classement à l'intensité réellement documentée pour l'intervalle et conserver le cumul de période comme signal distinct.
- Un épisode intense isolé peut relever le risque même s'il est bref. Une pluie faible persistante dégrade le confort d'un niveau ; une pluie persistante relève aussi le risque au minimum au niveau 2. Intensité, cumul réel et durée restent trois informations distinctes. Les pistes de 0,5 mm/h et 2 mm ont été étudiées mais ne sont pas retenues comme seuils nouveaux. Cela signale une persistance météorologique, pas un risque d'inondation.
- Ne jamais traduire directement ces seuils en « risque d'inondation ». Seule la vigilance officielle fournit le contexte territorial et hydrologique dont MeteoVerif ne dispose pas.
**Phénomènes distincts identifiés par la description météo :**

Les descriptions des fournisseurs peuvent signaler un phénomène dangereux même lorsque le cumul de pluie est faible ou absent. MeteoVerif conserve ces signaux séparément du calcul de pluie :

| Phénomène signalé | Confort minimal | Risque minimal | Limite et prudence |
|---|---:|---:|---|
| Orage | 4 — Déconseillé | 3 — Élevé | Phénomène localisé ; intensité, trajectoire et activité électrique ne sont pas quantifiées. |
| Grêle ou grésil | 4 — Déconseillé | 3 — Élevé | Taille des grêlons et intensité non connues. |
| Pluie ou bruine verglaçante | 4 — Déconseillé | 4 — Très élevé | Température de la chaussée et formation réelle du verglas non disponibles. |
| Neige | 3 — Peu favorable | 2 — Modéré | Quantité de neige, tenue au sol et état des routes non disponibles. |
| Pluie et neige mêlées | 3 — Peu favorable | 2 — Modéré | Le cumul total n'est pas ventilé par type de précipitation ; il n'est pas assimilé à un cumul de pluie. |

Ces niveaux sont des **marqueurs qualitatifs prudents proposés par MeteoVerif**, pas des seuils officiels de vigilance ni une localisation certaine du phénomène. Ils sont déclenchés uniquement lorsque la description d'un fournisseur identifie explicitement le phénomène. Le niveau officiel Météo-France reste le plancher obligatoire.

Lorsqu'une description identifie de la neige ou un mélange pluie-neige, le cumul total n'est pas évalué avec les seuils de pluie. Faute de quantité de neige et de données sur le sol, le niveau reste incomplet. Si le cumul est positif mais que son type n'est pas identifiable, il reste évalué à titre de pluie avec un indicateur d'évaluation incomplète ; par prudence, le confort ne peut pas être meilleur que le niveau 3 et le risque ne peut pas être inférieur au niveau 2. Il ne doit pas être présenté comme une certitude sur la nature des précipitations.

Sources phénomènes :
- Vigilance Météo-France, « Dangers météorologiques Orages » : https://vigilance.meteofrance.fr/fr/dangers-meteorologiques-orages
- Vigilance Météo-France, « Dangers météorologiques Neige-Verglas » : https://vigilance.meteofrance.fr/fr/dangers-meteorologiques-neige-verglas
- Météo-France, « Dangers météorologiques Orages » et « Dangers météorologiques Neige-Verglas » : https://vigilance.meteofrance.fr/fr/dangers-meteorologiques-orages ; https://vigilance.meteofrance.fr/fr/dangers-meteorologiques-neige-verglas

Sources pluie :
- Vigilance Météo-France, « Dangers météorologiques Pluie-Inondation » : https://vigilance.meteofrance.fr/fr/dangers-meteorologiques-pluie-inondation
- Météo-France, « Pluie-inondation : quels dangers et comment se protéger ? » : https://meteofrance.com/vigilance-et-securite/pluie-inondation-quels-dangers-et-comment-se-proteger
- Open-Meteo, documentation des variables horaires : https://open-meteo.com/en/docs
- MET Norway, Locationforecast data model : https://docs.api.met.no/doc/locationforecast/datamodel
- MET Norway, format JSON et intervalles de prévision : https://api.met.no/doc/ForecastJSON
- NOAA, définitions de l'intensité des précipitations : https://psl.noaa.gov/data/obs/instruments/OpticalDisdrometer.pdf
- DWD, classification des intensités de précipitations : https://dgk.badw.de/fileadmin/user_upload/Files/DGK/docs/c-814.pdf

## Agrégation des niveaux

Pour chaque heure locale, appliquer les règles dans cet ordre :

1. Calculer séparément les niveaux de confort et de risque pour chaque phénomène et chaque source, uniquement lorsque les variables d'entrée sont valides et compatibles avec les seuils documentés.
2. Pour une même source et une même heure, retenir le **niveau de confort le moins favorable** parmi les phénomènes évaluables (numéro le plus élevé) et le **niveau de risque le plus élevé**.
3. Entre les sources, retenir le signal crédible le plus défavorable pour le confort et le risque. Ne pas faire de moyenne, de vote majoritaire ni de compensation entre modèles.
4. Appliquer ensuite le plancher de vigilance Météo-France à chaque heure et à sa date locale.
5. Si une variable manque ou si sa définition n'est pas compatible avec le seuil, ne pas lui attribuer le niveau 1. Marquer l'évaluation de ce phénomène/source comme incomplète ; les autres signaux valides restent utilisables. Si un phénomène entier ne peut être évalué par aucune source, signaler une couverture incomplète. Si la vigilance officielle est indisponible, aucun niveau de risque numérique ne peut être affiché. Si la vigilance est verte et qu'aucun modèle ne fournit de signal de risque exploitable, ne pas afficher artificiellement le risque 1 ; le risque reste non évaluable.

La règle est donc : **confort final = niveau le moins favorable ; risque final = vigilance officielle Météo-France**. Les niveaux de confort et de risque restent indépendants.

## Créneaux

- Horizon : prochaines 24 heures, en heure locale ; calcul interne sur les instants UTC.
- Durée minimale : deux heures continues.
- Confort du créneau : retenir la condition la moins favorable rencontrée pendant la fenêtre.
- Risque du créneau : retenir le niveau le plus élevé rencontré pendant la fenêtre, puis appliquer le plancher officiel correspondant à chaque date couverte.
- Un risque élevé ou très élevé ne peut pas être compensé par un confort favorable.
- Un phénomène bref dangereux (rafale, pluie très intense, orage identifié) ne doit pas être éliminé au motif qu'il ne dure pas deux heures ; il peut relever le risque du créneau concerné, même si le créneau de confort exige deux heures.

## Données actuellement disponibles dans l'application

- AROME HD, ARPEGE Europe, DWD ICON Europe et UKMO Global : température, température apparente, humidité, vent moyen, rafales, pluie horaire et probabilité de pluie via Open-Meteo. Pour les variables de vent, appliquer les réserves de définition Open-Meteo ci-dessus.
- MET Norway (flux ECMWF HRES) : température, humidité, vent moyen, rafales et précipitations par échéance ; pas de température apparente ni de probabilité de pluie dans l'intégration actuelle. La documentation MET Norway définit le vent moyen sur 10 minutes et la rafale comme une moyenne sur 3 secondes.
- Infoclimat GFS : température, humidité, vent moyen et cumul de pluie sur trois heures ; pas de rafales ni de température apparente dans l'intégration actuelle.

Les descriptions météo issues des codes WMO Open-Meteo et des symboles MET Norway servent aussi à repérer les phénomènes explicitement signalés (orage, grêle, neige ou verglas). La description Infoclimat actuelle (« Cumul de pluie sur 3 h ») décrit le champ de précipitations et n'est pas interprétée comme un code de phénomène ; son cumul est traité comme pluie.

Ces données doivent être vérifiées à chaque échéance et par variable. L'absence d'une donnée chez un fournisseur ne doit pas être compensée par une valeur inventée.

## Explications automatiques et Avis de sortie

Les explications affichées sous les cartes Confort et Risque sont générées à partir des facteurs qui atteignent effectivement le niveau retenu sur la période. Les catégories examinées séparément sont le vent, la température ressentie, les précipitations et les phénomènes explicitement signalés. Une explication ne doit pas attribuer un niveau à un facteur qui n'a pas contribué au calcul. Lorsque des données sont incomplètes, le texte doit le signaler.

Le niveau de risque affiché est directement celui de la vigilance officielle Météo-France pour le département et la date concernés. Aucun niveau de risque météorologique indépendant n'est calculé à partir des modèles. Si la vigilance officielle est indisponible ou impossible à associer à une date, le risque reste non évaluable ; il n'est jamais supposé vert.

L'Avis de sortie regroupe les heures consécutives Favorables et Possibles en plages cohérentes, même si leur niveau horaire diffère ; chaque plage reçoit le niveau de son heure la moins favorable. Les périodes défavorables sont séparées et une heure isolée défavorable ou déconseillée reste affichée comme « Heure à éviter ». Les plages ordinaires exigent au moins deux heures continues. Seules les heures entièrement comprises entre le lever et le coucher du soleil sont proposées ; la nuit est exclue. L'avis réutilise les évaluations Confort/Risque et examine la pluie horaire, le vent maximal et les températures ressenties. Le repère de 28 km/h est un critère de confort de sortie (le niveau bascule au-dessus de 28 km/h, soit dès 29 km/h pour une valeur entière), pas un seuil officiel de danger. Au moins trois familles indépendantes doivent fournir les données horaires nécessaires. Au moins 75 % des familles de modèles disponibles doivent écarter la pluie pour un avis favorable ou possible ; les produits d'une même famille ne constituent pas plusieurs votes. Une famille vote « pluie » si l'un de ses modèles disponibles prévoit de la pluie. Un signal dangereux valide d'un seul modèle reste conservé séparément et ne peut pas être effacé par ce vote familial.

Les températures trop chaudes ou trop froides sont traitées à partir des niveaux thermiques déjà calculés par le moteur (Humidex et Windchill lorsque leurs données et définitions sont compatibles). Un niveau thermique défavorable dégrade l'avis ; un niveau extrême peut rendre la sortie déconseillée. Aucun seuil thermique supplémentaire ne doit être ajouté sans justification et tests.

Les quatre niveaux sont : Favorable, Possible avec précautions, Peu favorable et Déconseillée. « Favorable » exige que tous les modèles horaires disponibles écartent la pluie et que le risque reste très faible ; « Possible avec précautions » accepte une minorité de signaux de pluie ou un risque modéré, si au moins 75 % des modèles restent sans pluie. Un risque élevé ou très élevé ne peut jamais être compensé par un bon confort. Si la vigilance officielle applicable à une heure est absente, l'avis n'est pas calculé comme rassurant.

Les plages sont regroupées par catégorie (Favorables/Possibles d'une part, Peu favorables/Déconseillées d'autre part). Chaque plage reçoit le pire avis horaire de son groupe. Les heures isolées dangereuses sont conservées séparément. Les heures de nuit sont exclues des propositions ; chaque heure évaluée utilise le bulletin Météo-France correspondant à sa propre date.



## Mise en cohérence intégrée des six évolutions

Les règles ci-dessous sont traitées comme un ensemble : une modification de confort ne peut pas diminuer le risque, un vote familial ne peut pas effacer un signal dangereux valide, et les créneaux réutilisent les mêmes évaluations horaires.

### Pluie persistante
- Le cumul reste associé à son intervalle réel ; aucun cumul de trois heures n'est redistribué artificiellement.
- La persistance exige deux intervalles consécutifs distincts, chacun avec au moins 0,1 mm, couvrant ensemble au moins deux heures.
- L'intensité détermine le niveau de base ; la persistance ajoute un niveau de gêne au confort et fixe un plancher de risque modéré.
- Les pistes de 0,5 mm/h et 2 mm ne sont pas des seuils activés. Aucun risque d'inondation n'est déduit du seul cumul.

### Vent et rafales
- Le vent moyen classé avec les seuils Beaufort est limité à la moyenne sur 10 minutes compatible ; actuellement, MET Norway est la seule source intégrée qui répond à cette définition.
- Les vitesses instantanées Open-Meteo restent visibles comme signaux indépendants, mais ne reçoivent pas artificiellement un niveau Beaufort.
- Les rafales restent séparées du vent moyen. Une rafale d'environ 100 km/h ou plus conserve le signal fort déjà retenu ; aucune classe intermédiaire nouvelle n'est inventée.
- Le seuil de 28 km/h de l'Avis de sortie (bascule dès 29 km/h) reste un repère de confort opérationnel, pas un seuil de danger officiel. Le maximum brut n'est pas moyenné pour masquer un modèle défavorable.

### Confort thermique
- L'Humidex est calculé strictement au-dessus de 15 °C si température et humidité sont valides ; cette borne suit l'indication de Météo-France. Les niveaux de risque Humidex suivent les plages documentées par Environnement et Changement climatique Canada : moins de 30, 30–39, 40–45 et 46 et plus.
- Pour le confort MeteoVerif, un Humidex inférieur à 20 permet le niveau Très favorable ; 20–29 correspond à Favorable, 30–39 à Peu favorable et 40 et plus à Déconseillé. La catégorie Très favorable sous 20 est une graduation interne de confort, et non une catégorie officielle canadienne.
- Météo-France indique que son Windchill est affiché sous 10 °C. La formule canadienne utilisée par MeteoVerif pour calculer le Windchill et ses catégories de risque est toutefois documentée pour une température de l'air inférieure ou égale à 0 °C ; l'application ne l'extrapole donc pas au-dessus de 0 °C. Sous ou à 0 °C, le calcul exige un vent moyen compatible.
- Entre 0 et 15 °C, la contribution thermique reste Favorable en l'absence d'un indice calculable. La température ressentie fournie par chaque modèle est affichée comme information complémentaire, mais n'est pas reclassée automatiquement : les fournisseurs n'exposent pas tous une définition identique de cet indice et il peut déjà intégrer le vent ou l'humidité.
- La température réelle, l'Humidex/Windchill calculé et la température ressentie fournie par le modèle restent distingués dans les explications. Les indices ne sont pas additionnés, afin d'éviter le double comptage du vent et de l'humidité.
- La durée d'exposition est prise en compte dans les plages par conservation de l'heure la moins favorable ; aucun seuil médical individuel n'est prétendu.

### Majorité par familles
- Familles reconnues par le moteur : Météo-France (AROME/ARPEGE), ECMWF (MET Norway), DWD (ICON), UKMO et NOAA (GFS/Infoclimat). Pour le vote horaire actuellement utilisé par l'Avis de sortie, quatre familles sont effectivement disponibles : Météo-France, ECMWF, DWD et UKMO. Le GFS d'Infoclimat est exclu de ce vote horaire car ses cumuls portent sur trois heures ; il reste évalué sur son intervalle réel par le moteur pluie.
- Un seul vote par famille et par heure. Si plusieurs produits d'une famille sont disponibles, la famille vote « pluie » dès qu'un de ses produits prévoit de la pluie ; elle ne vote « sec » que si tous ses produits disponibles sont secs.
- La règle de 75 % est appliquée aux familles horaires disponibles, avec au moins trois familles ayant une donnée de pluie compatible. En pratique, l'Avis de sortie ne dispose actuellement que de quatre familles horaires.
- Le GFS Infoclimat sur trois heures n'est pas injecté dans un vote horaire lorsque son intervalle n'est pas compatible avec l'heure considérée. Son cumul réel reste évalué dans le moteur pluie sur son intervalle propre.
- Les niveaux Confort/Risque continuent de retenir séparément le signal valide le plus défavorable ; le vote familial sert uniquement à qualifier l'Avis de sortie. En cas d'incertitude, le confort ne peut pas être amélioré artificiellement et le risque ne peut pas être abaissé.

### Explications et créneaux
- Les explications citent les mesures et indices réellement disponibles (valeurs, unités, source et limites de définition) et ne doivent pas attribuer un niveau à un facteur non déclencheur.
- Les heures Favorables et Possibles voisines sont regroupées et la plage reçoit le pire niveau horaire.
- Les périodes défavorables sont affichées séparément ; une heure isolée défavorable ou déconseillée reste visible comme alerte « Heure à éviter ».
- Les heures non évaluables interrompent une plage ; elles ne sont jamais transformées en heure favorable.
- Les heures nocturnes sont exclues ; une plage ne traverse donc pas la nuit. Chaque heure évaluée conserve la vigilance officielle de sa propre date.

Sources complémentaires pour ces décisions :
- Météo-France, température ressentie et seuils d'affichage de l'Humidex/Windchill : https://meteofrance.com/meteo-a-z/quest-ce-que-la-temperature-ressentie
- Météo-France, vent violent et rafales : https://meteofrance.com/vigilance-et-securite/tempetes-les-dangers-restez-informes
- Environnement et Changement climatique Canada, catégories Humidex : https://www.canada.ca/fr/services/environnement/meteo/conditionsdangereuses/humidex.html
- Environnement et Changement climatique Canada, catégories Windchill : https://www.canada.ca/fr/services/environnement/meteo/conditionsdangereuses/indice-refroidissement-eolien.html

## Points à vérifier avant activation en Release

Le moteur de calcul et ses tests unitaires sont intégrés par la PR #121, fusionnée. L'intégration à l'application, le mapping des sources, les bulletins officiels d'aujourd'hui et de demain et les cartes de créneaux sont intégrés par la PR #122, également fusionnée. Les tests, la CI, l'audit des dépendances et le scan de secrets de la PR #122 ont réussi. Avant la Release, il reste à vérifier le comportement sur des situations météo représentatives et l'affichage final sur le téléphone HONOR.

- Les seuils de confort du vent et de pluie sont des repères de gêne générale ; leur effet exact sur le confort global doit être vérifié sur des cas représentatifs.
- Les seuils de risque du vent moyen s'appuient sur Beaufort ; le niveau 4 des rafales s'appuie sur le repère Météo-France d'environ 100 km/h dans l'intérieur des terres. Les seuils intermédiaires de rafales ne sont pas universalisés.
- Les catégories Humidex et Windchill sont des références canadiennes de confort/exposition, pas des seuils français. Leur domaine d'application et la qualité des données d'entrée doivent être respectés.
- Les seuils de pluie sont des catégories d'intensité, pas une prévision hydrologique ; le niveau 4 ne signifie pas automatiquement une inondation.
- Conserver les vérifications des limites de chaque fournisseur, de la cohérence des unités, de la durée de validité et des intervalles réels dans les tests et lors de toute évolution des API.
- En cas de doute, retenir le niveau de confort inférieur et le niveau de risque supérieur. Le plancher Météo-France prime toujours.

## Tests obligatoires avant activation complète

- Tests unitaires de chaque seuil, borne et transition de niveau, y compris les valeurs exactement égales aux limites.
- Tests avec un modèle très défavorable et tous les autres favorables : le signal dangereux ne doit pas disparaître.
- Tests avec données manquantes : aucune valeur manquante ne devient « zéro » ou « aucun danger ».
- Tests des quatre niveaux officiels, y compris égalité exacte et relèvement d'un niveau calculé inférieur.
- Tests de changement de date locale et de créneau traversant minuit, avec vigilances différentes aujourd'hui et demain.
- Tests de vigilance absente, périmée, mal formée ou impossible à associer au département : aucun niveau numérique ne doit être affiché.
- Tests de vent moyen et de rafales séparés, y compris une rafale brève et une divergence de sémantique entre fournisseurs.
- Tests Humidex, Windchill, limites de validité des formules et non-double-comptage de la température apparente.
- Tests de pluie sur une heure, trois heures, six heures et douze heures ; aucune ventilation artificielle d'un cumul de période.
- Tests de probabilité indépendante du cumul, et de pluie intense brève.
- Vérifier que le confort et le risque restent indépendants.
- Conserver les évaluations Confort et Risque indépendantes ; l'Avis de sortie ne doit jamais les moyenner ni abaisser le plancher officiel.
