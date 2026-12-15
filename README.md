# TEST-MistralCode

## SosByPhone — envoyer sa position GPS par mail

- `android/` : application Android **SosByPhone** (bouton « Envoyer ma position »,
  carte osmdroid, envoi des coordonnées au workflow). Compiler l'APK dans Android Studio.
- `workflow/` : workflow Mistral `send-gps-position` (API publique protégée par token,
  email HTML avec image OpenStreetMap + lien + coordonnées, envoyé via le connecteur Gmail).

Voir `android/README.md` pour la compilation et l'utilisation.
