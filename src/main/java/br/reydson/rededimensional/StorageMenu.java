package br.reydson.rededimensional;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/** Tela de bau grande: 45 espacos de itens e uma barra de botoes. Funciona sem codigo no cliente. */
public class StorageMenu extends ChestMenu {
    private static final int PAGE = 45, PREVIOUS = 45, PAGE_INFO = 47, STORE_ALL = 49, RESTOCK = 51, NEXT = 53, SIZE = 54;

    private final ServerPlayer player;
    private final SimpleContainer view;
    private final CompoundTag[] shown = new CompoundTag[PAGE];
    private int page;

    public StorageMenu(int id, Inventory inventory, ServerPlayer player) {
        this(id, inventory, player, new SimpleContainer(SIZE));
    }

    private StorageMenu(int id, Inventory inventory, ServerPlayer player, SimpleContainer view) {
        super(MenuType.GENERIC_9x6, id, inventory, view, 6);
        this.player = player;
        this.view = view;
        refresh();
    }

    private void refresh() {
        Storage.Account account = Storage.get(player).account(player);
        List<CompoundTag> keys = new ArrayList<>(account.items.keySet());
        keys.removeIf(key -> Storage.stack(key, 1).isEmpty());
        keys.sort((a, b) -> a.getString("id").compareTo(b.getString("id")));

        int pages = Math.max(1, (keys.size() + PAGE - 1) / PAGE);
        page = Math.max(0, Math.min(page, pages - 1));

        view.clearContent();
        for (int i = 0; i < PAGE; i++) {
            int index = page * PAGE + i;
            shown[i] = index < keys.size() ? keys.get(index) : null;
            if (shown[i] == null) continue;
            long count = account.items.get(shown[i]);
            ItemStack icon = Storage.stack(shown[i], 1);
            icon.setCount((int) Math.min(count, icon.getMaxStackSize()));
            addLore(icon, "Guardados: " + String.format("%,d", count));
            view.setItem(i, icon);
        }
        view.setItem(PREVIOUS, button(new ItemStack(Items.ARROW), "Pagina anterior"));
        view.setItem(PAGE_INFO, button(new ItemStack(Items.PAPER), "Pagina " + (page + 1) + " de " + pages));
        view.setItem(STORE_ALL, button(new ItemStack(Items.HOPPER), "Guardar inventario (menos a barra rapida)"));
        view.setItem(RESTOCK, button(new ItemStack(account.restock ? Items.LIME_DYE : Items.GRAY_DYE),
                "Reposicao automatica: " + (account.restock ? "LIGADA" : "DESLIGADA")));
        view.setItem(NEXT, button(new ItemStack(Items.ARROW), "Proxima pagina"));
    }

    private static ItemStack button(ItemStack stack, String name) {
        stack.setHoverName(new TextComponent(name));
        return stack;
    }

    private static void addLore(ItemStack stack, String text) {
        CompoundTag display = stack.getOrCreateTagElement("display");
        ListTag lore = display.getList("Lore", 8);
        lore.add(StringTag.valueOf(Component.Serializer.toJson(new TextComponent(text))));
        display.put("Lore", lore);
    }

    @Override
    public void clicked(int slot, int button, ClickType type, Player who) {
        if (slot >= 0 && slot < SIZE && type != ClickType.QUICK_CRAFT) {
            handleTop(slot, button, type);
        } else {
            super.clicked(slot, button, type, who);
        }
        refresh();
        sendAllDataToRemote();
    }

    private void handleTop(int slot, int button, ClickType type) {
        if (type != ClickType.PICKUP && type != ClickType.QUICK_MOVE) return;
        Storage storage = Storage.get(player);

        if (slot >= PAGE) {
            if (slot == PREVIOUS) page--;
            if (slot == NEXT) page++;
            if (slot == STORE_ALL) {
                Inventory inventory = player.getInventory();
                for (int i = 9; i < 36; i++) {
                    ItemStack stack = inventory.getItem(i);
                    storage.deposit(player, stack, stack.getCount());
                }
                inventory.setChanged();
            }
            if (slot == RESTOCK) {
                Storage.Account account = storage.account(player);
                account.restock = !account.restock;
                storage.setDirty();
            }
            return;
        }

        ItemStack carried = getCarried();
        if (!carried.isEmpty()) {
            storage.deposit(player, carried, button == 1 ? 1 : carried.getCount());
        } else if (shown[slot] != null) {
            if (type == ClickType.QUICK_MOVE) {
                ItemStack stack = storage.withdraw(player, shown[slot], 64);
                moveItemStackTo(stack, SIZE, slots.size(), true);
                storage.deposit(player, stack, stack.getCount()); // sobra volta
            } else {
                setCarried(storage.withdraw(player, shown[slot], button == 1 ? 1 : 64));
            }
        }
    }

    /** Shift+clique no seu inventario guarda o item. */
    @Override
    public ItemStack quickMoveStack(Player who, int index) {
        if (index >= SIZE) {
            Slot slot = slots.get(index);
            ItemStack stack = slot.getItem();
            Storage.get(player).deposit(player, stack, stack.getCount());
            slot.setChanged();
        }
        return ItemStack.EMPTY;
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return slot.container != view;
    }

    @Override
    public boolean canDragTo(Slot slot) {
        return slot.container != view;
    }

    @Override
    public boolean stillValid(Player who) {
        return true;
    }
}
