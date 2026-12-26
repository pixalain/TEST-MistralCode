# HOUSE3D

HOUSE3D est une application Android expérimentale qui capture une maison ou une pièce avec la caméra et exporte le résultat sous forme de maillage 3D au format STL binaire.

## Fonctionnalités

- Aperçu caméra ARCore avec nuage de points capturé en cyan.
- Capture de profondeur 16 bits toutes les 700 ms pendant la numérisation.
- Rétroprojection des pixels avec les intrinsèques et la pose physique de la caméra.
- Conversion officielle ARCore entre les coordonnées de l’image de profondeur et celles de l’image CPU, y compris lorsque leurs formats diffèrent.
- Assemblage des frames par soudage spatial des sommets et suppression des triangles dupliqués.
- Rejet des arêtes trop longues et des sauts de profondeur pour limiter les triangles entre surfaces différentes.
- Export STL binaire à la demande dans le dossier choisi avec le sélecteur de fichiers Android.
- Partage du STL vers une autre application avec une autorisation URI temporaire via `FileProvider`.
- Sauvegarde locale automatique toutes les 10 secondes, à l’arrêt et à la mise en pause, avec restauration au lancement.
- Format de sauvegarde versionné, écriture atomique et validation des fichiers avant restauration.
- Coordonnées STL exprimées en millimètres et normales recalculées.
- Traitement local : l’application ne demande pas de permission réseau et n’envoie pas les scans à un serveur.
- Stockage privé exclu de la sauvegarde cloud Android ; les scans ne sont transmis que lors d’un export ou partage explicite.

## Compatibilité

- Android 8.0 ou supérieur.
- Appareil compatible ARCore **et avec l’API Depth**, pas uniquement ARCore.
- Google Play Services for AR installé et à jour.
- Caméra arrière disponible et autorisation caméra accordée.

La liste des appareils et les particularités de l’API Depth sont documentées par Google :

- [Appareils compatibles ARCore](https://developers.google.com/ar/devices)
- [Guide de l’API Depth Android](https://developers.google.com/ar/develop/java/depth/developer-guide)

L’application affiche une erreur explicite si la profondeur automatique n’est pas prise en charge. Un capteur ToF peut améliorer la capture, mais il n’est pas obligatoire sur les appareils où Google fournit une profondeur logicielle.

## Compilation

Prérequis : JDK 17, Android SDK 35 et les outils de build Android.

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
```

L’APK de debug est généré dans :

```text
app/build/outputs/apk/debug/app-debug.apk
```

Installation sur un téléphone connecté avec ADB :

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Utilisation

1. Installer et ouvrir HOUSE3D, puis accepter l’installation ou la mise à jour de Google Play Services for AR si elle est proposée.
2. Accorder l’autorisation caméra.
3. Se placer dans une pièce bien éclairée, avec des murs texturés et peu de surfaces brillantes.
4. Appuyer sur **Numériser**.
5. Déplacer lentement le téléphone à hauteur normale tout en couvrant les murs, le sol et les objets sous plusieurs angles. Un déplacement modéré aide ARCore à estimer la profondeur sur les appareils sans capteur ToF.
6. Appuyer sur **Arrêter** lorsque la couverture est suffisante.
7. Appuyer sur **Exporter**, choisir un nom et une destination, puis importer le fichier dans Blender, MeshLab, Fusion ou un autre logiciel compatible STL.
8. Pour envoyer le maillage vers une autre application, appuyer sur **Partager** et choisir la destination dans la feuille de partage Android.

Le scan est sauvegardé dans le stockage privé de l’application toutes les 10 secondes pendant la capture, puis à l’arrêt et à la mise en pause. Il est restauré automatiquement au prochain lancement. Les fichiers STL temporaires destinés au partage sont supprimés après sept jours.

Le bouton **Effacer** supprime le scan courant et sa sauvegarde locale après confirmation.

## Import dans un logiciel 3D

Le format STL ne contient pas d’unité. HOUSE3D écrit les coordonnées en **millimètres**. Dans un logiciel qui travaille en mètres, comme Blender avec une échelle de scène de 1, appliquer une échelle de `0,001` ou régler l’unité d’import en conséquence.

Le maillage produit est destiné à la visualisation, à la retopologie et à l’édition 3D. Il n’est pas garanti étanche ou « manifold » : les frames qui se chevauchent peuvent laisser des surfaces internes, et les zones mal capturées peuvent laisser des trous. Pour une impression 3D, effectuer un nettoyage dans Blender ou MeshLab : suppression des doublons et surfaces internes, fermeture des trous, vérification des normales et contrôle du volume.

## Limites connues

- La profondeur ARCore est moins fiable sur les murs unis, les surfaces sombres, brillantes, transparentes ou sans texture.
- Le suivi peut dériver pendant un long scan ; fractionner une grande maison en plusieurs scans est préférable.
- Le maillage est une reconstruction par nuages de profondeur, pas de la photogrammétrie photo ni un plan architectural automatiquement vectorisé.
- Les murs, ouvertures, réseau électrique et dimensions certifiées ne sont pas détectés automatiquement.
- La capture est limitée à 200 000 sommets et 400 000 triangles pour maîtriser la mémoire du téléphone.
- La validation sur appareil physique reste nécessaire selon le modèle de téléphone et la version d’ARCore.

## Structure

```text
app/src/main/java/com/pixalain/house3d/
├── MainActivity.kt                 Interface et cycle de vie
├── mesh/                           Maillage, sauvegarde locale et export STL
├── rendering/                      Flux caméra OpenGL et nuage de points
└── scanner/                        Session ARCore et lecture des profondeurs

app/src/test/java/com/pixalain/house3d/mesh/
├── MeshBuilderTest.kt
├── MeshCodecTest.kt
├── MeshStoreTest.kt
└── StlExporterTest.kt
```
