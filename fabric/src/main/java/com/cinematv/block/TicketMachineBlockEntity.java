package com.cinematv.block;

import com.cinematv.CinemaTV;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Distributeur de tickets : trois formules (ticket 1 jour, ticket 1 semaine, abonnement mensuel prélevé
 * automatiquement), chacune avec son prix (centimes), sa durée de validité (jours de jeu) et son activation.
 */
public class TicketMachineBlockEntity extends ShopBlockEntity {
    public static final int DAY = 0, WEEK = 1, SUB = 2;
    public static final String[] NAMES = {"Ticket journée", "Ticket semaine", "Abonnement mensuel"};

    public String event = "";
    public final long[] price = {1000, 5000, 15000};
    public final int[] days = {1, 7, 30};
    public final boolean[] enabled = {true, true, true};

    public TicketMachineBlockEntity(BlockPos pos, BlockState state) {
        super(CinemaTV.TICKET_MACHINE_BE.get(), pos, state);
    }

    @Override
    protected void writeSettings(CompoundTag t) {
        t.putString("Event", event);
        for (int i = 0; i < 3; i++) {
            t.putLong("Price" + i, price[i]);
            t.putInt("Days" + i, days[i]);
            t.putBoolean("On" + i, enabled[i]);
        }
    }

    @Override
    protected void readSettings(CompoundTag t) {
        event = clip(t.getString("Event"), 32);
        for (int i = 0; i < 3; i++) {
            if (t.contains("Price" + i)) price[i] = Math.max(0L, Math.min(100_000_000L, t.getLong("Price" + i)));
            if (t.contains("Days" + i)) days[i] = Mth.clamp(t.getInt("Days" + i), 1, 3650);
            if (t.contains("On" + i)) enabled[i] = t.getBoolean("On" + i);
        }
    }
}
