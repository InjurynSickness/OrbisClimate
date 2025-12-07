package com.orbismc.orbisClimate;

import com.orbismc.orbisClimate.commands.SubCommand;
import com.orbismc.orbisClimate.commands.subcommands.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.*;
import java.util.stream.Collectors;

public class ClimateCommand implements CommandExecutor, TabCompleter {

    private final OrbisClimate plugin;
    private final Map<String, SubCommand> subCommands = new HashMap<>();

    public ClimateCommand(OrbisClimate plugin) {
        this.plugin = plugin;
        registerSubCommands();
    }

    private void registerSubCommands() {
        // Player commands
        subCommands.put("info", new InfoCommand(plugin));
        subCommands.put("forecast", new ForecastCommand(plugin));
        subCommands.put("toggle", new ToggleCommand(plugin));

        // Admin commands
        subCommands.put("reload", new ReloadCommand(plugin));
        subCommands.put("weather", new WeatherCommand(plugin));
        subCommands.put("sequence", new WeatherSequenceCommand(plugin)); // NEW: Weather sequence commands
        subCommands.put("debug", new DebugCommand(plugin));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            showMainHelp(sender);
            return true;
        }

        String subCommandName = args[0].toLowerCase();
        SubCommand subCommand = subCommands.get(subCommandName);

        if (subCommand == null) {
            sender.sendMessage(Component.text("Unknown command! Use /climate for help.")
                    .color(NamedTextColor.RED));
            return true;
        }

        // Check permissions
        if (!subCommand.hasPermission(sender)) {
            sender.sendMessage(Component.text("You don't have permission to use this command!")
                    .color(NamedTextColor.RED));
            return true;
        }

        // Execute subcommand
        String[] subArgs = Arrays.copyOfRange(args, 1, args.length);
        return subCommand.execute(sender, subArgs);
    }

    private void showMainHelp(CommandSender sender) {
        sender.sendMessage(Component.text("=== OrbisClimate Commands ===")
                .color(NamedTextColor.GOLD));

        // Player commands section
        sender.sendMessage(Component.text(""));
        sender.sendMessage(Component.text("Player Commands:")
                .color(NamedTextColor.GREEN));

        sender.sendMessage(Component.text("/climate info - Show weather information")
                .color(NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("/climate forecast [detailed] - Show weather forecast")
                .color(NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("/climate toggle [on|off] - Toggle particles")
                .color(NamedTextColor.YELLOW));

        // Admin commands section
        if (sender.hasPermission("orbisclimate.admin")) {
            sender.sendMessage(Component.text(""));
            sender.sendMessage(Component.text("Admin Commands:")
                    .color(NamedTextColor.RED));

            sender.sendMessage(Component.text("/climate reload - Reload configuration")
                    .color(NamedTextColor.YELLOW));
            sender.sendMessage(Component.text("/climate weather <set|clear|info> - Basic weather control")
                    .color(NamedTextColor.YELLOW));
            sender.sendMessage(Component.text("/climate sequence <set|list|current> - Advanced weather sequences")
                    .color(NamedTextColor.YELLOW));
            sender.sendMessage(Component.text("/climate debug - Debug information")
                    .color(NamedTextColor.YELLOW));
        }

        // Footer
        sender.sendMessage(Component.text(""));
        sender.sendMessage(Component.text("Tip: Use '/climate sequence list' to see all weather types including wind variants")
                .color(NamedTextColor.GRAY));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            // First argument - subcommand names
            String partial = args[0].toLowerCase();
            return subCommands.keySet().stream()
                    .filter(cmd -> cmd.startsWith(partial))
                    .filter(cmd -> subCommands.get(cmd).hasPermission(sender))
                    .collect(Collectors.toList());
        } else if (args.length > 1) {
            // Delegate to subcommand tab completion
            String subCommandName = args[0].toLowerCase();
            SubCommand subCommand = subCommands.get(subCommandName);
            
            if (subCommand != null && subCommand.hasPermission(sender)) {
                String[] subArgs = Arrays.copyOfRange(args, 1, args.length);
                return subCommand.getTabCompletions(sender, subArgs);
            }
        }

        return Collections.emptyList();
    }
}