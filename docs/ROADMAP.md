# Feuille de route — MeteoVerif

Mise à jour : 1er janvier 2027.

## État du projet

- Version technique présente sur `main` : **0.20.22**, versionCode **75**.
- Cette feuille de route et les corrections documentaires associées sont préparées séparément afin de ne pas modifier la release 0.20.22.
- Le numéro et le tag de la prochaine release seront déterminés après sélection et intégration des prochaines évolutions fonctionnelles.
- Aucune évolution fonctionnelle nouvelle n'est considérée comme engagée tant qu'elle n'a pas été explicitement retenue.

## Reste à faire

### Release 0.20.22
- [ ] Publier la release GitHub avec le tag `v0.20.22` et l'APK officiel correspondant, si cela n'a pas déjà été fait.
- [ ] Vérifier le workflow de publication, l'APK attaché, son identifiant Android, sa version, son certificat et son empreinte.
- [ ] Effectuer une seule session de validation sur le téléphone HONOR après vérification de l'APK final.
- [ ] Consigner le résultat du test et retirer les contrôles validés de la liste.

### Préparation de la prochaine release
- [ ] Regrouper les prochaines corrections et évolutions explicitement retenues dans une branche fonctionnelle dédiée.
- [ ] Mettre à jour README, À propos, architecture, méthodologie et feuille de route avec le comportement réellement livré.
- [ ] Vérifier la cohérence du code, des tests, de la documentation et des notes de release avant le bump de version.
- [ ] Préparer le bump de version dans une PR séparée, une fois le contenu fonctionnel arrêté.

## Evolution à terminer

Les corrections de la PR #195 sont en cours : fiabilisation de l'extraction des phénomènes officiels et de leur rafraîchissement, affichage en deux colonnes (demain à gauche, aujourd'hui à droite), conservation du niveau départemental maximal à côté du confort dans les avis, et détail complémentaire des niveaux propres à chaque phénomène dans « Pourquoi ? ». La documentation est synchronisée avec ces choix. Ces corrections seront intégrées avec les prochaines évolutions retenues avant la prochaine release. Aucune autre évolution fonctionnelle n'est actuellement engagée ; les demandes nouvelles devront être examinées et priorisées avant développement.

## À étudier

- **WorkManager pour le mécanisme de mise à jour APK :** étudier une migration du flux actuel uniquement dans une intervention dédiée, sans la mélanger aux évolutions météo ou aux mises à jour de dépendances.
- **Nettoyage des APK téléchargés par le mécanisme intégré :** lors d'une future intervention sur le programme de mise à jour, vérifier que l'APK téléchargé est supprimé après confirmation d'une installation réussie. Ne pas confondre ces fichiers avec les APK de test téléchargés manuellement depuis les artefacts GitHub Actions.

## Évolutions déjà réalisées

- **PR #187 — Comptage de vigilance :** un département n'est compté qu'au niveau maximal ; les recouvrements entre listes jaune, orange et rouge ne gonflent plus les totaux.
- **PR #188 — Avis de sortie :** correction des avis entièrement vides, évaluation sur 24 heures jour et nuit, conservation des créneaux évaluables d'une heure et distinction jour/nuit sans effet sur le classement météo.
- **PR #190 et #192 — Documentation des sorties :** mise à jour des explications sur les créneaux d'une heure et l'évaluation jour/nuit.
- **PR #191 — Cache météo :** réutilisation d'un cache uniquement lorsque ses échéances couvrent encore les créneaux demandés ; les données réutilisées sont signalées comme anciennes.
- **PR #193 — Phénomènes de vigilance :** extraction des phénomènes officiels pour aujourd'hui et demain, conservation de leur niveau individuel, affichage des seuls phénomènes non verts et ajout de ces informations aux explications des avis.
- **PR #194 — Préparation 0.20.22 :** versionName 0.20.22 et versionCode 75.

## Modification à contrôler lors du test final

Une seule session sur le téléphone HONOR, après vérification de l'APK officiel.

- [ ] L'application s'installe et démarre sans régression.
- [ ] La vigilance départementale du jour et du lendemain correspond au bulletin officiel.
- [ ] Les phénomènes non verts sont affichés avec leur niveau individuel ; un département peut présenter plusieurs couleurs.
- [ ] Aucun phénomène vert n'est affiché.
- [ ] Si le détail officiel est incomplet ou non reconnu, l'application indique qu'il est indisponible au lieu d'afficher une liste partielle.
- [ ] Les explications « Pourquoi ? » reprennent les phénomènes officiels pertinents et leur niveau.
- [ ] Les avis couvrent les 24 heures, y compris la nuit, sans que le pictogramme jour/nuit change le classement météo.
- [ ] Les créneaux évaluables d'une heure sont conservés.
- [ ] Les heures isolées à éviter restent visibles et les heures dangereuses consécutives sont regroupées.
- [ ] Les périodes qui traversent minuit utilisent la vigilance de leur date respective.
- [ ] Les données météo en cache ne sont réutilisées que si leurs échéances correspondent encore aux heures demandées ; leur ancienneté est indiquée.
- [ ] Les tableaux, synthèses, détails des fournisseurs et fonctions existantes ne présentent pas de régression.

## Étapes à suivre à chaque nouvelle Release

### A — Assistant
1. Terminer les évolutions retenues et revoir le diff complet.
2. Mettre à jour la documentation en fonction du comportement réellement intégré.
3. Exécuter les tests Kotlin/Python, les compilations Android Debug et Release, les contrôles de dépendances et le scan Gitleaks sur l'historique complet.
4. Vérifier qu'aucun changement non demandé n'affecte les fournisseurs, les API, l'identité Android, la signature ou le mécanisme de mise à jour.
5. Fusionner les PR uniquement après réussite des contrôles.
6. Préparer le bump de version dans une PR distincte, puis attendre le build officiel de `main`.
7. Vérifier l'APK officiel, son identifiant Android `fr.meteoverif`, sa version, son certificat SHA-256 attendu (`9c7db8b25984308c3b50898a3ac51d3aa4cacff375f9801b26890a52172c1757`) et son empreinte.
8. Communiquer le titre, le tag et l'APK exacts à utiliser pour la release.

### B — Utilisateur
1. Publier la GitHub Release avec le titre et le tag communiqués.
2. Joindre l'APK officiel vérifié.

### C — Assistant puis utilisateur
1. Vérifier la réussite du workflow de publication et la présence de l'APK attaché.
2. Vérifier une dernière fois la signature, la version et l'empreinte.
3. Confirmer que l'APK est prêt pour installation.
4. L'utilisateur installe la version finale sur le téléphone HONOR et effectue une seule session de test.
5. L'assistant consigne les résultats et clôture les points validés.

## Règles de conservation

- Ne jamais modifier `main` directement : passer par une PR.
- Ne pas supprimer `main`, les tags ni l'historique des Releases.
- Ne supprimer une branche fusionnée qu'après vérification qu'elle est bien intégrée.
- Conserver la clé de signature officielle et ne jamais la remplacer.
- Ne pas réintroduire les évolutions explicitement abandonnées sans nouvelle demande.
