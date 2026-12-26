# Feuille de route — MeteoVerif

Mise à jour : 26 décembre 2026.

Le dépôt utilise le nom MeteoVerif. Les anciennes Releases, leurs tags et leurs APK sont conservés dans l'historique.

## Reste à faire

### Version 0.18.6 en préparation — versionCode 45
- Préparer la publication de la Release signée après validation de la PR #124.
- Vérifier l'APK signé, son certificat, son identifiant Android et son fichier SHA-256 après déclenchement du workflow Release.
- Faire un seul cycle de test final sur le téléphone HONOR, après disponibilité de l'APK signé.
- Vérifier dans À propos la nouvelle explication de « En Bref » et des meilleurs créneaux.

## Évolution à terminer — Confort / Risque

L'algorithme actuel des meilleurs créneaux reste strictement inchangé. Le moteur Confort/Risque et ses cartes sont maintenant intégrés dans l'application : PR #121 (moteur et tests) et PR #122 (interface, sources et vigilance quotidienne) sont fusionnées. AROME 15 min est retiré de l'application et ne participe plus à aucun calcul. La méthode est intégrée mais sa validation finale sur le téléphone HONOR reste à faire.

La méthode couvre les prochaines 24 heures et distingue, pour chaque créneau continu d'au moins deux heures, deux évaluations indépendantes :
1. **Confort** : quatre niveaux, de « Très favorable » à « Déconseillé ».
2. **Risque** : quatre niveaux, de « Très faible » à « Très élevé ».

La spécification détaillée est dans [docs/METHODE_CONFORT_RISQUE.md](METHODE_CONFORT_RISQUE.md). Le moteur et l'interface sont intégrés. Les tests unitaires couvrent les seuils de vent moyen, Humidex, Windchill, pluie, intervalles réels, persistance, vigilance officielle, changement de date, mapping des fournisseurs et phénomènes météo identifiés. Les CI, l'audit des dépendances et le scan de secrets de la PR #122 ont réussi. Les seuils restent des repères MeteoVerif, pas des seuils officiels français ; la validation visuelle et fonctionnelle finale reste à effectuer sur le téléphone HONOR.

### Règles impératives

- **Prudence :** en cas de doute ou de désaccord, retenir séparément le confort le moins favorable et le risque le plus élevé. Une donnée manquante ne vaut jamais absence de danger.
- **Plancher Météo-France :** le risque MeteoVerif doit être égal ou supérieur à la vigilance officielle applicable. L'égalité est autorisée ; le risque ne peut jamais être inférieur.
- **Vigilance officielle indisponible :** afficher « Risque non évaluable — vigilance officielle indisponible » et ne montrer aucun niveau de risque numérique. Ne jamais supposer le vert ni calculer un niveau chiffré qui pourrait être inférieur à la vigilance réelle.
- **Pas de moyenne rassurante :** un signal dangereux crédible d'un modèle ne doit pas être effacé par la moyenne des autres.
- **Séparation :** un bon confort ne peut jamais compenser un risque important ou élevé.
- **Date locale :** utiliser la vigilance du bon jour pour chaque heure. Si la fenêtre traverse minuit, récupérer séparément la vigilance d'aujourd'hui et celle de demain ; ne pas prolonger automatiquement le bulletin du jour.
- **Durée :** confort évalué sur des périodes continues d'au moins deux heures ; un phénomène dangereux bref peut néanmoins relever le risque du créneau concerné.

Correspondance du plancher officiel : **vert → risque 1, jaune → risque 2, orange → risque 3, rouge → risque 4**. Le niveau départemental officiel n'est pas une prévision horaire locale : l'interface devra distinguer clairement la vigilance officielle du risque estimé par MeteoVerif.

### Données météo actuellement disponibles

| Source / modèle | Température | Ressenti | Humidité | Vent moyen | Rafales | Pluie | Limite connue |
|---|---:|---:|---:|---:|---:|---:|---|
| AROME HD | Oui | Oui | Oui | Oui | Oui | Horaire + probabilité | Météo-France via Open-Meteo |
| ARPEGE Europe | Oui | Oui | Oui | Oui | Oui | Horaire + probabilité | Météo-France via Open-Meteo |
| DWD ICON Europe | Oui | Oui | Oui | Oui | Oui | Horaire + probabilité | DWD via Open-Meteo |
| UKMO Global | Oui | Oui | Oui | Oui | Oui | Horaire + probabilité | UK Met Office via Open-Meteo |
| MET Norway / ECMWF HRES | Oui | Non dans l'intégration | Oui | Oui | Oui | Par période | Pas de probabilité de pluie dans l'intégration actuelle |
| Infoclimat / GFS | Oui | Non | Oui | Oui | Non dans l'intégration | Cumul sur 3 h | Champ traité comme pluie ; ne pas répartir artificiellement le cumul |

Les descriptions météo WMO d'Open-Meteo et les symboles MET Norway servent à repérer les orages, la grêle, la neige et le verglas lorsqu'ils sont explicitement signalés. La description Infoclimat actuelle est uniquement le libellé du cumul de pluie sur trois heures ; elle n'est pas utilisée pour détecter ces phénomènes.

Les sources ne sont pas six votes indépendants : AROME et ARPEGE sont deux modèles de Météo-France ; MET Norway distribue ici ECMWF HRES ; Infoclimat fournit GFS avec une granularité de pluie différente. La méthode doit conserver l'identité du modèle et la disponibilité de chaque variable.

Les définitions temporelles du vent diffèrent également : MET Norway fournit un vent moyen sur 10 minutes ; Open-Meteo fournit une vitesse instantanée et des rafales maximales sur l'heure précédente dont la durée de moyennage n'est pas précisée. Les seuils Beaufort et la formule Windchill ne doivent donc pas être appliqués sans vérifier la compatibilité de la variable. Une donnée disponible mais incompatible avec un seuil ne doit pas être assimilée à une donnée sûre.

## Modification à contrôler lors du test final

### Contrôles effectués par l'assistant
- PR #121 et PR #122 fusionnées après revue.
- Tests unitaires des seuils, bornes, transitions, phénomènes et mapping des fournisseurs : réussis.
- CI, audit des dépendances et scan de secrets de la PR #122 : réussis.
- Vérification du plancher Météo-France, des dates des bulletins, du passage de minuit et du comportement sans vigilance officielle.
- Vérification des intervalles de pluie, de la neige et des précipitations mélangées sans ventilation artificielle des cumuls.
- À la publication : vérifier l'APK signé, le certificat, l'identifiant Android et SHA256SUMS avant de demander le test HONOR.

### Contrôles à effectuer sur le téléphone HONOR, une seule fois après publication de l'APK signé
- **Résumé :** espacement entre l'état des sources et « En Bref ».
- **Évolution sur 24 h :** « Vent max » affiché sur deux lignes, sans déformation.
- **À propos :** titre « Modèles et sources écartés » et justification des paragraphes.
- **Vigilance officielle :** vignette et page correspondant au département de la ville sélectionnée ; changement de ville ; comparaison avec le site officiel ; comportement en cas d'indisponibilité.
- **Confort/Risque :** deux cartes distinctes, quatre niveaux numérotés et libellés, créneaux d'au moins deux heures, affichage des signaux orage/grêle/neige/verglas et mention des évaluations partielles.
- **Plancher officiel :** aucun risque inférieur à la vigilance applicable ; risque égal accepté.

## Dernière Release publiée

- Titre : `MeteoVerif v0.18.5`
- Tag : `v0.18.5`
- Version Android : `0.18.5` — `versionCode 44`
- Installation et test sur le téléphone HONOR confirmés OK.
- [Consulter la Release v0.18.5](https://github.com/shenri52/MeteoVerif/releases/tag/v0.18.5)

## Étapes à suivre à chaque nouvelle Release

**A — Assistant**
1. Terminer les modifications convenues et effectuer une revue complète du code.
2. Exécuter les tests Kotlin/Python, la CI, l'audit des dépendances et le scan complet de secrets.
3. Ne fusionner qu'après réussite des contrôles et vérification du diff complet.
4. Fournir le **titre exact** et le **tag exact** de la Release.

**B — Utilisateur**
1. Créer et publier la Release GitHub avec le titre et le tag fournis.
2. Laisser GitHub Actions générer et joindre automatiquement `MeteoVerif.apk` et `SHA256SUMS.txt` ; ne pas téléverser l'APK manuellement.

**C — Assistant puis utilisateur**
1. Vérifier la Release, l'APK signé, le certificat, l'identifiant Android et la somme SHA-256.
2. Confirmer que l'APK est prêt pour le test final sur le téléphone HONOR.
3. Effectuer ce test une seule fois, puis vérifier le résultat et actualiser la feuille de route.
