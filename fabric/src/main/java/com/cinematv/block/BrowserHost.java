package com.cinematv.block;

import net.minecraft.core.BlockPos;

import java.util.UUID;

/**
 * Une source qui a son propre navigateur : un écran (emplacement 0) ou une platine de la table DJ (1 et 2).
 * Le gestionnaire de navigateurs (côté client) ne connaît que cette interface.
 */
public interface BrowserHost {
    BlockPos hostPos();

    /** 0 = écran ; 1, 2 = platines A, B d'une table DJ. */
    int slot();

    /** Le navigateur doit-il exister (allumé, adresse définie) ? */
    boolean browserActive();

    String browserUrl();

    /** Format de l'image (largeur, hauteur) pour choisir la résolution. */
    int aspectW();

    int aspectH();

    /** Centre utilisé pour la distance de chargement et la recherche des enceintes. */
    BlockPos audioCenter();

    /** Volume général 0..100 (avant les enceintes). */
    int masterVolume();

    /** Facteur de mixage 0..1 (crossfader / volume de platine) ; 1 pour un écran. */
    float mixGain();

    /** Effets sonores de la source (appliqués par le mixeur du mod). */
    SoundFx soundFx();

    int fxSpeed();

    /** Afficher seulement la vidéo, en plein écran dans la page (sans l'interface du site). */
    boolean cleanVideo();

    /** Joueur qui fait tourner le navigateur de cette source (les autres reçoivent la diffusion). */
    UUID playController();
}
