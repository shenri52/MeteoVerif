# Feuille de route — MeteoVerif

Mise à jour : 26 décembre 2026.

## Reste à faire

- Terminer la simplification de l'écran **Sorties** et le message de chargement du widget Météo-France.
- Vérifier les workflows regroupés, les tests, les compilations, les dépendances et la sécurité.
- Préparer et publier la Release **MeteoVerif v0.18.8**.
- Effectuer le contrôle final sur le téléphone HONOR.
- Nettoyer les branches devenues inutiles après validation de cette Release.

## Evolution à terminer

- Remplacer l'onglet « Synthèse » par **« Sorties »**.
- Supprimer l'affichage séparé de la rubrique Confort et Risque. Les évaluations restent calculées indépendamment et leurs explications sont conservées dans chaque avis de sortie, précédées des libellés **« Confort : »** et **« Risques : »**.
- Conserver dans À propos la méthode complète d'évaluation du confort et du risque.
- Afficher un message d'attente jusqu'à la fin du chargement visuel du widget de vigilance Météo-France, avec un message explicite en cas d'échec.
- Présenter « Comment lire l'avis » sous forme de liste à puces, avec une ligne par niveau.
- Réduire le nombre de workflows et de runs redondants sans supprimer les contrôles utiles.

## Modification à contrôler lors du test final

### Contrôles effectués par l'assistant avant la Release
- Les tests Kotlin/Python et la compilation Debug/Release passent.
- Les workflows consolidés exécutent toujours le contrôle des dépendances, le scan complet des secrets et la vérification périodique de la clé de signature.
- Les builds de branche ne sont plus déclenchés en double : les changements sont contrôlés par la PR, puis sur `main`.
- Les anciens runs sont conservés 7 jours, avec au moins le dernier run par workflow.
- L'identifiant Android, le certificat de signature et le mécanisme de mise à jour restent inchangés.

### Contrôles à effectuer sur le téléphone HONOR, une seule fois après publication
- Onglet nommé « Sorties » et titre « Avis de sortie ».
- Widget Météo-France : message d'attente visible jusqu'à l'affichage complet ; message d'indisponibilité si le chargement échoue.
- Absence de rubrique séparée Confort et Risque.
- Chaque créneau présente clairement les niveaux et les explications « Confort : » et « Risques : ».
- « Comment lire l'avis » affiche un point par niveau.
- Les explications détaillées restent disponibles dans À propos.
- Vérifier que les créneaux, les quatre niveaux et les cas traversant minuit restent cohérents.

## Dernière Release publiée

- Titre : `MeteoVerif v0.18.7`
- Tag : `v0.18.7`
- Version Android : `0.18.7` — `versionCode 46`
- Installation sur le téléphone HONOR confirmée OK.

## Prochaine Release en préparation

- Titre prévu : `MeteoVerif v0.18.8`
- Tag prévu : `v0.18.8`
- Version Android : `0.18.8` — `versionCode 47`
- Ne pas publier avant la réussite des contrôles finaux et mon feu vert explicite.

## Étapes à suivre à chaque nouvelle Release

**A — Assistant**
1. Terminer les modifications convenues et revoir le diff complet.
2. Exécuter les tests Kotlin/Python, les compilations Debug/Release, l'audit des dépendances et le scan complet des secrets.
3. Vérifier la clé et le certificat de signature sur `main`.
4. Donner le **titre exact** et le **tag exact**, puis indiquer clairement quand publier.

**B — Utilisateur**
1. Créer et publier la Release GitHub avec le titre et le tag fournis.
2. Laisser GitHub Actions joindre automatiquement `MeteoVerif.apk` et `SHA256SUMS.txt`.

**C — Assistant puis utilisateur**
1. Vérifier l'APK publié, son certificat, son identifiant Android et son SHA-256.
2. Confirmer que l'APK est prêt pour le test final.
3. Effectuer une seule installation et validation finale sur HONOR, puis actualiser cette feuille de route.

## Nettoyage des branches

Le nettoyage sera effectué après la validation de la Release v0.18.8. Les branches suivantes sont candidates à la suppression :

- `docs/confort-risque-methodology` (PR #117)
- `docs/define-risk-floor-meteofrance` (PR #116)
- `docs/final-scoring-and-source-compatibility` (PR #120)
- `docs/in-app-methodology-explanation` (PR #124)
- `docs/roadmap-confort-risk-merged` (PR #123)
- `docs/temperature-rain-methodology` (PR #119)
- `docs/thermal-precipitation-interval-clarifications` (PR #121)
- `docs/wind-comfort-risk-thresholds` (PR #118)
- `feat/arome-15min-summary-layout` (PR #113, évolution ensuite abandonnée)
- `feat/official-meteo-france-vigilance` (PR #115)
- `feature/avis-sortie-explications` (PR #125)
- `feature/confort-risk-ui` (PR #122)
- `feature/synthese-avis-sortie-simplification` (aucune PR ; branche identique à `main`)
- `fix/v0.18.5-summary-detail-arome` (PR #114)

Après fusion de la PR #126 et validation de la Release v0.18.8, ajouter aussi `feature/sorties-simplification` à la suppression. La branche `main`, les tags et l'historique des Releases seront conservés.
