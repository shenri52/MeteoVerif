# Feuille de route — MeteoVerif

Mise à jour : 26 décembre 2026.

Le dépôt utilise le nom MeteoVerif. Les anciennes Releases, leurs tags et leurs APK sont conservés dans l'historique.

## Reste à faire

- Finaliser les explications automatiques des niveaux Confort et Risque et leur alignement justifié dans la carte de vigilance.
- Finaliser l'Avis de sortie intégré aux créneaux, avec pluie, vent maximal de 30 km/h, températures extrêmes et vigilance officielle.
- Vérifier les cas limites, les données manquantes, les divergences entre modèles et les créneaux traversant minuit.
- Revue complète, tests automatisés, CI, audit des dépendances et scan de secrets avant la prochaine Release.

## Evolution à terminer — Confort, Risque et Avis de sortie

Le moteur Confort/Risque et les cartes sont intégrés. La nouvelle évolution conserve deux évaluations indépendantes et ajoute un Avis de sortie à chaque période continue d'au moins deux heures.

Les explications sont générées à partir des facteurs qui contribuent réellement au niveau affiché : vent, température ressentie, précipitations, phénomènes signalés et vigilance officielle. Elles doivent expliquer notamment pourquoi MeteoVerif peut afficher un risque supérieur alors que la vigilance départementale Météo-France est verte.

L'Avis de sortie utilise quatre niveaux :
1. **Favorable**
2. **Possible avec précautions**
3. **Peu favorable**
4. **Déconseillée**

Il combine Confort, Risque, pluie horaire, vent maximal et température ressentie. Un risque élevé ne peut jamais être compensé par un bon confort. La vigilance officielle reste un plancher absolu ; si elle est indisponible pour une date, aucun avis rassurant n'est calculé.

Les créneaux peuvent traverser minuit. Chaque heure utilise la vigilance officielle de sa propre date. Les températures très chaudes ou très froides dégradent l'avis à partir des indicateurs thermiques déjà utilisés par le moteur, sans ajouter de seuil arbitraire.

La méthode détaillée est décrite dans [docs/METHODE_CONFORT_RISQUE.md](METHODE_CONFORT_RISQUE.md) et [docs/METHODOLOGIE_LECTURE.md](METHODOLOGIE_LECTURE.md).

## Modification à contrôler lors du test final

### Contrôles effectués par l'assistant avant la Release
- Explications adaptées aux conditions réellement retenues par les calculs.
- Distinction claire entre vigilance officielle verte et risque MeteoVerif supérieur.
- Aucun avis rassurant lorsque la vigilance officielle ou les données météo essentielles sont indisponibles.
- Aucun risque élevé compensé par un bon confort.
- Prise en compte de la pluie, du vent maximal de 30 km/h et des extrêmes thermiques.
- Créneaux continus d'au moins deux heures, y compris ceux traversant minuit.
- Tests des quatre niveaux d'Avis de sortie et des transitions de date.
- Vérification de l'alignement justifié du texte de vigilance et des contours uniformes des cartes.

### Contrôles à effectuer sur le téléphone HONOR, une seule fois après publication de l'APK signé
- Synthèse : texte de vigilance justifié comme dans À propos.
- Confort/Risque : contours réguliers et explications lisibles et cohérentes.
- Avis de sortie : quatre niveaux, raisons compréhensibles, pluie, vent et températures extrêmes.
- Créneaux traversant minuit avec vigilance différente aujourd'hui et demain.
- Vérifier qu'une vigilance indisponible ne donne jamais un avis rassurant.

## Dernière Release publiée

- Titre : `MeteoVerif v0.18.6`
- Tag : `v0.18.6`
- Version Android : `0.18.6` — `versionCode 45`
- Installation sur le téléphone HONOR confirmée OK.
- [Consulter la Release v0.18.6](https://github.com/shenri52/MeteoVerif/releases/tag/v0.18.6)

## Prochaine Release en préparation

- Titre prévu : `MeteoVerif v0.18.7`
- Tag prévu : `v0.18.7`
- Version Android : `0.18.7` — `versionCode 46`
- Publication non autorisée pour le moment : attendre la fusion de la PR, les contrôles finaux et mon feu vert explicite.

## Étapes à suivre à chaque nouvelle Release

**A — Assistant**
1. Terminer les modifications convenues et effectuer une revue complète du code.
2. Exécuter les tests Kotlin/Python, la CI, l'audit des dépendances et le scan complet de secrets.
3. Ne fusionner qu'après réussite des contrôles et vérification du diff complet.
4. Fournir le **titre exact** et le **tag exact** de la Release, puis indiquer explicitement quand la publier.

**B — Utilisateur**
1. Créer et publier la Release GitHub avec le titre et le tag fournis.
2. Laisser GitHub Actions générer et joindre automatiquement `MeteoVerif.apk` et `SHA256SUMS.txt` ; ne pas téléverser l'APK manuellement.

**C — Assistant puis utilisateur**
1. Vérifier la Release, l'APK signé, le certificat, l'identifiant Android et la somme SHA-256.
2. Confirmer que l'APK est prêt pour le test final sur le téléphone HONOR.
3. Effectuer ce test une seule fois, puis vérifier le résultat et actualiser la feuille de route.

## Nettoyage des branches

Le nettoyage est reporté après la prochaine Release, une fois l'APK signé installé et validé sur HONOR. La liste exacte des branches obsolètes sera présentée avant suppression. La branche `main`, les tags et l'historique des Releases seront conservés.
