package gw;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.*;
import java.util.regex.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

public class Mod implements ClientModInitializer {
    static final Set<String> PLAYERS = new LinkedHashSet<>();
    private static final Pattern JOIN = Pattern.compile("(\\w{3,16})\\s*[:»>]\\s*!join\\b");

    @Override
    public void onInitializeClient() {
        KeyMapping key = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "Giveaway-Menü", InputConstants.Type.KEYSYM,
            InputConstants.UNKNOWN.getValue(), KeyMapping.Category.MISC));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (key.consumeClick()) mc.gui.setScreen(new Menu());
        });
        ClientReceiveMessageEvents.GAME.register((msg, overlay) -> read(msg.getString()));
        ClientReceiveMessageEvents.CHAT.register((msg, signed, sender, params, time) -> read(msg.getString()));
    }

    private static void read(String text) {
        Matcher m = JOIN.matcher(text);
        if (m.find() && Minecraft.getInstance().getConnection() != null
                && Minecraft.getInstance().getConnection().getPlayerInfo(m.group(1)) != null)
            PLAYERS.add(m.group(1));
    }
}
