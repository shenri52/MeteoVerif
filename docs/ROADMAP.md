# Feuille de route — MeteoVerif

Mise à jour : 26 décembre 2026.

## Reste à faire

- Terminer la revue corrective de la mise à jour intégrée, des fuseaux horaires et du WebView.
- Vérifier les tests Kotlin/Python, les compilations Debug/Release, les dépendances et la sécurité sur la PR puis sur `main`.
- Préparer la Release **MeteoVerif v0.18.9**.
- Effectuer le contrôle final sur le téléphone HONOR.
- Après validation du téléphone, supprimer les branches de travail devenues inutiles (liste ci-dessous).

## Evolution à terminer

Aucune nouvelle fonctionnalité. Corrections uniquement :

- Vérifier l'empreinte SHA-256 et le certificat Android avant de supprimer le téléchargement d'une mise à jour installée.
- Utiliser un fuseau horaire sûr avec repli sur `Europe/Paris` dans l'actualisation et le formatage des dates/heures.
- Interdire explicitement les fenêtres secondaires et l'ouverture automatique de fenêtres JavaScript dans le WebView de vigilance.
- Tester l'addition exacte de huit cumuls Infoclimat consécutifs de trois heures sur 24 h, et rejeter les périodes incomplètes ou chevauchantes.
- Supprimer les anciennes URL et références de dépôt MeteoComparateur dans le mécanisme de mise à jour et les documents visibles. Conserver uniquement l'identifiant technique Android historique nécessaire à la continuité d'installation, ainsi que le certificat de signature.

## Modification à contrôler lors du test final

### Contrôles effectués par l'assistant avant la Release

- Tests Kotlin/Python et compilations Debug/Release réussis.
- Audit des dépendances et scan complet des secrets réussis.
- Vérification du certificat de signature et de l'identifiant Android.
- Vérification de l'absence de référence à l'ancien dépôt dans le mécanisme de mise à jour.
- Contrôle du workflow de nettoyage : conservation de 3 jours, avec au moins un run par workflow.

### Contrôles à effectuer sur le téléphone HONOR, une seule fois après publication

- Mise à jour intégrée : détection, téléchargement, vérification et installation.
- Après installation, suppression du téléchargement et des fichiers temporaires vérifiés.
- L'application s'actualise normalement et ne reste pas bloquée sur « Actualisation… ».
- Les écrans Résumé, Détail et Sorties s'affichent correctement.
- Le widget de vigilance Météo-France s'affiche après son chargement et reste utilisable.
- Les cumuls de pluie affichés sur 24 h restent cohérents.

## Dernière Release publiée

- Titre : `MeteoVerif v0.18.7`
- Tag : `v0.18.7`
- Version Android : `0.18.7` — `versionCode 46`
- Installation sur le téléphone HONOR confirmée OK.

## Prochaine Release en préparation

- Titre prévu : `MeteoVerif v0.18.9`
- Tag prévu : `v0.18.9`
- Version Android : `0.18.9` — `versionCode 48`
- La version intermédiaire `0.18.8` ne doit pas être publiée : les corrections sont regroupées dans `0.18.9`.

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

Le nettoyage aura lieu **après la publication et la validation de la Release v0.18.9 sur le téléphone HONOR**. Ne pas supprimer `main`, les tags ni l'historique des Releases.

Branches candidates à supprimer après cette validation :

- `docs/confort-risque-methodology` (PR #117)
- `docs/define-risk-floor-meteofrance` (PR #116)
- `docs/final-scoring-and-source-compatibility` (PR #120)
- `docs/in-app-methodology-explanation` (PR #124)
- `docs/roadmap-confort-risk-merged` (PR #123)
- `docs/temperature-rain-methodology` (PR #119)
- `docs/thermal-precipitation-interval-clarifications` (PR #121)
- `docs/wind-comfort-risk-thresholds` (PR #118)
- `feat/arome-15min-summary-layout` (PR #113, évolution abandonnée)
- `feat/official-meteo-france-vigilance` (PR #115)
- `feature/avis-sortie-explications` (PR #125)
- `feature/confort-risk-ui` (PR #122)
- `feature/synthese-avis-sortie-simplification` (sans PR, branche annoncée identique à `main`)
- `fix/v0.18.5-summary-detail-arome` (PR #114)
- `feature/sorties-simplification` (PR #126)
- `fix/v0.18.9-update-timezone-hardening` (PR corrective à venir)

La liste sera revérifiée sur GitHub juste avant suppression.
