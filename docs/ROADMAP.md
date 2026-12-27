# Feuille de route — MeteoVerif

Mise à jour : 27 décembre 2026.

## Reste à faire
- Finaliser les deux corrections demandées : libellé du compteur de pluie et explication chiffrée de l'écart de pluie. L'affichage Infoclimat est conservé comme en 0.19.0.
- Contrôler la PR corrective, les tests Kotlin/Python, les compilations Debug/Release, les dépendances, les secrets et la signature officielle.
- Préparer la Release corrective MeteoVerif v0.19.1.
- Après publication, effectuer un seul contrôle final sur le téléphone HONOR.
- Ne pas commencer d'autres évolutions avant ce retour, sauf demande explicite.

## Evolution à terminer

Les éléments ci-dessous ont été discutés et acceptés pour étude/amélioration. Ils ne sont pas inclus dans la correction 0.19.1.

### 1. Pluie persistante dans les Avis de sortie
- Revoir la règle qui peut classer « Déconseillé » dès deux heures consécutives à 0,1 mm/h.
- Étudier un seuil d'intensité ou de cumul minimal avant de qualifier la pluie de persistante (pistes évoquées : 0,5 mm/h par heure ou 2 mm cumulés).
- Éviter qu'un signal très faible isolé d'un seul modèle suffise à dégrader excessivement le créneau.
- Tester les faux positifs sans masquer une pluie réellement gênante.
- Documenter les seuils et leurs effets avant activation.

### 2. Regroupement et présentation des créneaux
- Regrouper les heures Favorables et Possibles en plages cohérentes, avec un libellé déterminé par l'heure la moins favorable.
- Ne pas supprimer les heures isolées présentant un danger : elles doivent rester visibles.
- Exclure les créneaux nocturnes des propositions de sortie ou les identifier clairement comme Nuit (repère sombre ou lune).
- Ajouter un choix de durée minimale : 1 h, 2 h ou 3 h.
- Signaler explicitement les heures à éviter, par exemple « Heure à éviter : 15 h–16 h ».
- Vérifier les périodes traversant minuit et la vigilance officielle propre à chaque date.

### 3. Vent : cohérence des évaluations et des explications
- Clarifier que l'évaluation actuelle du vent repose sur MET Norway lorsque c'est le seul jeu de données compatible ; ne pas laisser croire que plusieurs modèles ont été comparés.
- Étudier des seuils intermédiaires pour les rafales, au lieu de ne réagir qu'aux rafales très fortes.
- Réexaminer l'intitulé « Très faible » jusqu'à 49 km/h de vent moyen, jugé trop rassurant ; piste évoquée : « Faible ».
- Harmoniser le seuil de 30 km/h de l'Avis de sortie avec le changement de confort autour de 29 km/h ; piste évoquée : 28 km/h.
- Revoir ensemble les seuils, les textes et toutes les vues concernées. Aucun nouveau seuil n'est validé à ce stade.

### 4. Confort thermique
- Revoir la plage 0–20 °C actuellement classée « Favorable ».
- Rendre réellement accessible le niveau « Très favorable » lorsque les conditions le justifient.
- Vérifier séparément température réelle, température ressentie, humidité et durée d'exposition.
- Documenter les seuils avant modification.

### 5. Explications plus claires et vérifiables
- Remplacer « les conditions les plus favorables sont retenues », contradictoire avec la règle qui retient le signal le moins favorable.
- Remplacer la double négation sur l'absence de pluie par une phrase directe, par exemple « Moins de 75 % des modèles prévoient un temps sec ».
- Ajouter des valeurs vérifiables lorsque disponibles : vitesse du vent et heure, température ressentie, phénomène et source.
- Vérifier que les explications correspondent exactement aux facteurs qui ont réellement déclenché le niveau.

### 6. Majorité de modèles et dépendance des sources
- Réexaminer la règle des 75 % qui compte actuellement les sources comme des votes séparés.
- AROME et ARPEGE relèvent de Météo-France ; MET Norway s'appuie sur ECMWF : les sources ne sont donc pas toutes indépendantes.
- Étudier un comptage par familles de modèles (Météo-France, ECMWF, DWD, UKMO, NOAA) plutôt qu'un vote par fournisseur.
- Définir comment traiter une famille représentée par plusieurs produits et les données manquantes.
- Ne pas modifier le calcul avant validation d'une méthode documentée.

### 7. Améliorations En Bref déjà réalisées en 0.19.0
- Rafales maximales ajoutées aux synthèses 6 h et 12 h.
- Nombre de sources annonçant de la pluie ajouté.
- Heure et sources responsables des écarts maximum de température et de vent ajoutées.
- Colonne des modèles figée dans le tableau horaire ; sections du Détail repliables avec mémorisation de leur état.
- En-tête : titre redondant « Météo sur 24 h » retiré ; nom « Météo 24h » agrandi en face du logo sans agrandir la ligne de recherche.
- Ces éléments sont terminés ; les deux corrections de pluie et l'ajustement de l'en-tête sont les seuls changements encore à finaliser dans cette PR.

Aucune fiabilité statistique, archive météo, station d'observation, marée, sélection automatique du meilleur modèle ou fonctionnalité AROME 15 minutes n'est prévue : ces pistes ont été abandonnées.

## Modification à contrôler lors du test final

### Contrôles de l'assistant avant la Release
- Revue complète du diff.
- Tests unitaires Kotlin et tests Python.
- Compilation Debug et Release.
- Contrôle des dépendances et scan des secrets.
- Vérification de l'identifiant Android fr.meteoverif.
- Vérification du certificat officiel (SHA-256 attendu : 9c7db8b25984308c3b50898a3ac51d3aa4cacff375f9801b26890a52172c1757).
- Vérification de l'APK de Release et de son SHA-256.

### Contrôles à faire sur le téléphone HONOR, une seule fois après publication
- Vérifier que l'affichage Infoclimat est identique à la version 0.19.0 ; aucun changement de cette présentation ne doit subsister.
- Vérifier que le compteur affiche simplement « Sources annonçant de la pluie : x/y », sans l'ajout ambigu « couverture complète ».
- Vérifier que l'écart de pluie affiche le chiffre et les deux sources comparées ; si la comparaison est impossible, vérifier le message explicite.
- Vérifier que les cumuls 6 h et 12 h restent cohérents.
- Vérifier rapidement que Résumé, Détail et Sorties restent fonctionnels et que l'actualisation se termine normalement.
- Vérifier que l'installation et le mécanisme de mise à jour restent fonctionnels.

## Version en cours
- Version corrigée : 0.19.0 — versionCode 49.
- Version corrective préparée : 0.19.1 — versionCode 50.
- Titre prévu : MeteoVerif v0.19.1.
- Tag prévu : v0.19.1.
- Cible : main.

## Étapes à suivre à chaque nouvelle Release

**A — Assistant**
1. Terminer les corrections convenues et revoir le diff complet.
2. Exécuter les tests Kotlin/Python, les compilations Debug/Release, l'audit des dépendances et le scan complet des secrets.
3. Vérifier l'identifiant Android, le certificat officiel et les artefacts.
4. Donner le titre exact, le tag exact et le lien de création de Release.

**B — Utilisateur**
1. Créer et publier la Release GitHub avec le titre et le tag fournis.
2. Laisser GitHub Actions joindre automatiquement l'APK et les sommes SHA-256.

**C — Assistant puis utilisateur**
1. Vérifier la Release publiée, l'APK, son certificat, son identifiant Android et son SHA-256.
2. Confirmer que l'APK est prêt pour le test.
3. L'utilisateur installe et effectue le contrôle final sur HONOR.
4. L'assistant consigne le résultat, retire les tâches terminées du reste à faire et prépare uniquement la suite autorisée.

## Règles de conservation
- Ne pas supprimer main, les tags ni l'historique des Releases.
- Ne supprimer aucune branche sans présenter la liste et obtenir l'autorisation.
- Conserver la clé de signature officielle.
- Ne pas ajouter de nouvelles fonctionnalités sans demande explicite.
