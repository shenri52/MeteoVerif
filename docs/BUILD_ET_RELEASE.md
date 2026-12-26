# Compilation, signature et publication Android

Dernière révision : 26 décembre 2026.

## Identité de l'application

- Identifiant technique Android conservé pour la continuité des installations : `fr.meteocomparateur.debug`. Il ne correspond pas au nom affiché, qui est **MeteoVerif**.
- Dernière version publiée : `0.18.7` (versionCode 46).
- Dernier tag publié : `v0.18.7`.
- Version en préparation : `0.18.9` (versionCode 48), tag prévu `v0.18.9`.
- Nom de l'APK de Release : `MeteoVerif.apk`.
- Certificat de signature attendu : SHA-256 `9c7db8b25984308c3b50898a3ac51d3aa4cacff375f9801b26890a52172c1757`.

La clé de signature dédiée est conservée dans les Secrets GitHub et sauvegardée hors ligne par le propriétaire. Ne jamais supprimer, régénérer ou remplacer cette clé : Android refuserait les mises à jour des installations existantes.

## Workflows

- `.github/workflows/build-apk.yml` compile les variantes Debug et Release, exécute les tests Kotlin et Python et vérifie l'identifiant de paquet et le certificat.
- Les Pull Requests utilisent une clé temporaire et ne reçoivent pas les secrets de signature.
- `.github/workflows/release-apk.yml` ne se déclenche que sur un tag `v*`. Il vérifie que le commit du tag appartient à l'historique de `main`, que le tag correspond à `versionName` et que `versionCode` est supérieur à celui de la Release précédente. Il compile ensuite l'APK signé, contrôle son paquet et son certificat, calcule le SHA-256 et publie l'APK et `SHA256SUMS.txt`.
- Les actions tierces des workflows sont épinglées sur des SHA complets.

## Protection des secrets de signature

Le workflow de Release décode le keystore dans le répertoire temporaire du runner. Aucun mot de passe n'est écrit dans `GITHUB_ENV`. Le mot de passe du keystore est limité aux deux étapes shell qui décodent/valident la clé puis compilent/vérifient l'APK ; le mot de passe de la clé privée est fourni uniquement à l'étape de compilation. Aucun de ces secrets n'est transmis à `setup-gradle` ni à l'action de création de Release.

Aucune valeur secrète ne doit être écrite dans les journaux, les fichiers suivis par Git ou les artefacts. Ne jamais communiquer les valeurs des Secrets GitHub.

## Mise à jour intégrée

1. L'application télécharge l'APK de la Release GitHub avec DownloadManager.
2. À la fin du téléchargement, elle copie le fichier dans son cache privé, dans `cacheDir/updates/`. La copie est limitée à 150 Mio.
3. Elle vérifie sur cette copie le SHA-256 fourni par GitHub, l'identifiant de paquet et le certificat Android attendu.
4. Si tous les contrôles réussissent, elle transmet à l'installateur Android un URI `content://` fourni par FileProvider, limité au dossier privé `updates/`.
5. L'installateur lit donc exactement la copie vérifiée, et non le fichier public de Téléchargements.
6. Après confirmation de l'installation et détection de la nouvelle version, l'application supprime le téléchargement DownloadManager et la copie privée temporaire. Si l'installation est annulée, le fichier public reste disponible.

FileProvider est non exporté et n'accorde l'accès en lecture qu'à l'URI transmis à l'installateur. L'autorisation Android d'installer les applications provenant de cette source reste obligatoire ; l'application ne contourne pas cette protection.

## Publier une Release

La publication intervient uniquement après fusion de la PR et validation du build de confiance sur `main`.

1. Vérifier que `versionName` dans `app/build.gradle.kts` correspond exactement au tag sans le préfixe `v`, et que `versionCode` est supérieur à celui de la Release précédente.
2. Créer une Release GitHub à partir de `main`, avec le tag préparé `vX.Y.Z`.
3. Nommer la Release `MeteoVerif vX.Y.Z`.
4. Publier la Release sans téléverser manuellement d'APK.
5. Le workflow ajoute automatiquement `MeteoVerif.apk` et `SHA256SUMS.txt`.
6. Vérifier la présence des deux assets, puis installer et tester la mise à jour sur le téléphone.

Les anciennes Releases et leurs assets restent conservés.

## Dépendances

La seule dépendance d'exécution Android ajoutée pour l'installation sécurisée est AndroidX Core (`FileProvider`). Les autres appels réseau utilisent les API Android et `org.json`. Les versions Gradle et les actions GitHub font l'objet d'une revue périodique.
