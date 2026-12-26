# Signature Android — état actuel

Dernière révision : 23 décembre 2026.

## Certificat actuellement utilisé

- Alias conservé : `meteocomparateur-release` (nom historique volontairement inchangé pour préserver la clé existante).
- Type de clé : JKS, RSA 4096 bits.
- Empreinte SHA-256 du certificat : `9c7db8b25984308c3b50898a3ac51d3aa4cacff375f9801b26890a52172c1757`.
- Nouvel identifiant de paquet distribué : `fr.meteoverif`.

Cette clé reste le certificat de signature de MeteoVerif après le changement d'identifiant Android. Toutes les prochaines versions doivent conserver exactement ce certificat. Le changement d'identifiant impose une désinstallation de l'ancienne application et une nouvelle sélection de la ville.

L'ancienne empreinte `6a115c2303c8b9996babf3025e1075cb24c9d294fe67fd2f34945e8f91072d38` est historique et ne doit plus être utilisée pour les nouvelles publications.

## Conservation des secrets

Les quatre secrets GitHub sont configurés dans les paramètres du dépôt :
- `ANDROID_KEYSTORE_BASE64`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

Le fichier JKS est sauvegardé hors ligne par le propriétaire. Les valeurs des secrets et le contenu du keystore ne doivent jamais être commités, imprimés dans les journaux, joints à une PR ou publiés en artefact.

## Comportement des workflows

- Les Pull Requests utilisent une clé temporaire ; elles ne reçoivent pas les secrets de signature.
- Les builds de confiance sur `main` et les Releases utilisent le keystore dédié.
- Le workflow de Release vérifie l'empreinte du keystore et celle de l'APK avant publication.
- Les mots de passe ne sont plus exportés via `GITHUB_ENV`. Le mot de passe du keystore est limité aux étapes shell de décodage/validation et de compilation ; le mot de passe de la clé privée est limité à la compilation. Les actions tierces de configuration Gradle et de publication ne les reçoivent pas.

## Conséquence d'un changement de clé

Android n'autorise pas une mise à jour lorsque le certificat du nouvel APK diffère de celui de l'application installée. Une future rotation de clé nécessiterait donc une procédure de transition planifiée et une éventuelle réinstallation. Ne jamais remplacer la clé actuelle sans plan validé et sauvegarde vérifiée.
