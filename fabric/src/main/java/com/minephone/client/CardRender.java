package com.minephone.client;

import com.minephone.MinePhone;
import com.minephone.item.IdCardItem;
import com.minephone.item.LicenseItem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;

/**
 * Carte d'identité et permis : avec le pack Réaliste (512x512), qui laisse les champs vides, le titulaire est écrit
 * par-dessus la carte (en main, dans l'inventaire, au sol). Sans ce pack, la carte reste telle quelle (infobulle et clic droit).
 */
public final class CardRender {
    private static final Map<BakedModel, BakedModel> ORIGINAL = new HashMap<>();
    /** Mise en page mesurée sur le pack Réaliste 512 (px du 512) : colonne x=195, traits jusqu'à 423, lignes de saisie à y = 215…367. */
    private static final float COL_X = 195 / 512f, WIDTH = 228 / 512f, BODY = 19 / 512f;
    private static final float[] BASE = {213 / 512f, 251 / 512f, 289 / 512f, 327 / 512f, 365 / 512f};
    private static final int INK = 0xFF222C46;

    private CardRender() {}

    public static void init() {
        net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin.register(plugin -> {
            ORIGINAL.clear();
            plugin.modifyModelAfterBake().register((model, ctx) -> {
                if (model == null || !isCardModel(ctx.id())) return model;
                var wrap = new net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel() {
                    { wrapped = model; }
                    @Override public boolean isCustomRenderer() { return true; }
                };
                ORIGINAL.put(wrap, model);
                return wrap;
            });
        });
        for (var item : new net.minecraft.world.item.Item[]{MinePhone.ID_CARD.get(), MinePhone.LICENSE.get()})
            net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry.INSTANCE.register(item,
                    (stack, ctx, pose, buf, light, overlay) -> render(stack, ctx, pose, buf, light, overlay));
    }

    private static boolean isCardModel(ResourceLocation k) {
        return k instanceof ModelResourceLocation mrl && "inventory".equals(mrl.getVariant()) && MinePhone.MODID.equals(k.getNamespace())
                && (k.getPath().equals("carte_identite") || k.getPath().equals("permis_conduire"));
    }

    private static void render(ItemStack stack, ItemDisplayContext ctx, PoseStack pose, MultiBufferSource buf, int light, int overlay) {
        var ir = Minecraft.getInstance().getItemRenderer();
        BakedModel shown = ir.getModel(stack, null, null, 0);
        BakedModel orig = ORIGINAL.getOrDefault(shown, shown);
        ir.renderModelLists(orig, stack, light, overlay, pose, buf.getBuffer(ItemBlockRenderTypes.getRenderType(stack, true)));
        if (!HeldPhoneScreen.realistic()) return;
        String[] lines = lines(stack);
        if (lines == null) return;
        Font font = Minecraft.getInstance().font;
        pose.pushPose();
        // Face avant de l'objet plat (z = 8,5/16), un poil devant pour ne pas scintiller avec la texture
        pose.translate(0, 0, 8.5f / 16f + 0.0006f);
        float s = BODY / 8f, maxW = WIDTH;
        for (int i = 0; i < lines.length && i < BASE.length; i++) {
            String t = lines[i];
            if (t == null || t.isBlank()) continue;
            float w = font.width(t);
            float sx = Math.min(s, w > 0 ? maxW / w : s);
            float x = COL_X, y = 1 - BASE[i];
            pose.pushPose();
            pose.translate(x, y, 0);
            pose.scale(sx, -s, s);
            font.drawInBatch(t, 0, -7, INK, false, pose.last().pose(), buf, Font.DisplayMode.NORMAL, 0, 0xF000F0);
            pose.popPose();
        }
        pose.popPose();
    }

    /** Les 5 lignes du titulaire (null = carte vierge ou autre objet). */
    private static String[] lines(ItemStack s) {
        if (s.getItem() == MinePhone.ID_CARD.get()) {
            CompoundTag d = IdCardItem.data(s);
            if (d.getString("nom").isEmpty()) return null;
            return new String[]{d.getString("nom"), d.getString("prenom"), d.getString("naissance"),
                    d.getString("sexe") + (d.getString("taille").isEmpty() ? "" : " · " + d.getString("taille")), d.getString("numero")};
        }
        if (s.getItem() == MinePhone.LICENSE.get()) {
            CompoundTag d = LicenseItem.data(s);
            if (d.getString("nom").isEmpty()) return null;
            String deliv = d.contains("delivre") ? com.minephone.client.gui.Ui.dateNum(d.getLong("delivre")) : "";
            return new String[]{d.getString("nom"), d.getString("prenom"), d.getString("naissance"), deliv, d.getString("numero")};
        }
        return null;
    }
}
