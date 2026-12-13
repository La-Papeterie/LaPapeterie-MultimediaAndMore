package com.cinematv.client.npc;

import com.cinematv.entity.ClubNpc;
import net.minecraft.resources.ResourceLocation;

/** Tenues du personnel : barmans (chemise, gilet, nœud papillon) et danseuses (bikini ou sous-vêtements). */
public final class NpcSkins {
    private static final String[] BARMAN = {"Gilet noir", "Gilet bordeaux", "Gilet gris", "Tablier"};
    private static final String[] DANCER = {"Bikini rouge", "Lingerie noire", "Bikini rose", "Lingerie blanche"};

    private NpcSkins() {}

    public static String name(int role, int outfit) {
        String[] n = role == ClubNpc.BARMAN ? BARMAN : DANCER;
        return n[Math.floorMod(outfit, n.length)];
    }

    public static ResourceLocation texture(int role, int outfit) {
        return new ResourceLocation("multimedia", "textures/entity/npc/" + (role == ClubNpc.BARMAN ? "barman_" : "dancer_")
                + Math.floorMod(outfit, ClubNpc.OUTFITS) + ".png");
    }
}
