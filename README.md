# Le Relais (téléphone)

> **En pause (15/12/2026).** Le client web retaillé pour le téléphone reste trop lent et trop fragile pour remplacer les applis natives. Piste à reprendre plus tard : Le Relais comme boîte unique d'alertes, qui ouvre la bonne discussion dans l'appli native.


« Tous vos échanges, un seul Relais » : Messenger, WhatsApp, Discord, Vox et Arca dans une seule appli Android, avec la DA Onyx & Or d'Aegis, Vox et Arca (verre fumé, interrupteur clair/sombre).

- **Boîte commune** : Groupes, Favoris, puis chaque messagerie ; catégories repliables avec badges ; appui long = aperçu sans « vu ».
- **Notifications** : Le Relais lit les notifs des applis officielles. Mode « Remplacer » : il retire la notif d'origine et affiche la sienne (zéro doublon).
- **Conversation** : messages reçus + réponse rapide ; « Discussion complète » ouvre le client web officiel (WhatsApp Web, Messenger, Discord) dans l'appli.
- **Ajouter à l'agenda** : proposition tirée des derniers messages, modifiable, écrite dans Google Agenda.
- **Pièces jointes** : dans la discussion complète, galerie, fichiers et « Prendre une photo » ; micro et caméra autorisés pour le client web (messages vocaux).
- **Synchro lu/non lu en continu** : les clients web Messenger, WhatsApp et Discord tournent en coulisse (notification « Le Relais actif ») ; ce qui est lu ailleurs perd son alerte ici.
- **Toutes les discussions** : chaque onglet de messagerie affiche la liste complète vue par le client web (photo, dernier message, non lu) ; Réglages indique l'état réel de connexion.
- **Volet latéral** comme dans Arca : boîte commune, Groupes, Favoris, chaque messagerie avec compteur, Journal et Réglages.
- **Favoris / Groupes sans attendre un message** : appui long sur une discussion de « Toutes les discussions ».
- **Journal de diagnostic** : Réglages › Diagnostic.
- **Lectures de Vox et Arca (essai)** : en mode « Remplacer », les notifs d'origine sont mises en sommeil 3 min au lieu d'être supprimées ; si elles ne reviennent pas, le message a été lu ailleurs.
- **Photos de profil** : récupérées dans les notifications (contact, groupe, participants), affichées à la place de l'initiale.

L'APK est compilé par GitHub Actions à chaque modification et publié dans les *Releases*.

## À faire (idées en attente)
- Vox et Arca : intégration complète (historique, pièces jointes) au lieu de passer par leurs notifs.
- Garder les clients web chargés en arrière-plan (ouverture instantanée) et affiner leur affichage sur téléphone.
- Brouillons conservés, historique des aperçus, verrouillage par empreinte.
- Ajouter à l'agenda : rappel par défaut.
- **Gros chantier « comme l'appli native » (Messenger, WhatsApp)** : le client web devient le cœur de chaque conversation (ouverture directe de la bonne discussion, mise en page téléphone, habillage Relais), une seule source de vérité lu/non lu partagée entre onglets, appareils et PC, les notifications servent seulement à alerter.
- (fait 1.0.22) Discussion fixe (sans zoom ni glissement) et ouverture rapide (client de coulisse réutilisé, largeur retenue).
- Afficher le statut des messages envoyés : envoyé, distribué, lu (« vu »), réactions, etc.
