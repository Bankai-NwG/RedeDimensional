package br.reydson.rededimensional;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Repoe o item da mao quando ele acaba por uso (colocar, comer, atirar) ou quando a ferramenta quebra. */
public class Restock {
    private record Held(ItemStack stack, int slot, int uses) {}

    private final Map<UUID, Map<InteractionHand, Held>> last = new HashMap<>();

    @SubscribeEvent
    public void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        Map<InteractionHand, Held> hands = last.computeIfAbsent(player.getUUID(), id -> new HashMap<>());

        for (InteractionHand hand : InteractionHand.values()) {
            Held before = hands.get(hand);
            ItemStack now = player.getItemInHand(hand);
            int slot = hand == InteractionHand.MAIN_HAND ? player.getInventory().selected : -1;

            if (before != null && now.isEmpty() && !before.stack().isEmpty() && before.slot() == slot
                    && uses(player, before.stack()) > before.uses()) {
                refill(player, hand, before.stack());
                now = player.getItemInHand(hand);
            }
            hands.put(hand, new Held(now.copy(), slot, now.isEmpty() ? 0 : uses(player, now)));
        }
    }

    private static int uses(ServerPlayer player, ItemStack stack) {
        return player.getStats().getValue(Stats.ITEM_USED.get(stack.getItem()))
                + player.getStats().getValue(Stats.ITEM_BROKEN.get(stack.getItem()));
    }

    private static void refill(ServerPlayer player, InteractionHand hand, ItemStack old) {
        Storage storage = Storage.get(player);
        Storage.Account account = storage.account(player);
        if (!account.restock) return;

        CompoundTag key = Storage.key(old);
        if (!account.items.containsKey(key)) {
            if (!old.isDamageableItem()) return;
            // ferramenta quebrada: serve outra do mesmo tipo
            key = account.items.keySet().stream()
                    .filter(k -> Storage.stack(k, 1).getItem() == old.getItem())
                    .findFirst().orElse(null);
            if (key == null) return;
        }
        player.setItemInHand(hand, storage.withdraw(player, key, 64));
    }

    @SubscribeEvent
    public void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        last.remove(event.getPlayer().getUUID());
    }
}
