package pl.kitcollector;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import java.util.Locale;

public final class KitCollectorClient implements ClientModInitializer {
    private static final int LEFT_CLICK = 0;
    private static final int RIGHT_CLICK = 1;

    private enum Stage { IDLE, WAIT_KIT, WAIT_REWARD, CLEAN }
    private static KeyBinding key;
    private static Stage stage = Stage.IDLE;
    private static ScreenHandler firstMenu;
    private static int ticks, emptyTicks;

    @Override public void onInitializeClient() {
        key = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.kitcollector.activate", GLFW.GLFW_KEY_K,
            KeyBinding.Category.create(Identifier.of("kitcollector", "main"))));
        ClientTickEvents.END_CLIENT_TICK.register(KitCollectorClient::tick);
    }

    private static void tick(MinecraftClient c) {
        if (c.player == null || c.interactionManager == null) { reset(); return; }
        if (key.wasPressed()) {
            if (stage != Stage.IDLE) { reset(); return; }
            c.player.networkHandler.sendChatCommand("kit");
            stage = Stage.WAIT_KIT; ticks = 0;
        }
        if (stage == Stage.IDLE) return;
        ticks++;

        if (stage == Stage.WAIT_KIT) {
            if (!(c.currentScreen instanceof HandledScreen<?>)) return;
            ScreenHandler h = c.player.currentScreenHandler;
            int end = Math.max(0, h.slots.size() - 36);
            for (int i=0; i<end; i++) {
                Slot s = h.slots.get(i);
                if (s.hasStack() && s.getStack().isOf(Items.NETHER_STAR)) {
                    // Nether Star kit selection: button=0 is left mouse click (LPM).
                    c.interactionManager.clickSlot(h.syncId, s.id, LEFT_CLICK, SlotActionType.PICKUP, c.player);
                    firstMenu = h; stage = Stage.WAIT_REWARD; ticks = 0; return;
                }
            }
            if (ticks > 400) stop(c, "Nie znaleziono Nether Stara.");
            return;
        }
        if (stage == Stage.WAIT_REWARD) {
            if (!(c.currentScreen instanceof HandledScreen<?>)) return;
            if (c.player.currentScreenHandler == firstMenu) {
                if (ticks > 200) stop(c, "Nie otwarto GUI z przedmiotami.");
                return;
            }
            stage = Stage.CLEAN; ticks = 0; emptyTicks = 0;
        }
        if (stage == Stage.CLEAN) {
            if (!(c.currentScreen instanceof HandledScreen<?>)) { if (ticks > 10) reset(); return; }
            ScreenHandler h = c.player.currentScreenHandler;
            int end = Math.max(0, h.slots.size() - 36);
            for (int i=0; i<end; i++) {
                Slot s = h.slots.get(i);
                if (!s.hasStack()) continue;
                ItemStack stack = s.getStack();
                if (wanted(stack))
                    c.interactionManager.clickSlot(h.syncId, s.id, LEFT_CLICK, SlotActionType.QUICK_MOVE, c.player);
                else
                    c.interactionManager.clickSlot(h.syncId, s.id, RIGHT_CLICK, SlotActionType.THROW, c.player);
                emptyTicks = 0;
                return;
            }
            if (++emptyTicks >= 10) { c.player.sendMessage(Text.literal("[KitCollector] Gotowe."), true); reset(); }
        }
    }

    private static boolean wanted(ItemStack s) {
        String n = s.getName().getString().toLowerCase(Locale.ROOT);
        String fullId = Registries.ITEM.getId(s.getItem()).toString().toLowerCase(Locale.ROOT);
        String id = Registries.ITEM.getId(s.getItem()).getPath().toLowerCase(Locale.ROOT);

        // Exact server item ID shown in the tooltip: minecraft:iron_chain.
        if (fullId.equals("minecraft:iron_chain") || id.equals("iron_chain")
            || n.contains("iron chain")) return true;

        return s.isOf(Items.PAPER) || s.isOf(Items.SNOWBALL) || s.isOf(Items.STICK)
            || s.isOf(Items.EGG) || s.isOf(Items.TNT) || s.isOf(Items.IRON_HOE)
            || s.isOf(Items.BLAZE_ROD) || s.isOf(Items.ELYTRA)
            || s.isOf(Items.SHORT_GRASS) || s.isOf(Items.TALL_GRASS)
            || n.contains("tall grass") || n.contains("tall_grass") || id.contains("tallgrass");
    }
    private static void stop(MinecraftClient c, String msg) {
        c.player.sendMessage(Text.literal("[KitCollector] " + msg), true); reset();
    }
    private static void reset() { stage=Stage.IDLE; firstMenu=null; ticks=0; emptyTicks=0; }
}
