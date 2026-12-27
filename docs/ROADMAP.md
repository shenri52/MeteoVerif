# Feuille de route — MeteoVerif

Mise à jour : 27 décembre 2026.

## Reste à faire

### Version corrective 0.19.1
- [x] Restaurer l'affichage Infoclimat de la v0.19.0 ; aucun changement non demandé de cette présentation ne subsiste.
- [x] Retirer uniquement la mention ambiguë « (couverture complète) » du compteur de pluie.
- [x] Calculer l'écart de pluie sur les cumuls complets de la période, avec montant minimum, montant maximum et attribution des deux sources.
- [x] Afficher cet écart dans la même colonne que les écarts de température et de vent, avec une explication adaptée à la nature du cumul.
- [x] Retirer le titre redondant « Météo sur 24 h » au-dessus de la recherche.
- [x] Agrandir « Météo 24h » en face du logo sans agrandir la zone de recherche.
- [x] Ajouter les tests du calcul de comparaison des cumuls.
- [x] Fusionner la PR #130 dans main.
- [x] Tests Python, tests Kotlin, compilations Debug/Release, résolution des dépendances et scan Gitleaks réussis sur le commit de la PR.
- [ ] **Utilisateur : créer la Release GitHub MeteoVerif v0.19.1 avec le tag v0.19.1.**
- [ ] Assistant : vérifier le workflow de publication, la signature officielle, l'identifiant Android fr.meteoverif, l'APK et son SHA-256.
- [ ] Utilisateur : installer la v0.19.1 et effectuer le contrôle final sur le téléphone HONOR.
- [ ] Assistant : consigner le résultat et retirer du reste à faire les points validés.

Version intégrée à main : **0.19.1**, versionCode **50**.
Commit de fusion : `e9423e0c8ca961024cbf61c5dc5146088975cc42`.
La compilation PR a été validée avec une clé temporaire de CI. La signature officielle sera vérifiée par le workflow déclenché par le tag de Release ; l'APK temporaire de PR ne doit pas être installé.

## Evolution à terminer

Ces améliorations ont été discutées et acceptées pour étude, mais elles ne sont pas incluses dans la v0.19.1. Aucune ne doit être commencée avant le test HONOR de la v0.19.1, sauf demande explicite.

### 1. Pluie persistante dans les Avis de sortie
- Revoir le déclenchement de « Déconseillé » après deux heures consécutives à 0,1 mm/h.
- Étudier un seuil d'intensité ou de cumul minimal (pistes évoquées : 0,5 mm/h par heure ou 2 mm cumulés).
- Éviter qu'un signal très faible d'un seul modèle dégrade excessivement un créneau.
- Tester les faux positifs sans masquer une pluie réellement gênante.
- Documenter les seuils et leurs effets avant activation.

### 2. Regroupement et présentation des créneaux
- Regrouper les heures Favorables et Possibles en plages cohérentes.
- Qualifier chaque plage selon son heure la moins favorable.
- Conserver les heures isolées présentant un danger.
- Exclure les créneaux nocturnes des propositions de sortie ou les identifier clairement comme Nuit (repère sombre ou lune).
- Ajouter un choix de durée minimale : 1 h, 2 h ou 3 h.
- Signaler explicitement les heures à éviter, par exemple « Heure à éviter : 15 h–16 h ».
- Vérifier les périodes traversant minuit et la vigilance officielle propre à chaque date.

### 3. Vent : cohérence des évaluations et des explications
- Clarifier que l'évaluation actuelle repose sur MET Norway lorsque c'est la seule source compatible ; ne pas laisser croire que plusieurs modèles ont été comparés.
- Étudier des seuils intermédiaires pour les rafales.
- Réexaminer l'intitulé « Très faible » jusqu'à 49 km/h de vent moyen, jugé trop rassurant ; piste évoquée : « Faible ».
- Harmoniser le seuil de 30 km/h des Avis de sortie avec le changement de confort autour de 29 km/h ; piste évoquée : 28 km/h.
- Revoir ensemble les seuils, les textes et toutes les vues concernées. Aucun nouveau seuil n'est validé à ce stade.

### 4. Confort thermique
- Revoir la plage 0–20 °C actuellement classée « Favorable ».
- Rendre réellement accessible le niveau « Très favorable » lorsque les conditions le justifient.
- Vérifier séparément température réelle, température ressentie, humidité et durée d'exposition.
- Documenter les seuils avant modification.

### 5. Explications plus claires et vérifiables
- Remplacer les formulations qui contredisent la règle du signal le moins favorable.
- Remplacer les doubles négations sur l'absence de pluie par des phrases directes.
- Ajouter des valeurs vérifiables lorsque disponibles : vitesse du vent et heure, température ressentie, phénomène et source.
- Vérifier que les explications correspondent exactement aux facteurs qui ont réellement déclenché le niveau.

### 6. Majorité de modèles et dépendance des sources
- Réexaminer la règle des 75 % qui compte actuellement les sources comme des votes séparés.
- Tenir compte du fait qu'AROME et ARPEGE relèvent de Météo-France et que MET Norway s'appuie sur ECMWF.
- Étudier un comptage par familles de modèles (Météo-France, ECMWF, DWD, UKMO, NOAA).
- Définir comment traiter une famille représentée par plusieurs produits et les données manquantes.
- Ne pas modifier le calcul avant validation d'une méthode documentée.

### Évolutions déjà réalisées et retirées de la liste
- En Bref 6 h/12 h : rafales maximales, nombre de sources annonçant de la pluie, heure et sources responsables des écarts maximum de température et de vent.
- Tableau horaire : colonne des modèles figée.
- Détail : sections des modèles repliables avec mémorisation de leur état.
- Nom affiché : « Météo 24h » ; titre redondant supprimé et nom agrandi en face du logo.
- Correction v0.19.1 : compteur pluie simplifié, écart de pluie chiffré et Infoclimat restauré comme en v0.19.0.

Aucune fiabilité statistique, archive météo, station d'observation, marée, sélection automatique du meilleur modèle ou fonctionnalité AROME 15 minutes n'est prévue : ces pistes ont été abandonnées.

## Modification à contrôler lors du test final

Une seule session de test sur le téléphone HONOR, après vérification de la Release par l'assistant.

- [ ] L'affichage Infoclimat est identique à la v0.19.0 ; aucune modification non demandée ne subsiste.
- [ ] Le compteur affiche « Sources annonçant de la pluie : x/y », sans la mention « couverture complète ».
- [ ] L'écart de pluie affiche un chiffre dans la colonne Écart.
- [ ] Les deux sources responsables de l'écart sont indiquées avec leurs cumuls.
- [ ] Le message est explicite si moins de deux sources disposent d'un cumul complet.
- [ ] Les cumuls 6 h et 12 h restent cohérents.
- [ ] « Météo 24h » est correctement agrandi face au logo.
- [ ] La zone de recherche n'a pas grandi.
- [ ] Résumé, Détail et Sorties fonctionnent.
- [ ] L'actualisation se termine normalement.
- [ ] Le mécanisme de mise à jour intégré reste fonctionnel.

## Étapes à suivre à chaque nouvelle Release

**A — Assistant**
1. Terminer les corrections demandées et revoir le diff complet.
2. Exécuter les tests Kotlin/Python, les compilations Debug/Release, l'audit des dépendances et le scan des secrets.
3. Vérifier l'identifiant Android, la version, le certificat et les artefacts disponibles.
4. Donner le titre exact, le tag exact et le lien de création de Release.

**B — Utilisateur**
1. Créer et publier la Release GitHub avec le titre et le tag fournis.
2. Laisser GitHub Actions construire l'APK de publication et joindre les sommes SHA-256.

**C — Assistant puis utilisateur**
1. Vérifier que le workflow de publication a réussi.
2. Vérifier l'identifiant Android fr.meteoverif, le certificat officiel attendu et le SHA-256 de l'APK.
3. Confirmer que l'APK est prêt pour installation.
4. L'utilisateur installe et effectue le contrôle final sur HONOR.
5. L'assistant consigne le résultat, retire les tâches terminées du reste à faire et prépare uniquement la suite autorisée.

## Règles de conservation
- Ne pas supprimer main, les tags ni l'historique des Releases.
- Ne supprimer aucune branche sans présenter la liste et obtenir l'autorisation.
- Conserver la clé de signature officielle.
- Ne pas ajouter de nouvelles fonctionnalités sans demande explicite.
