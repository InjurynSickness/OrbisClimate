package com.orbismc.orbisClimate.commands.subcommands;

import com.orbismc.orbisClimate.OrbisClimate;
import com.orbismc.orbisClimate.utils.MessageUtils;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;

public class ReloadCommand extends BaseSubCommand {

    public ReloadCommand(OrbisClimate plugin) {
        super(plugin, "orbisclimate.reload", false);
    }

    @Override
    protected boolean executeCommand(CommandSender sender, String[] args) {
        Component reloadingMsg = Component.text()
                .append(Component.text("🔄 ", NamedTextColor.YELLOW))
                .append(Component.text("Reloading OrbisClimate configuration...", NamedTextColor.YELLOW))
                .build();
        MessageUtils.send(sender, reloadingMsg);

        try {
            plugin.reloadConfiguration();
            
            Component successMsg = Component.text()
                    .append(Component.text("✓ ", NamedTextColor.GREEN))
                    .append(Component.text("OrbisClimate configuration reloaded successfully!", NamedTextColor.GREEN))
                    .build();
            MessageUtils.send(sender, successMsg);

        } catch (Exception e) {
            Component errorMsg = Component.text()
                    .append(Component.text("✗ ", NamedTextColor.RED))
                    .append(Component.text("Error reloading configuration: " + e.getMessage(), NamedTextColor.RED))
                    .build();
            MessageUtils.send(sender, errorMsg);
            plugin.getLogger().severe("Configuration reload failed: " + e.getMessage());
        }

        return true;
    }

    @Override
    public String getDescription() {
        return "Reload the plugin configuration";
    }

    @Override
    public String getUsage() {
        return "/climate reload";
    }
}