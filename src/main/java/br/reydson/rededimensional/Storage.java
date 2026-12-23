package br.reydson.rededimensional;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.*;

/** Itens de todos os jogadores, salvos junto com o mundo. Cada tipo de item guarda uma quantidade long. */
public class Storage extends SavedData {
    public static class Account {
        public final Map<CompoundTag, Long> items = new LinkedHashMap<>();
        public boolean restock = true;
    }

    private final Map<UUID, Account> accounts = new HashMap<>();

    public static Storage get(ServerPlayer player) {
        return player.getServer().overworld().getDataStorage()
                .computeIfAbsent(Storage::load, Storage::new, RedeDimensional.MODID);
    }

    public Account account(ServerPlayer player) {
        return accounts.computeIfAbsent(player.getUUID(), id -> new Account());
    }

    /** Chave do item: tudo (NBT, encantamentos, dados de outros mods), menos a quantidade. */
    public static CompoundTag key(ItemStack stack) {
        ItemStack one = stack.copy();
        one.setCount(1);
        return one.save(new CompoundTag()).copy();
    }

    public static ItemStack stack(CompoundTag key, int count) {
        ItemStack stack = ItemStack.of(key.copy());
        if (!stack.isEmpty()) stack.setCount(count);
        return stack;
    }

    /** Guarda ate "amount" itens da pilha e diminui a pilha. */
    public void deposit(ServerPlayer player, ItemStack stack, int amount) {
        if (stack.isEmpty()) return;
        Map<CompoundTag, Long> items = account(player).items;
        CompoundTag key = key(stack);
        long current = items.getOrDefault(key, 0L);
        int moved = (int) Math.min(Math.min(amount, stack.getCount()), Long.MAX_VALUE - current);
        if (moved <= 0) return;
        items.put(key, current + moved);
        stack.shrink(moved);
        setDirty();
    }

    public ItemStack withdraw(ServerPlayer player, CompoundTag key, int amount) {
        Map<CompoundTag, Long> items = account(player).items;
        long current = items.getOrDefault(key, 0L);
        if (current <= 0) return ItemStack.EMPTY;
        ItemStack stack = stack(key, 1);
        if (stack.isEmpty()) return stack; // mod do item foi removido: continua guardado
        int moved = (int) Math.min(current, Math.min(amount, stack.getMaxStackSize()));
        stack.setCount(moved);
        if (current == moved) items.remove(key);
        else items.put(key, current - moved);
        setDirty();
        return stack;
    }

    public static Storage load(CompoundTag tag) {
        Storage storage = new Storage();
        for (Tag raw : tag.getList("accounts", Tag.TAG_COMPOUND)) {
            CompoundTag data = (CompoundTag) raw;
            Account account = new Account();
            account.restock = data.getBoolean("restock");
            for (Tag entry : data.getList("items", Tag.TAG_COMPOUND)) {
                CompoundTag item = (CompoundTag) entry;
                account.items.put(item.getCompound("item"), item.getLong("count"));
            }
            storage.accounts.put(data.getUUID("player"), account);
        }
        return storage;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        accounts.forEach((id, account) -> {
            CompoundTag data = new CompoundTag();
            data.putUUID("player", id);
            data.putBoolean("restock", account.restock);
            ListTag items = new ListTag();
            account.items.forEach((key, count) -> {
                CompoundTag item = new CompoundTag();
                item.put("item", key.copy());
                item.putLong("count", count);
                items.add(item);
            });
            data.put("items", items);
            list.add(data);
        });
        tag.put("accounts", list);
        return tag;
    }
}
