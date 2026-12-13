package com.cinematv.compat;

import com.cinematv.shop.BarPrices;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Map;
import java.util.UUID;

/**
 * Caisse enregistreuse du mod La Papeterie Économie en mode « boîte de nuit » (par réflexion, dépendance
 * facultative) : elle porte la carte du bar et ses prix ; le barman sert à ces prix.
 */
public final class EcoBar {
    private static final String CLASS = "fr.lapapeterie.economie.shop.ShopBlockEntity";

    private EcoBar() {}

    private static Object call(Object o, String m, Object... args) throws Exception {
        for (var me : o.getClass().getMethods())
            if (me.getName().equals(m) && me.getParameterCount() == args.length) return me.invoke(o, args);
        throw new NoSuchMethodException(m);
    }

    /** Caisse Économie (avec ou sans TPE intégré). */
    public static boolean isCaisse(BlockEntity be) {
        if (be == null || !be.getClass().getName().equals(CLASS)) return false;
        try {
            return (boolean) call(call(be, "kind"), "caisse");
        } catch (Exception e) {
            return false;
        }
    }

    /** Caisse réglée en « boîte de nuit ». */
    public static boolean isClub(BlockEntity be) {
        if (!isCaisse(be)) return false;
        try {
            return (boolean) call(be, "isClub");
        } catch (Exception e) {
            return false;
        }
    }

    @SuppressWarnings("unchecked")
    public static BarPrices read(BlockEntity be) {
        BarPrices r = new BarPrices(be.getBlockPos());
        try {
            Map<String, Long> m = (Map<String, Long>) call(be, "getBarPrices");
            for (int i = 0; i < BarPrices.MENU.length; i++) {
                var d = BarPrices.MENU[i];
                r.glass[i] = m.getOrDefault("G_" + d.id, BarPrices.defGlass(d));
                r.bottle[i] = m.getOrDefault("B_" + d.id, BarPrices.defBottle(d));
            }
            String shop = (String) call(be, "getShopName"), biz = (String) call(be, "getBusinessName");
            r.company = !shop.isEmpty() ? shop : !biz.isEmpty() ? biz : "Bar";
            r.owner = (UUID) call(be, "getOwner");
            r.ownerName = (String) call(be, "getOwnerName");
        } catch (Exception ignored) {
        }
        return r;
    }

    /** Nouveaux prix ({@code G_<boisson>} / {@code B_<boisson>}, centimes). */
    public static void write(BlockEntity be, CompoundTag t) {
        try {
            for (var d : BarPrices.MENU)
                for (String k : new String[]{"G_" + d.id, "B_" + d.id})
                    if (t.contains(k)) call(be, "setBarPrice", k, Math.max(0L, Math.min(100_000_000L, t.getLong(k))));
            call(be, "changed");
        } catch (Exception ignored) {
        }
    }

    public static boolean canManage(Player p, BlockEntity be) {
        if (p.hasPermissions(2)) return true;
        try {
            return p.getUUID().equals(call(be, "getOwner"));
        } catch (Exception e) {
            return false;
        }
    }

    /** Caisse « boîte de nuit » la plus proche (rayon {@code r}). */
    public static BlockPos nearestClub(Level level, BlockPos c, int r) {
        BlockPos best = null;
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-r, -2, -r), c.offset(r, 2, r)))
            if (isClub(level.getBlockEntity(p)) && (best == null || p.distSqr(c) < best.distSqr(c))) best = p.immutable();
        return best;
    }
}
