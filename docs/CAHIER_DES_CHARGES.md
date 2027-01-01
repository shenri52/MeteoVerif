# Cahier des charges — MeteoVerif

## 1. Objectif

Application Android native, gratuite et légère, destinée à comparer les prévisions de plusieurs modèles météorologiques pour une ville choisie par l'utilisateur. Distribution directe par APK, sans publication Google Play.

## 2. Fonctions de l'application

- Une ville active à la fois, sélectionnée par recherche ou localisation ponctuelle.
- Prévisions sur 24 heures issues de six familles de modèles : Météo-France AROME HD, ARPEGE Europe, ICON EU, Infoclimat GFS, MET Norway et UKMO Global.
- Résumé comparatif sur 6 h et 12 h, tableaux des modèles, graphique des températures et détail horaire par source.
- Comparaison des cumuls de pluie en respectant les fenêtres temporelles réelles de chaque source.
- Repérage de meilleurs créneaux de sortie à partir des prévisions horaires disponibles, avec critères simples et explicités.
- Mise à jour de l'application depuis les Releases GitHub, avec validation finale par l'installateur Android.

## 3. Batterie et réseau

- Pas de suivi GPS permanent ni de localisation en arrière-plan.
- Les prévisions sont actualisées à l'ouverture, à la reprise et sur action manuelle.
- Respect des limites de requêtes et des règles de cache des fournisseurs.

## 4. Données et sécurité

- Aucun secret réel ni jeton personnel dans le dépôt ou l'APK.
- Stockage local limité aux préférences et à la ville sélectionnée.
- Permissions Android limitées aux besoins : Internet, localisation ponctuelle et installation guidée des APK.
- `allowBackup=false` dans le manifeste.
- Vérification du certificat de signature à chaque build ; interdiction de générer une nouvelle clé automatiquement.
- Audit de sécurité, dépendances et workflows avant stabilisation définitive.

## 5. Qualité des comparaisons

- Distinguer fournisseur, API et modèle météorologique.
- Harmoniser unités, fuseaux horaires et échéances sans masquer les périodes de cumul.
- Afficher une donnée manquante comme indisponible, jamais comme une valeur inventée.
- Ne comparer les précipitations que lorsque les fenêtres de cumul sont exactement compatibles.
- Pour les avis de sortie, évaluer les 24 heures, jour et nuit, sans transformer l'absence de données en condition favorable. Une période continue d'une heure est affichable ; les heures dangereuses isolées et les plages dangereuses consécutives doivent être conservées. Les cumuls GFS sur trois heures ne sont pas assimilés à des cumuls horaires.

## 6. Critères de validation

- Recherche, sélection et changement de ville fonctionnels.
- Résumé, graphique, détail horaire, meilleurs créneaux et À propos accessibles sans blocage.
- Données cohérentes : heures, unités, valeurs nulles et trous de séries.
- Avis de sortie calculés uniquement lorsque les données horaires nécessaires sont disponibles ; vigilance officielle vérifiée pour chaque date ; seuils et facteurs déclencheurs expliqués à l'écran.
- Installation et mise à jour APK sans désinstallation lorsque la signature est identique.
- Audit de sécurité et validation générale avant de considérer la version comme définitive.
