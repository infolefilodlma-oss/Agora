# Agora Android

Application dédiée à https://agora.le-fil.net. Elle ouvre l'interface mobile du serveur dans une WebView Android pour conserver le compte et les écrans Friendica. La version 0.1.1-recette utilise le logo Agora-Apk.png fourni pour l’application et une signature de développement. Une signature stable est nécessaire avant une diffusion suivie de mises à jour.

## Recette SDD/ATDD

Le serveur Friendica existant est la référence. Le changement porte sur l'accès Android, avec retour arrière par désinstallation de l'APK. GitHub Actions fabrique et vérifie l'APK. Le tag v0.1.1-recette publie Agora.apk et son SHA-256. Vérifier le téléchargement HTTPS en session anonyme et comparer l'empreinte du fichier téléchargé.

Recette sur téléphone en un seul passage. Installer Agora, l'ouvrir, se connecter avec son compte existant, puis ouvrir le fil et vérifier qu'une publication se charge. La validation de ce passage reste nécessaire. Les fonctions Friendica disponibles dans l'interface restent accessibles dans l'application. Les pièces jointes, notifications Android en arrière-plan et autres parcours demandent des essais séparés avant toute affirmation de prise en charge complète.

La page publique d’installation est dans `docs/installation-agora.html`. Elle cible la première publication GitHub sous `infolefilodlma-oss/Agora`. Publier la page après validation du téléchargement anonyme et de l’empreinte de l’APK. Si le nom du dépôt change, mettre à jour le lien de téléchargement.

La recette 0.1.1 ajoute une alerte Android pour les messages privés. Le téléphone vérifie périodiquement le compteur Friendica avec la session existante. La cadence minimale est de 15 minutes et Android peut la retarder. Autoriser les notifications, se connecter, quitter l’application normalement, puis faire envoyer un message privé depuis un autre compte. Toucher l’alerte doit ouvrir la boîte de réception. La signature de développement peut imposer de désinstaller 0.1.0 avant d’installer cette recette.
