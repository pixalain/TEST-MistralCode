# NØVA Robotics

Site e-commerce futuriste et responsive pour une collection fictive de robots domestiques. Réalisé en HTML, CSS et JavaScript natifs, sans dépendance ni étape de build.

## Fonctionnalités

- Direction artistique sombre et néon, animations et mise en page mobile
- Neuf illustrations SVG originales stockées dans `assets/`
- Catalogue de six robots avec filtres par catégorie
- Fiches produits détaillées dans une fenêtre accessible
- Panier persistant avec quantités, suppression et total dynamique
- Menu mobile, FAQ, compteurs animés et formulaire avec validation
- Simulation NØVA OS en HTML `<canvas>` : orbites, particules, interactions pointeur et impulsions
- Contrôles de pause et de réinitialisation, rendu HiDPI et interruption hors écran
- Navigation clavier, libellés ARIA et prise en charge de `prefers-reduced-motion`

## Lancer le site

Depuis la racine du projet :

```bash
python3 -m http.server 8000 --bind 127.0.0.1
```

Ouvrir ensuite `http://127.0.0.1:8000` dans un navigateur.

Le paiement et l’inscription à la newsletter sont des démonstrations : aucune donnée n’est transmise à un serveur. Le panier est conservé uniquement dans le `localStorage` du navigateur.

## Structure

```text
index.html          Structure et contenu de la page
styles.css          Direction artistique, animations et responsive
script.js           Catalogue, filtres, panier et interactions
canvas.js           Simulation NØVA OS interactive en HTML canvas
assets/             Illustrations SVG et favicon
```
