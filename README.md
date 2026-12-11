# TEST-MistralCode

Application Android **Inventaire Scanner** : scan de codes-barres par la caméra, export de la liste au format CSV et envoi du fichier par e-mail.

## Fonctionnalités

- Scan en direct via la caméra (CameraX + ML Kit Barcode Scanning) : codes 1D (EAN, Code 128, etc.) et QR codes
- Liste des codes scannés avec horodatage, suppression unitaire ou effacement complet
- Export CSV (`code_barres;horodatage`, séparateur `;` compatible Excel FR) dans le cache de l'app
- Envoi du CSV en pièce jointe par e-mail via `ACTION_SEND` + `FileProvider`

## Exemple de code scanné

Photo d'exemple fournie : code-barres linéaire `075060-2404-001214-1` (étiquette d'ordinateur portable).

## Compilation

```bash
gradle wrapper   # génère gradlew/gradlew.bat si absent (nécessite le réseau une fois)
./gradlew assembleDebug
```

Nécessite Android Studio ou un SDK Android (compileSdk 34, minSdk 24), JDK 17.

## Structure

```
app/src/main/java/com/pixalain/inventaire/
├── MainActivity.kt      # caméra, scan, export CSV, envoi e-mail
├── BarcodeAdapter.kt    # liste des codes scannés
└── ScannedBarcode.kt    # modèle (code + horodatage)
```
