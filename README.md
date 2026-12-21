<div align="center">

# 📱 La Papeterie — Multimédia and More

**Téléphones, ordinateurs, télévisions et écrans de cinéma dans Minecraft, avec un vrai navigateur web.**

![Minecraft](https://img.shields.io/badge/Minecraft-1.20.1-62B47A)
![Fabric](https://img.shields.io/badge/Fabric-0.16+-DBB68C)
![Java](https://img.shields.io/badge/Java-17-007396)
![Version](https://img.shields.io/badge/version-1.1.0-6C5CE7)
![Licence](https://img.shields.io/badge/licence-All%20Rights%20Reserved-lightgrey)

</div>

> 📦 **Ce mod fait partie de [La Papeterie - Quality of Life](https://github.com/La-Papeterie/LaPapeterie-QualityOfLife)**, un seul jar qui réunit Multimédia, PersoManager, Économie, Véhicules et Temps. Installez ce jar-là, et **pas les deux ensemble** : retirez le jar séparé `multimedia`. Les mondes existants s'ouvrent sans conversion.

Ce mod réunit les anciens **MinePhone** et **CinemaTV** en un seul (`multimedia`). Il est **Fabric uniquement** et les remplace : ne les installez pas en même temps. Il se déclare aussi sous les identifiants `minephone` et `cinematv`, pour que les intégrations des autres mods de la suite continuent de fonctionner.

> ⚠️ Les blocs et objets sont désormais enregistrés sous `multimedia:`. Aucune conversion n’est faite pour ceux d’un monde existant créé avec MinePhone ou CinemaTV : sauvegardez le monde avant de migrer.

---

## Sommaire

- [Fonctionnalités](#-fonctionnalités)
- [Installation](#-installation)
- [Prise en main](#-prise-en-main)
- [Ordinateur, box et imprimante](#-ordinateur-box-et-imprimante)
- [Applications et intégrations](#-applications-et-intégrations)
- [Commandes et configuration](#-commandes-et-configuration)
- [Données et sécurité](#-données-et-sécurité)
- [Compiler depuis les sources](#-compiler-depuis-les-sources)
- [La suite La Papeterie](#-la-suite-la-papeterie)
- [Crédits et licence](#-crédits-et-licence)

## ✨ Fonctionnalités

### 📱 Téléphone et MineOS
- Téléphones avec **carte SIM**, numéro, code **PIN** et code **PUK**. Ouverture au clic droit ou avec la touche **Y** (modifiable dans les contrôles).
- **Propriétaire** : le premier joueur qui déverrouille le téléphone (ou qui s'en sert, sans code) en devient propriétaire ; son nom s'affiche dans Réglages et sur « Ma fiche », avec sa **photo de profil** choisie dans la galerie.
- **Une mémoire par appareil** : chaque téléphone (UUID) et chaque PC garde ses comptes, sa banque, ses photos et ses applis. Les sessions appartiennent à l'appareil, pas au joueur. Un téléphone copié en créatif est vierge.
- **Écran vivant en main** (Forge et Fabric) : le téléphone tenu affiche son écran verrouillé (fond d'écran, heure, date, notifications) ; tenu droit, bras levé, en vue 3ᵉ personne. Avec le pack de ressources **Réaliste** ([LaPapeterie-Packs](https://github.com/La-Papeterie/LaPapeterie-Packs)), l'écran tenu montre l'interface ouverte (application en cours), et les joueurs proches (64 blocs) voient le vrai écran du téléphone, envoyé une fois par seconde en petite image. Sinon (repli léger) : écran verrouillé chez soi, écran neutre (heure, date) chez les autres.
- **Écran verrouillé** : morceau en cours (titre, artiste) avec précédent, lecture/pause et suivant.
- **Écran d'accueil** : icônes **déplaçables** (appui long), **plusieurs pages** avec balayage gauche/droite.
- **Première configuration** d'un téléphone neuf : installation de MineOS, présentation, thème, taille des icônes, texte en gras, connexion au compte MineMail.
- **Mises à jour de MineOS** : à chaque nouvelle version du mod, le téléphone installe la mise à jour puis affiche les nouveautés (avec un résumé des versions manquées). Version affichée dans Réglages.
- **Stockage réel de 32 Go** (Réglages › Général) : applis, photos et vidéos selon leur vraie taille. Téléphone plein = plus de photo, de vidéo ni d'installation.
- **Affichage** : police d'origine ou **police lisse HD** (Réglages › Luminosité et affichage), textes trop longs réduits puis coupés proprement (« … »), interface réduite d'un cran si l'échelle de Minecraft est trop grande.
- Volume médias sur une courbe douce, **émojis** (bouton ☺) dans les champs de texte, **pavé numérique** partout, y compris dans le navigateur.
- **Notifications** classées par application.

### 📞 Appels, messages et contacts
- Contacts, appels vocaux, SMS (iMessage), historique et notifications.
- **Photo de contact** (choisie dans la galerie, visible dans Contacts, Messages et pendant les appels) et **adresse** de contact (recherche dans les lieux du GPS ou position actuelle ; la toucher lance le GPS).
- **Fiches contact** : envoi par « + » → **Contact** ou « Partager la fiche » ; toucher une fiche reçue l'ajoute aux contacts.
- **Groupes de discussion** dans iMessage, MineChats et MineGram : nom, photo, membres ; bouton **ⓘ** pour renommer, ajouter ou retirer des membres, quitter ; bouton **☎** pour un **appel de groupe**.
- **Appels via Simple Voice Chat** s'il est installé (groupe Voice Chat caché) ; sinon micro propre à MinePhone.
- **AirPods** : quand le téléphone joue du son sans enceinte Bluetooth, le joueur porte des AirPods visibles par tous (écouteurs détaillés, identiques quel que soit le pack de textures : modèle et texture `textures/entity/airpods_worn.png` intégrés au mod).
- **Enregistrer une photo reçue** : clic droit sur une photo dans Messages ou sur une publication partagée → « Enregistrer la photo ».
- **Partage** d'un lieu, d'un point ou d'une destination GPS dans Messages, MineChats et MineGram.

### 📷 Photos et vidéos
- Appareil photo et galerie.
- **Vraies vidéos MP4 H.264** (20 images/s, 640 px) avec le son : micro, voix des joueurs proches via Simple Voice Chat, musique de CinemaTV. Durée illimitée.
- Vidéos stockées sur le serveur (`minephone_photos/videos/`) et téléchargées à la demande (cache local `minephone/cache/`).

### 👻 MineChats
- Snaps photo et vidéo (sans limite de durée), chats et **stories** avec barre découpée par snap (clic droit à droite/à gauche pour avancer/reculer), bouton **⬇** pour enregistrer un snap.
- **Story depuis la galerie** et **Souvenirs** : tes snaps reviennent 3 jours après leur envoi (republier, envoyer, enregistrer).
- **Flammes 🔥** : 3 jours d'échange de snaps d'affilée = 3 flammes, puis +1 par jour ; ⌛ = série en danger.
- Couleurs façon Snapchat : **violet** = vidéo, **rouge** = photo, **bleu** = chat.
- **Snap Map** (⌖) : amis connectés sur la carte, avec « Chat » et « Y aller » (GPS). Mode **fantôme**.
- Heure affichée = heure Minecraft (« 14:05 », ou « Mar. 22 Mars · 14:05 » les jours d'avant).

### 📸 MineGram
- Publications, photo de profil, j'aime (aussi sur les commentaires), commentaires façon Insta avec **Répondre** (réponses en retrait, auteur notifié).
- **Messages privés** dans l'appli, **partage** d'une publication en message privé (➤).
- **Identification** @pseudo dans une légende ou un commentaire, avec suggestions dès la première lettre ; la personne est notifiée.
- Onglet ♡ : **Suivre en retour** un nouvel abonné, ou **Message** si tu le suis déjà.

### 🔐 Comptes
- Connexion MineChats / MineGram par **nom d'utilisateur + mot de passe** (l'adresse mail ne sert qu'à l'inscription).
- **Mot de passe oublié** (téléphone et PC) : mot de passe provisoire envoyé sur MineMail.
- **Changer son @** et son mot de passe (MineGram › Modifier le profil ; MineChats › avatar).
- **Connexions gardées** : MineGram, MineChats, MineMail et les sites MineConnect (ANTS, Info.gouv, CréditCraft…) restent connectés après une déconnexion du jeu ou un redémarrage du serveur, jusqu'à « Se déconnecter ».

### 📲 Applications
- **Store** : page de chaque appli (description, taille, catégorie), **notes et avis** partagés par tout le serveur, téléchargements en arrière-plan avec anneau de progression sur l'écran d'accueil.
- **Navigateurs** : Safari intégré, **Chrome** à télécharger (Chromium via MCEF) et appli **Internet** (sites intranet du mod, adaptés au mobile).
- **YouTube** et **YouTube Music** avec lecture en arrière-plan.
- Mail (MineMail), Notes, Calculatrice, Boussole (cap et coordonnées), Lampe torche, Météo, Calendrier, Réglages.
- Jeux : **Serpent**, **Fusion** (tuiles à fusionner) et **Envol** (passer entre les tuyaux).
- Le catalogue dépend des applis installées, des objets utilisés et des mods d'intégration présents.

### 📺 Cast vers CinemaTV
- Sur une vidéo YouTube ou un titre YouTube Music, le bouton Cast envoie la lecture sur un écran **CinemaTV** proche (reprise au même moment).
- **Télécommande** pendant la diffusion : image de la télé, titre, barre d'avance cliquable, lecture/pause, ±10 s, arrêt. Choisir une autre vidéo l'envoie directement sur la télé.

### 🗣️ Lumi, l'assistante vocale
- Dis **« Lumi »** avec le téléphone dans l'inventaire ; elle répond « Oui ? » et écoute ta demande. Appli **Lumi** : toucher l'orbe pour parler, interrupteur pour couper l'écoute.
- **Hors ligne** : reconnaissance [Vosk](https://alphacephei.com/vosk/) (français, avec écoute anglaise en parallèle pour les titres) et voix [Piper](https://github.com/rhasspy/piper) (Windows). Micro de Simple Voice Chat s'il est installé.
- Appels, messages dictés (« envoie salut à Mélissa »), ouverture de n'importe quelle appli, musique sur YouTube Music, diffusion sur la télé (« mets Ciel de Gims sur la télé », « arrête la diffusion »), volume précis, lampe.
- GPS : destination par lieu, rue, contact ou favori, et **lieu le plus proche** (« où est la gare la plus proche »).
- Heure, date, météo, calculs, minuteur, pile ou face, dé, nombre au hasard, blagues, « où suis-je ? ».
- Propose de télécharger une appli manquante ; baisse la musique pendant qu'elle écoute et répond ; ignore les mots parasites et attend la fin de la phrase.
- **Lumi Studio** sur l'ordinateur (admins) : phrases personnalisées avec variantes et morceau libre `{x}`, réponses avec `{x}`, `{heure}`, `{date}`, `{joueur}`, actions enchaînées (appli, musique, GPS, appel, message, lampe, volume, question oui/non, commande serveur), **vocabulaire** avec prononciation. Commandes partagées avec tous les téléphones du serveur.

  Exemple — Phrases : `donne moi un diamant | je veux un diamant` · Réponses : `Tout de suite, {joueur} !` · Actions : `question:Tu es sûr ? ; cmd:/give {joueur} diamond 1`

### 🧭 GPS
- Destination par **adresse**, **lieu**, **balise Xaero's Minimap**, coordonnées **X Y Z**, contact ou **favori** ; liste « À proximité » des lieux et des rues.
- Itinéraire avec **durée, distance, heure d'arrivée**, guidage **vocal** (voix de Lumi, la musique baisse pendant les annonces).
- **Voiture** : routes [FlenixRoads](https://github.com/Bready214/LaPapeterie-FlenixRoads) et chemins de terre ; **à pied** : trajet le plus court.
- **Carte** lue depuis les textures de **Xaero's World Map** (scan local en secours) : glisser pour se déplacer, clic droit glissé pour tourner, molette pour zoomer, boussole (mode boussole ou nord en haut). Toucher la carte pose un point → **S'y rendre** ou affiche l'adresse.
- **Mini-carte** quand le téléphone est rangé : itinéraire, rue actuelle, vitesse en km/h (rouge au-dessus de la limite), panneau de limitation, zoom à la touche **N**.
- Destination ajoutée en point de passage temporaire sur Xaero's Minimap ; **partage** d'une destination (⇪) par message.
- **Réseau de rues** tracé à l'**Outil Voirie** (admins) : types de voie, nom, sens unique, vitesse, **péage**, **pont** ou **tunnel**, interdiction aux voitures, ville, code postal et pays. Le GPS calcule sur ce réseau (sens uniques respectés, option « Sans péage »), annonce les rues (« tournez à droite sur Rue de la Paix »), les péages, ponts et tunnels.
- **Péages débités** sur le compte bancaire en passant en véhicule.
- **Outil Adresses** : numéros de maison (bis, ter, nom de commerce) proposés selon le côté de la rue ; étiquettes affichées en tenant un outil.
- Appli PC **Gestion GPS** (admins) : adresses nommées partagées et onglet **Rues**.

### 📅 Date, heure et météo
- Date et heure du monde fournies par [La Papeterie - Temps](https://github.com/La-Papeterie/LaPapeterie-Temps) (**obligatoire**) : téléphone, PC, messages, banque, mails et sites affichent le jour et l'heure Minecraft (« Mardi 22 Mars 2010 »). L'heure suit le soleil selon la saison.
- Les dates enregistrées restent fixes, même quand la durée des journées change.
- Appli **Calendrier** : vue du mois et événements personnels.
- **Météo par zones** : outil **Zone météo** (admins, sélection A/B nommée « ville, pays ») ; l'appli Météo affiche la ville, le pays, la température de saison, les **prévisions** de Temps (heure par heure : beau temps, pluie, orage ; « Pluie vers 14:00 », « Fin de l'orage vers 18:30 ») et l'heure du **lever et du coucher du soleil** du jour (selon la saison).

### 🔊 Enceinte Bluetooth
Les enceintes de club (boomer et tweeter) ont leurs propres textures `speaker_cone.png` et `speaker_tweeter.png` (64x64 dans le mod ; autres définitions via les packs La Papeterie).
- Bloc **Enceinte Bluetooth** (clic droit pour l'allumer) ; *Réglages → Bluetooth* : recherche des enceintes allumées à **50 blocs**.
- La musique du téléphone sort sur l'enceinte : **tous les joueurs proches l'entendent**, synchronisés, plus faible avec la distance. Chaque téléphone reste indépendant (pas de superposition). La musique s'arrête si le téléphone n'est plus sur le joueur.
- **Autoradio des véhicules** : avec La Papeterie - Véhicules, les radios des véhicules MTS apparaissent aussi dans la liste et diffusent la musique en suivant le véhicule.

### 💻 Ordinateur, box et imprimante
- **Ordinateur portable** à fenêtres : navigateurs **Navigateur** et **Chrome** (Wi-Fi requis), Photos (import depuis ton vrai PC, envoi vers le téléphone par Bluetooth), Bloc-notes, Paramètres (fond d'écran personnel, police), Lumi Studio et Gestion GPS.
- **Box Internet** pour créer un réseau Wi-Fi local, **imprimante** pour les documents et photos.
- Sites de rôle-play : messagerie, réseau social, banque, ANTS et services publics.

### 🏦 Banque et administration
- **CréditCraft** : connexion avec l'e-mail et le mot de passe du personnage (PersoManager), comptes, IBAN, virements, bénéficiaires enregistrés et historique.
- Cartes d'identité, permis et amendes (Info.gouv, ANTS). Avec PersoManager 1.8.3 ou plus récent, la photo de la carte d'identité et du permis montre le personnage (coiffure comprise).
- **Titulaire sur la carte** : avec le pack de ressources **Réaliste 512x512**, la tête et le buste du skin du titulaire remplacent la photo dessinée, et ses informations sont écrites sur la carte d'identité et le permis (en main, dans l'inventaire, au sol). Le clic droit ouvre la même carte en grand, avec points et validité ou lieu de naissance. Sans ce pack, la carte reste inchangée (infobulle et clic droit). La carte d'abonnement n'affiche aucune donnée personnelle.
- **Points de permis** : retirés seulement quand l'amende est payée ou prélevée ; rien si elle est annulée ou si le véhicule n'était pas immatriculé.
- API `Economy`, `Identity` et `BusinessApi` pour les autres mods.

### 🏢 MineBusiness (entreprises)
- **Demande de création** (nom, activité) depuis l'appli MineBusiness (Store) ; plusieurs entreprises possibles.
- Demande **acceptée ou refusée** par un admin (permission 2) ou un joueur au rôle **mairie** (`/minebusiness mairie ajouter|retirer <joueur>`).
- Chaque entreprise a **son propre compte bancaire** (La Papeterie - Économie si présent, sinon CréditCraft interne) : solde, opérations, virement vers le compte du patron, apports des membres.
- Le patron gère les **membres** ; l'onglet **Ventes** liste les ventes des stations-service reliées (mod Véhicules).
- API serveur `com.minephone.api.BusinessApi` : entreprises d'un joueur, compte, crédit/débit et `recordSale(...)` (voir la Javadoc).

### 💼 MineTravail (emplois)
- Offres d'emploi, candidatures et suivi, depuis l'appli MineTravail (Store) ou le site de l'ordinateur ; les administrateurs publient les offres, embauchent et licencient depuis le même site.
- Le métier s'affiche devant le pseudo (« #Policier - pseudo ») et le salaire est versé sur le compte bancaire pour chaque jour travaillé.

### 💪 Compétences, sport et HUD
- **5 compétences** de 0 à 100 : Force, Endurance, Intelligence, Sociabilité et Agilité, gagnées en pratiquant. Détail et bonus avec la touche **K**.
- **Salle de sport** (onglet Sport) : tapis de course, sac de frappe, banc de musculation, barre de traction et haltères, avec animations du personnage. Les touches s'affichent à l'écran.
- **Livres de savoir**, pupitre et toilettes (onglet Compétence). **Soif** et **envie pressante** s'ajoutent à la faim.
- **HUD** : portrait, vie, armure, faim, soif, envie pressante et compétences. La barre d'inventaire, l'inventaire du joueur (grand aperçu du skin) et le chat sont au même style.

### 🎬 Cinéma, télévision et soirées

#### 📺 Écrans, TV et médias
- **SmartScreen** (écrans de cinéma et télévisions, multi-blocs) avec **OS intégré, applis et navigateur web** (navigateur Chromium du joueur : Chrome, Edge, Brave, Opera, Vivaldi…) : télécommande, réglages d'image et de son, sortie audio vers les enceintes.
- **Screen (vidéo DJ)** : écran vidéo pouvant afficher le flux vidéo lié à une platine DJ.
- **Médiathèque du monde** : import et partage d'images, de vidéos et de fichiers audio compatibles (stockés dans `cinematv_media` dans le dossier du monde).
- **Radio** et choix des sons diffusés par les enceintes.
- Seul le son des écrans CinemaTV passe par les enceintes : le son des navigateurs des autres mods (téléphone MinePhone, YouTube…) n'est ni capturé ni coupé.
- Le son du club (enceintes, tables DJ, écrans) peut être enregistré dans les vidéos de MinePhone.
- Réglages de performance côté client pour les navigateurs et leur distance de chargement.

#### 🎧 Son, platine DJ et microphone
- **Platine DJ** à deux platines : crossfader, faders, potards (égaliseur, filtres), pads d'effets lumineux, BPM réglable (TAP, molette).
- **Boucles (loop)** sur chaque platine : LOOP IN, boucle de 1/4 à 32 temps (÷2 / ×2 ou molette), activation/coupure en direct ; état synchronisé par le serveur, son entendu par tous les joueurs.
- **Enceintes**, **line arrays** et **retours de scène**, avec zones sonores et **outil son** pour le réglage audio.
- **Micro à main**, **pied de micro** et **micro oreillette** (porté sur la tête), reliables à la table DJ (accroupi + clic droit sur la table).
- Réglages du micro : égaliseur, écho, réverbération et autotune.
- L'intégration de la voix au chat vocal nécessite **Simple Voice Chat**.

#### 💡 Éclairage et effets de scène
- **Projecteurs de scène**, **lyres motorisées**, **projecteurs laser** (éditeur de programmes laser), **laser plafond**, **derby**, **stroboscopes**, **boule à facettes** et **canon UV (lumière noire)**.
- **Dalles LED de piste** : dalles noires éteintes, seules les cases allumées brillent.
- Effets : **machine à fumée**, **machine à flammes**, **fontaine pyrotechnique**, **jet de CO₂**, **canon à confettis**.
- **Treillis alu** et **jonctions de treillis** pour accrocher l'éclairage.
- **Outil de réglage** pour nommer et configurer chaque appareil.

#### 🏗️ Décor et construction
- Cinéma : **fauteuils de cinéma** (on peut s'asseoir).
- Boîte de nuit : **canapés VIP** (avec accoudoir), **table VIP** en verre fumé noir poli, **tabourets de bar**, **enseignes néon** (BAR, logo, tube néon) au texte personnalisable.
- Construction : **béton ciré** et sa dalle, **panneaux à lattes** (clair, foncé), **vitre miroir**, **gaine de ventilation**.
- Sanitaires : **toilettes**, **urinoir**, **lavabo**.
- **Caméras de surveillance** et **moniteurs** pour afficher leur image.
- **Ordinateur de gestion** : applis BAR (prix) et BILLETTERIE (réglages), interface soignée.

#### 🍸 Bar et boissons
- **Comptoir de bar** qui se raccorde tout seul en coin intérieur ou extérieur, comme un escalier.
- Décor de bar : seau à champagne, tireuse à bière, pyramide de champagne, casier à vin, bouteilles de spiritueux, cocktails.
- **12 bouteilles** fabricables en survie : vodka, whisky, rhum, pastis, bière, champagne, jus d'orange, jus de pomme, cola, soda à l'orange, limonade, sirop de grenadine. Avec **Croptopia**, ses fruits et céréales servent aux recettes ; sinon, des ingrédients vanilla.
- **Verres** (3 vitres → 4 verres) et **flûte à champagne**, en 3D : verre transparent, boisson (couleur et hauteur) qui suit le contenu réel, en main comme dans l'inventaire.
- Verres et bouteilles à poser sur **n'importe quel bloc**, un par coin, **4 maximum par bloc** ; sur une table VIP, sur le plateau. Clic droit sur un verre posé = le reprendre ; on boit en main.
- Bouteille + clic droit sur un verre = une dose (4 max, mélanges possibles). **Toutes les bouteilles se boivent au goulot** (clic droit maintenu).
- **Étagère à bouteilles** et **étagère à verres** : 5 emplacements en haut, 5 en bas, objets visibles ; objet en main + clic droit = ranger, main vide = reprendre.
- **Commande au barman** à la **caisse enregistreuse de La Papeterie - Économie** (option « Boîte de nuit », bouton « Prix du bar… ») : verre ou bouteille payé en **espèces ou par carte**, recette versée au gérant. Un alcool fort se commande pur (2 doses) ou allongé (1 dose + 3 de diluant), au même prix.

#### 🥴 Ivresse et envie pressante
- **Ivresse selon le degré** de chaque alcool (vodka/whisky/rhum 40°, pastis 45°, champagne 12°, bière 5°) et de la quantité réellement bue ; le taux baisse d'une unité toutes les 2 minutes.
- Effets : caméra qui tangue et marche en zigzag, réglables dans `config/cinematv-common.toml` (activables séparément, intensités, fréquence, durée, progression).
- **Envie pressante** : chaque boisson remplit la vessie (jauge ronde du HUD). Presque pleine, elle ralentit le joueur jusqu'au passage aux **toilettes** (clic droit ; accroupi = simplement s'asseoir) ou à l'**urinoir**.

#### 🧍 Personnel (PNJ)
- **Barman** (clic droit = commander à la caisse la plus proche) et **danseuses** qui se promènent et dansent aux **barres de pole dance** (empilables, socle lumineux) avec une emote Emotecraft du dossier `emotes/`.
- Tenue, nom, danse, zone et rythme réglables avec l'outil de réglage.
- Avec **La Papeterie - PersoManager** : vrai personnage (visage généré, coiffure 3D, silhouette homme ou femme), éditeur via **Outil de réglage → « Personnaliser l'apparence… »** (bouton « Nouveau visage aléatoire »), et vêtements PersoManager acceptés (clic droit avec un vêtement). Sans PersoManager, rien ne change.

#### 🎟️ Billetterie
- **Distributeur de tickets** : ticket journée, ticket semaine et **abonnement mensuel** prélevé automatiquement sur le compte bancaire (résiliable : accroupi + clic droit sur la carte). Paiement en espèces ou par carte.
- Réglages dans l'ordinateur de gestion (appli BILLETTERIE) : nom de l'entreprise, prix et durée de validité de chaque formule.
- Tickets datés avec le **calendrier du monde** de MinePhone.
- **Scanner d'entrée** : ticket ou abonnement valide = **signal redstone** de 3 s (portes, portillons…).

## 📦 Installation

**Recommandé** : installez [Quality of Life](https://github.com/La-Papeterie/LaPapeterie-QualityOfLife/releases/latest), qui contient déjà ce mod et La Papeterie - Temps. La suite de cette section décrit les besoins du mod et l'installation du jar séparé, à ne pas combiner avec Quality of Life.

| Composant | Requis ? | Détail |
|---|---|---|
| Minecraft | Oui | 1.20.1 |
| Fabric Loader + Fabric API | Oui | Loader 0.16+ (pas de version Forge) |
| [La Papeterie - Temps](https://github.com/La-Papeterie/LaPapeterie-Temps) | **Oui** | Calendrier du monde, heure et saisons. |
| Navigateur Chromium (Chrome, Edge, Brave, Opera / Opera GX, Vivaldi, Chromium) | **Oui côté client** | Navigateur des écrans, téléphones et ordinateurs : détecté automatiquement (dossiers habituels et registre Windows). Si rien n'est trouvé, écrire le chemin de l'exécutable dans `config/multimedia_navigateur.txt` (ou variable `MULTIMEDIA_BROWSER`). Le navigateur se présente avec sa vraie version de Chrome (jamais « HeadlessChrome », appliqué avant l'ouverture de la page) ; l'appareil décide de l'identité : **téléphone** = Chrome Android mobile (version mobile de tous les sites), **ordinateur** = Chrome de PC, **télés et écrans de cinéma** = télé connectée (youtube.com/tv). Images du navigateur limitées à 30/s ; `modeEconomie=true` dans `config/cinematv-client.properties` : 15 images/s, JPEG plus léger, un seul navigateur de fond (PC modestes). MCEF n'est plus utilisé. |
| La Papeterie - Économie, Véhicules, FlenixRoads | Non | Intégrations facultatives (paiements, permis et amendes, GPS). |
| Simple Voice Chat | Non | Appels et micro (serveur + clients). |
| Xaero's Minimap | Non | Balises utilisables comme destinations GPS. |

1. Retirez `MinePhone` et `CinemaTV` s'ils sont installés.
2. Installez le jar `multimedia` et La Papeterie - Temps sur le serveur et les clients.

## 🎮 Prise en main

1. Récupérez un téléphone et une carte SIM dans le jeu (ou dans l’onglet créatif).
2. Activez la carte SIM en la plaçant dans votre inventaire; consultez son infobulle pour ses informations de déverrouillage.
3. Insérez la SIM dans le téléphone, puis utilisez le téléphone au clic droit ou avec **Y**.
4. Utilisez les applications pour gérer vos contacts, messages, photos et services.
5. Après plusieurs erreurs de PIN, utilisez le PUK de la carte SIM pour la débloquer.

Le PIN et le PUK sont associés à la carte et visibles dans son infobulle : traitez la carte comme un objet de jeu permettant l’accès au compte lié.

## 🖥️ Ordinateur, box et imprimante

- Placez la **box Internet** et configurez le réseau depuis son interface.
- Connectez un ordinateur à un réseau Wi-Fi disponible dans sa portée (jusqu’à 40 blocs selon le code du mod).
- Interagissez avec l’ordinateur pour ouvrir son interface et lancer les applications/sites intégrés.
- Reliez ou utilisez une imprimante réseau depuis les fonctions prévues en jeu.
- Le navigateur ouvre les sites internes du mod et le web, avec le navigateur Chromium du joueur.

## 🧩 Applications et intégrations

Certaines fonctions nécessitent un autre mod de la suite :

| Intégration | Fonction |
|---|---|
| [La Papeterie - Économie](https://github.com/La-Papeterie/LaPapeterie-Economie) | Services économiques et paiements ; comptes bancaires des entreprises MineBusiness. |
| [La Papeterie - Véhicules](https://github.com/La-Papeterie/LaPapeterie-Vehicules) | Fonctions liées aux amendes et aux permis. |
| [PersoManager](https://github.com/Bready214/LaPapeterie-PersoManager) | Intégration d’identité ; un **changement de nom** change l'adresse mail perso (prenom.nom@minemail.fr) partout (comptes MineChats/MineGram, messages, carte d'identité), mots de passe inchangés ; partout où une personne est nommée (banque, sites, virements, contacts…), le téléphone affiche son **prénom + nom RP** (repli sur le pseudo si le personnage n’est pas créé). |

Ces mods ne sont **pas** requis pour installer ou utiliser le téléphone et les applications de base.

## 💬 Commandes et configuration

### Commandes

| Commande | Permission | Effet |
|---|---:|---|
| `/minephone mail <adresse> <categorie>` | 2 | Définit une catégorie/rôle pour une adresse connue (`agent`, `banquier`, `particulier`). |
| `/minephone pro <joueur> <role>` | 2 | Gère le droit de créer un compte professionnel (`agent`, `banquier`, `aucun`). |
| `/creditcraft donner <joueur> <montant>` | 2 | Crédite le compte CréditCraft du joueur. |
| `/creditcraft amende <joueur> <montant> <motif>` | 2 | Ajoute une amende au joueur. |
| `/minebusiness mairie ajouter <joueur>` / `retirer <joueur>` | 2 | Donne ou retire le rôle mairie (valide les demandes d’entreprise). |
| `/minephone sim <numéro> [joueur]` | 2 | Redonne une carte SIM déjà attribuée (même numéro, PIN et PUK), par exemple après la perte du téléphone. |
| `/minephone revoquer <joueur>` | 2 | Révoque l'identité (comme « Révoquer » sur Info.gouv). |

Les adresses GPS partagées se gèrent dans l'appli PC **Gestion GPS**, et les zones météo avec l'objet **Zone météo** (réservés aux admins).

Certaines fonctions et intégrations téléphoniques sont accessibles par les applications plutôt que par une commande.

**Révocation d'identité** (Info.gouv ou commande) : tout ce qui concerne la personne est supprimé : boîtes mail, comptes MineChats/MineGram et tout leur contenu (publications, messages, j'aime, commentaires, stories, scores), compte bancaire, entreprises dont elle est propriétaire (et leur compte), rôle pro. Avec PersoManager, son personnage est effacé : elle en recrée un (à sa prochaine connexion si elle est absente).

### Configuration

Le calendrier du monde, l'heure et les saisons sont réglés dans La Papeterie - Temps (`config/lapapeterie-temps.json`, commandes `/date` et `/temps`).

## 💾 Données et sécurité

- Les données téléphoniques du serveur sont sauvegardées dans les données du monde (`minephone.dat`).
- Les fichiers de photos sont conservés dans `minephone_photos/` à côté des données du monde.
- Les messages, photos et autres données peuvent être visibles ou accessibles par les joueurs concernés; utilisez le mod en connaissance de cause sur un serveur partagé.
- Le contenu web passe par un navigateur Chromium (Chrome, Edge, Brave, Opera, Vivaldi…) côté client. La disponibilité des services externes et des pages dépend de leur accès réseau et de leurs conditions d’utilisation.

### 🖼️ Qualité des textures

Les textures sont en **64x64**. Les autres définitions (16x16 à 512x512) viennent des packs de ressources La Papeterie : dépôt [La-Papeterie/LaPapeterie-Packs](https://github.com/La-Papeterie/LaPapeterie-Packs), onglet Releases. Avec le pack **Réaliste**, l'écran tenu montre l'interface ouverte et les joueurs proches voient le vrai écran du téléphone.
Pour repasser une texture ajoutée en 64x64 : `java tools/Upscale64.java .` (l'original est sauvegardé automatiquement dans le bon niveau).

## 🛠️ Compiler depuis les sources

Prérequis : **JDK 17**.

```bash
./gradlew -p fabric build
```

Le jar est généré dans `fabric/build/libs/`. Il faut le jar Fabric de La Papeterie - Temps (dépôt voisin `LaPapeterie-Temps-main`).

**Lumi** (non versionné) : place `vosk-0.3.45.jar` dans `lumi_dl/` et les fichiers `model.zip`, `piper.zip` (dossier `piper/` de Piper Windows), `voice.onnx`, `voice.onnx.json` dans `lumi_assets/assets/minephone/lumi/`. Sur Mac/Linux, la reconnaissance vocale n’est pas incluse.

## 🧩 La suite La Papeterie

La Papeterie est une suite de mods développée par **Bready**, en collaboration avec **Yahiito**. Les projets restent indépendants : leurs dépendances sont indiquées dans chaque dépôt.

| Mod | Auteur | Description |
|---|---|---|
| [La Papeterie - ArchitectureCraft](https://github.com/Bready214/LaPapeterie-ArchitectureCraft) | Bready | Portage 1.20.1 d'ArchitectureCraft : toits, colonnes, arches, fenêtres, escaliers… |
| [La Papeterie - Casino](https://github.com/Bready214/LaPapeterie-Casino) | Bready | Jetons de casino et caisse de change pour MineVegas Casino. |
| [La Papeterie - Multimédia and More](https://github.com/La-Papeterie/LaPapeterie-MultimediaAndMore) | Bready | Téléphones, ordinateurs, télévisions et écrans de cinéma avec un vrai navigateur (ex-MinePhone et CinemaTV). |
| [La Papeterie - ColonyLife](https://github.com/Bready214/LaPapeterie-ColonyLife) | Bready | Citoyens MineColonies vivants : discussions par IA, mémoire, affinité. |
| [La Papeterie - EarthHudFix](https://github.com/Bready214/LaPapeterie-EarthHudFix) | Bready | Masque les lignes de debug d'Earth Platform quand l'écran F3 est fermé. |
| [La Papeterie - Économie](https://github.com/La-Papeterie/LaPapeterie-Economie) | Yahiito | Euros, comptes bancaires, cartes bancaires avec code, distributeurs. |
| [La Papeterie - Electricity](https://github.com/Bready214/LaPapeterie-Electricity) | Bready | Électricité réaliste : volts, ampères, câbles, générateurs, batteries et machines. |
| [La Papeterie - EssentialsX](https://github.com/La-Papeterie/LaPapeterie-EssentialsX) | Yahiito | Commandes essentielles (téléportation, admin, chat, modération) avec rôles et permissions. |
| [La Papeterie - FlenixRoads](https://github.com/Bready214/LaPapeterie-FlenixRoads) | Bready | Portage 1.20.1 de FlenixRoads : routes à hauteur variable, peintures au sol, trottoirs. |
| [La Papeterie - MalisisDoors](https://github.com/Bready214/LaPapeterie-MalisisDoors) | Bready | Portage 1.20.1 de MalisisDoors : portes animées et coulissantes, rideaux, digicode… |
| [La Papeterie - MTR](https://github.com/La-Papeterie/LaPapeterie-MTR) | Yahiito | Addon Minecraft Transit Railway : rails tout droit et rapides, styles de voie, rames, écrans et annonces de gare. |
| [La Papeterie - NoCraft](https://github.com/La-Papeterie/LaPapeterie-NoCraft) | Yahiito | Désactivation des recettes de craft en jeu, par recette ou par mod. |
| [La Papeterie - PersoManager](https://github.com/Bready214/LaPapeterie-PersoManager) | Bready | Création et personnalisation du personnage (taille, carrure, tête, couleur, nom RP). |
| [La Papeterie - Temps](https://github.com/La-Papeterie/LaPapeterie-Temps) | Yahiito | Durée des journées réglable, soleil qui se couche plus tard l'été, calendrier du monde commun aux mods. |
| [La Papeterie - Véhicules](https://github.com/La-Papeterie/LaPapeterie-Vehicules) | Yahiito | Addon Immersive Vehicles : stations-service, radars, avis de contravention, cartes grises. |
| [La Papeterie - WorldGuard](https://github.com/La-Papeterie/LaPapeterie-WorldGuard) | Yahiito | Régions protégées avec flags, membres et règles pour chaque mod installé. |

## 📄 Crédits et licence

Mod développé par **Bready** pour la suite La Papeterie.

Tous droits réservés.
