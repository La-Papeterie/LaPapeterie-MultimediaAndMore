# Journal des modifications - LaPapeterie-MultimediaAndMore-main

Entrées les plus récentes en haut. Voir `CLAUDE.md` : lire après chaque pull, compléter après chaque push.

## 21/12/2026 - Livraison dans Quality of Life (Yahiito, avec Claude)

- Documentation seulement, pas de nouvelle version : le mod est maintenant livré dans [La Papeterie - Quality of Life](https://github.com/La-Papeterie/LaPapeterie-QualityOfLife) (1.0.0, qui inclut Multimédia 1.1.0). README mis à jour : ne pas installer les deux jars ensemble.
- Le code reste dans ce dépôt ; identifiant, blocs, réglages et sauvegardes inchangés.
- Attention : une nouvelle version d'ici n'arrive chez les joueurs qu'après reconstruction de Quality of Life.

## 21/12/2026 - Version 1.1.0 (Bready, avec Claude)

- MineTravail : offres d'emploi, candidatures, embauche et salaire (`ServerJobs`, appli et site PC) ; « #Métier - pseudo » devant le nom et dans la liste des joueurs.
- Compétences (`com.minephone.skills`) : Force, Endurance, Intelligence, Sociabilité, Agilité ; soif et envie pressante ; données dans `multimedia_skills` (sauvegarde du monde). Onglets « Compétence » (livres, pupitre, toilettes) et « Sport ».
- Sport : tapis, sac, banc, barre de traction, haltères ; exercices au clic ou au clavier, animations du personnage (`GymAnim`), modèles et lumières LED.
- HUD refait (`SkillHud`, `HudDraw`), menu K, barre d'inventaire (`HotbarSkin`), inventaire avec grand aperçu du skin (`InventorySkin`) et chat en bulles (`ChatSkin`) au même style. Son de passage de niveau très baissé.
- Vessie de CinemaTV fusionnée avec celle du HUD : une seule jauge, tous les WC la vident, les verres sans alcool désaltèrent. L'ancienne jauge et ses dégâts sont supprimés.
- Corrige un bug de Minecraft 1.20.1 sur les polices TTF (« lejoueur ») : le texte du téléphone et du PC peut bouger d'un pixel.
- Testé : HUD, inventaire, chat et menu K sur captures en jeu (échelles 2 à 4) ; sport en jeu par Bready ; serveur dédié avec tout le pack démarré sans erreur.
- Non testé : vessie fusionnée au bar, soif et vessie remises à zéro après une mort, MineTravail à plusieurs, client avec tout le pack.
- Attention : le client demande Fabric Loader 0.15 ou plus récent (MixinExtras). Les mixins d'interface sont en `require = 0` : si un autre mod les gêne, l'élément garde l'apparence de Minecraft sans planter. Les favoris JEI peuvent passer sur l'aperçu du skin.
- Les `.bbmodel` de sport dans `fabric/blockbench/` n'ont pas les derniers détails : les modèles à jour sont les JSON de `models/block`.

## 20/12/2026 - Version 1.0.25 (Bready, avec Claude)

- Notes de mise à jour séparées : téléphone (`nouveautes.txt`), table de DJ (`dj_nouveautes.txt`) et PC (`pc_nouveautes.txt`), chacun avec son écran de mise à jour animé (`SoftwareUpdate`). Corrige la version MineOS affichée (1.x plus récent que 2.x de MinePhone).
- Cadre photo (`cadre_photo`) : taille réglable 1 à 8 blocs (accroupi, main vide), affiche une photo ou vidéo imprimée ; une seule vidéo animée à la fois (la plus proche), les autres en miniature.
- Album photo (`album_photo`) : 48 pages, titre et description par page, glisser une impression depuis la barre d'inventaire, livre stylisé avec pages qui tournent et photos scotchées.
- Imprimante : modèle refait dans Blockbench (`fabric/blockbench/imprimante.bbmodel`), écran de façade animé (état, progression, compteur), feuille qui sort, file d'impression, vrais sons (enregistrement Wikimedia Commons, domaine public).
- Menu d'impression (téléphone et PC) : choix de l'imprimante du réseau, couleur ou noir et blanc, 1 à 16 exemplaires. Photocopie depuis l'imprimante (photos, pages, page d'un livre), ouverte à tous.
- Testé en jeu par Bready (sons validés).
- Attention : les tirages N&B des photos sont convertis côté client (texture `photo_gray/<pid>`).

## 20/12/2026 - Version 1.0.24 (Bready, avec Claude)

- Table de DJ, potards : clic sur la couronne = l'aiguille saute à cet endroit ; glisser haut/droite ; Maj = fin ; molette en 20 crans ; clic droit = centre (plus de double-clic).
- Table de DJ, faders : clic sur la piste = saut, clic sur le curseur = attrapé sans saut ; cran central réduit ; molette en 20 crans ; clic droit = centre.
- Corrige 1.0.23 : le bandeau de connexion ne réagit plus qu'au clic (relâcher pouvait fermer la fenêtre de connexion).
- Testé en jeu par Bready.

## 20/12/2026 - Version 1.0.23 (Bready, avec Claude)

- Table de DJ : bandeau bleu « Connexion bloquée ? Ouvrir dans le navigateur » sur une platine arrivée sur la page de connexion Google, comme sur le téléphone (vraie fenêtre, même profil).
- Testé en jeu par Bready.
- Attention : fenêtre de connexion ouverte = navigateur caché coupé (platines, télés, téléphones).

## 20/12/2026 - Version 1.0.22 (Yahiito, avec Claude)

- AirPods (objet en main, posé, inventaire) : nouveau modèle 3D (tête arrondie, embout, grille noire, tige à embout métal, boîtier ouvert), texture `textures/item/airpods_3d.png`. Modèle porté inchangé.
- Blockbench non accessible : modèle JSON écrit à la main, contrôlé par un rendu hors jeu.
- Non testé en jeu.

## 20/12/2026 - Version 1.0.21 (Yahiito, avec Claude)

- AirPods portés : modèle fortement réduit (petit embout et courte tige collés à la tête, ou à la couche externe du skin si elle est affichée). Modèle en main inchangé. Sous un casque d'armure, ils sont désormais cachés.
- Non testé en jeu (compilé, rendu simulé hors jeu).

## 20/12/2026 - Release v1.0.20 (Yahiito, avec Claude)

- Release GitHub publiée à la demande de Yahiito, sans attendre le test en jeu ; README mis à jour (cartes, points de permis).

## 19/12/2026 - Version 1.0.20 (Yahiito, avec Claude)

- Cartes (pack Réaliste) : la photo dessinée est remplacée par la tête (avec chapeau) et le buste du skin du titulaire, en grand et en petit.
- Écran de la carte et du permis : même carte que celle en main, avec points/validité ou lieu de naissance dessous (autres packs : ancien écran, qui montre déjà la tête).
- Télécommande en main : façade dessinée (`textures/item/remote.png`, 256x256, zone utile 96x256) reprenant les touches de l'interface, au lieu des cubes de béton.
- Skin d'un titulaire jamais vu connecté : skin par défaut.
- Non testé en jeu (compilé seulement).

## 19/12/2026 - Version 1.0.19 (Yahiito, avec Claude)

- Lattes en bois (clair et foncé) : fond noir retiré, lattes plaquées au mur (le bloc avait déjà noOcclusion) ; collision inchangée.
- Platines DJ : CD (`textures/block/dj_cd.png`, 64x64, fourni par la session Packs) à la place du disque vanilla.
- Enceinte Bluetooth : 4 faces haut/bas lisaient hors de la texture (UV jusqu'à 23), recadrées.
- Points de permis : voir l'étape ci-dessous.
- Non testé en jeu (compilé seulement).

## 19/12/2026 - Version 1.0.19, étape intermédiaire (Yahiito, avec Claude)

- Points de permis : retirés seulement quand l'amende est payée ou prélevée ; rien si annulée ; jamais pour un véhicule non immatriculé au flash. Points au conducteur réel. Aucun changement requis dans Véhicules.
- Déjà fait en 1.0.18 (retours 1 à 6 : télécommande, iPhone, AirPods, enceinte, LED ; cartes = jar 1.0.16+).
- Reste : lattes sans fond noir, CD des platines, UV de l'enceinte Bluetooth, modèles iPhone du pack Réaliste (côté packs).
- Rien n'est testé en jeu.

## 19/12/2026 - Version 1.0.18 (Yahiito, avec Claude)

- Télécommande : en 1re personne les touches tournaient le dos (rotation corrigée).
- iPhone : coins en quart de cercle fins, tranche unie (liserés blancs venant de la texture de tranche). Le pack Réaliste remplace les modèles d'iPhone : à régénérer côté packs.
- AirPods : modèle 3D en main (au lieu de l'item plat) ; visibles dans les oreilles aussi quand ils sont dans l'emplacement Trinkets (avant : seulement connectés en Bluetooth).
- Enceinte : membranes toujours devant la façade (leur centre passait derrière), poussée des basses réduite.
- LED (dalles, comptoir, anneaux) : lueur plus douce, halo au lieu d'aplats ; couleur toujours réglée par l'appareil.
- Cartes : aucun changement ; le test portait sur la 1.0.15, qui ne contient pas l'affichage du titulaire (depuis 1.0.16).
- Non testé en jeu (compilé seulement).

## 19/12/2026 - Version 1.0.17 (Yahiito, avec Claude)

- Cartes : mise en page du titulaire recalée sur les coordonnées réelles du pack Réaliste (colonne x=195, largeur 228, lignes à y=215…367, corps 19 px). Non testé en jeu.

## 19/12/2026 - Version 1.0.16 (Yahiito, avec Claude)

- Carte d'identité et permis : avec le pack Réaliste 512x512 (pack_level.txt = realiste), le titulaire est dessiné sur la carte (`CardRender`), mise en page mesurée sur le pack : colonne x=195 px, largeur 228 px, lignes de saisie à y=215…367, corps 19 px, encre #222C46. Identité : nom, prénom, naissance, sexe · taille, n° ; permis : nom, prénom, naissance, date de délivrance, n°. Abonnement : rien.
- Non testé en jeu (compilé seulement) : position/taille du texte, lisibilité en inventaire, face avant en main, police par défaut (pas monospace). Le permis n'a pas de ligne « validité » (seulement la délivrance). Textures 64x64 non touchées.

## 19/12/2026 - Version 1.0.15 (Yahiito, avec Claude)

- Table de DJ : les 2 rectangles gris au-dessus des vinyles sont retirés du modèle (vinyles entièrement visibles).
- Enceintes de club : membrane du boomer (`speaker_cone.png`) et du tweeter (`speaker_tweeter.png`, texture à part) au lieu du bloc de charbon vanilla ; textures 64x64 dans le mod, autres tailles dans les packs.
- Non testé en jeu (compilé seulement). À regarder : la bande centrale (x 6,5 à 9,5) mord de ~0,4 px sur le bord intérieur des vinyles (x 6,5 à 6,9) ; LED en anneau et effet de poussée du boomer inchangés dans le code.

## Reprise du journal (historique récent tiré de git)

- 18/12/2026 - Yahiito : Version 1.0.14 : retire l'option de lien du compte du téléphone vers la télé
- 18/12/2026 - Yahiito : Version 1.0.13 : bouton Compte sur les télés (connexion par code YouTube avec le compte du téléphone, retrait du compte)
- 18/12/2026 - Yahiito : Version 1.0.12 : une identité par appareil (téléphone mobile, PC, télé), cadence 30 images/s max, mode économie
- 18/12/2026 - Bready214 : Version 1.0.11 : YouTube TV sur les télés, nom de chaque télé dans le Cast, une identité YouTube par télé
- 18/12/2026 - Yahiito : Version 1.0.10 : UA appliqué avant l'ouverture de la page (fini « HeadlessChrome » sur YouTube Music), webdriver masqué
- 18/12/2026 - Yahiito : Version 1.0.9 : AirPods portés avec texture détaillée dédiée (non écrasée par les packs)
- 18/12/2026 - Yahiito : Version 1.0.8 : AirPods portés plus gros et visibles dans les oreilles
- 18/12/2026 - Yahiito : Version 1.0.7 : UA Chrome réel (sans Edg) et brands cohérents, UA PC pour YouTube Music, Spotify, Deezer, Twitch…
- 18/12/2026 - Yahiito : Version 1.0.6 : détection élargie des navigateurs Chromium (Chrome, Edge, Brave, Opera, Vivaldi), repli, réglage manuel, plus de mention exclusive d'Edge
- 15/12/2026 - Yahiito : Version 1.0.5 : l'écran tenu réaliste ne s'active que pour le pack Réaliste
