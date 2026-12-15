# SosByPhone (Android)

Application Android qui envoie votre position GPS par email (image de la carte +
lien + coordonnées) via le workflow Mistral `send-gps-position`, déclenché par un
**webhook Studio** — aucune clé API Mistral n'est nécessaire dans l'app.

## Prérequis

- Android Studio (SDK 35 installé), ou l'APK déjà buildé (voir `releases/` à la racine du dépôt)
- Dans Mistral Studio :
  - un **webhook** (provider `custom`) créé dans Studio → copiez son URL
  - un **trigger** reliant ce webhook au workflow `send-gps-position`
  - les secrets workspace `GPS_MAIL_TOKEN` (token partagé avec l'app) et `GPS_MAIL_RECIPIENT` (votre adresse Gmail)
  - un credential Gmail partagé (scope workspace/organisation)
- Le workflow `send-gps-position` déployé (voir `../workflow/`)

## Compilation de l'APK (CI ou local)

- **CI** : chaque push sur la branche build l'APK (artefact `SosByPhone-debug.apk`)
- **Local** : ouvrir `android/` dans Android Studio → `Build > Build APK(s)`

## Configuration (une seule fois, côté dépôt GitHub)

L'app n'a **aucun champ de saisie** : l'URL du webhook et le token sont injectés
 dans l'APK au moment du build CI. Ajoutez deux secrets dans
 `Settings → Secrets and variables → Actions` du dépôt :

- `SOSBYPHONE_WEBHOOK_URL` : URL du webhook Studio (provider `custom`)
- `SOSBYPHONE_TOKEN` : valeur du secret workspace `GPS_MAIL_TOKEN`

Pour un build local, créez `android/local.properties` (gitignoré) :
```
SOSBYPHONE_WEBHOOK_URL=https://...
SOSBYPHONE_TOKEN=...
```

## Utilisation

1. Ouvrir l'app et appuyer sur **« Envoyer ma position par mail »** (autoriser la localisation).
2. L'app POSTe la position en JSON sur le webhook ; le workflow vérifie le token
   et envoie l'email à `GPS_MAIL_RECIPIENT` avec la carte et les coordonnées.
