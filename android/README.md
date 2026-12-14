# SosByPhone (Android)

Application Android qui envoie votre position GPS par email (image de la carte +
lien + coordonnées) via le workflow Mistral `send-gps-position`.

## Prérequis

- Android Studio (SDK 35 installé)
- Le workflow `send-gps-position` déployé (voir `../workflow/`)
- Dans Mistral Studio : un credential Gmail partagé (scope workspace) et les
  secrets workspace `GPS_MAIL_TOKEN` et `GPS_MAIL_RECIPIENT`
- Une clé API Mistral (pour appeler l'API du workflow) et la valeur du secret
  `GPS_MAIL_TOKEN` (à saisir dans les réglages de l'app)

## Compilation de l'APK

Ouvrir le dossier `android/` dans Android Studio, puis :

- **APK debug** : `Build > Build Bundle(s) / APK(s) > Build APK(s)`
  → `android/app/build/outputs/apk/debug/app-debug.apk`
- **APK release signé** : `Build > Generate Signed Bundle / APK`

## Utilisation

1. Ouvrir l'app, saisir la **clé API Mistral** et le **token** (`GPS_MAIL_TOKEN`),
   enregistrer.
2. Appuyer sur **« Envoyer ma position par mail »** et autoriser la localisation.
3. L'email arrive à l'adresse `GPS_MAIL_RECIPIENT` avec la carte et les coordonnées.
