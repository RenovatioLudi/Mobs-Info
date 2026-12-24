package gtnhqol.mobsinfo.server;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.tree.LiteralCommandNode;
import gtnhqol.mobsinfo.MobsInfo;
import gtnhqol.mobsinfo.MobsInfoConfig;
import gtnhqol.mobsinfo.data.SyncData;
import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.LevelResource;

/**
 * The server half: builds the data once the world is up, keeps each player's killed-mob list for hidden mode, sends both
 * to a player who joins and answers the /mobsinfo commands.
 */
public final class ServerState {

    private static final Gson GSON = new Gson();
    private static final Type KILLED_TYPE = new TypeToken<Map<String, Set<String>>>() {}.getType();

    private static MinecraftServer server;
    private static SyncData data = new SyncData();
    /** Whether there is data to send, and the data as a packet; null when it has changed since it was packed. */
    private static boolean hasData;
    private static byte[] dataBytes;
    private static MobScanner.Scan pending;
    /**
     * How much of each tick the scan may use: up to half of the 50 ms a tick has, less while the server's ticks run late,
     * and some more while somebody waits for a page.
     */
    private static final long MOST_BUDGET = 25_000_000L, LEAST_BUDGET = 10_000_000L, WAITED_EXTRA = 15_000_000L,
            LATE_TICK = 55_000_000L;
    private static long budget = MOST_BUDGET, lastTick;
    private static final Map<UUID, Set<String>> KILLED = new HashMap<>();

    private ServerState() {}

    /** Called when the server has started and its data packs are loaded. */
    public static void onServerStarted(MinecraftServer s) {
        server = s;
        KILLED.clear();
        Path file = killedFile();
        if (file != null && Files.exists(file)) {
            try {
                Map<String, Set<String>> loaded = GSON.fromJson(Files.readString(file), KILLED_TYPE);
                if (loaded != null) loaded.forEach((k, v) -> KILLED.put(UUID.fromString(k), new LinkedHashSet<>(v)));
            } catch (IOException | RuntimeException e) {
                MobsInfo.LOGGER.warn("Could not read {}", file, e);
            }
        }
        rescan(false);
    }

    public static void onServerStopped() {
        if (pending != null) pending.save();
        server = null;
        pending = null;
        KILLED.clear();
        forget();
    }

    private static void forget() {
        data = new SyncData();
        hasData = false;
        dataBytes = null;
    }

    /** Reads the config and the loot tables again, counts the drops again and sends the result to every player. */
    public static void reload() {
        if (server == null) return;
        MobsInfoConfig.load(MobsInfo.configDir);
        rescan(true);
    }

    /** Starts a new scan; the ticks that follow carry it out, and the old data stays until the new pages are there. */
    private static void rescan(boolean recount) {
        try {
            pending = new MobScanner.Scan(server, recount);
        } catch (RuntimeException e) {
            failed(e);
        }
    }

    /** Called at the end of every server tick. */
    public static void onTick() {
        long now = System.nanoTime();
        budget = now - lastTick > LATE_TICK ? Math.max(LEAST_BUDGET, budget - 2_000_000L)
                : Math.min(MOST_BUDGET, budget + 1_000_000L);
        lastTick = now;
        // a finished scan stays for the Looting checks of the pages that get opened
        if (pending == null || pending.idle()) return;
        MobScanner.Scan scan = pending;
        boolean wasReady = scan.ready(), wasDone = scan.done();
        try {
            boolean done = scan.run(scan.waitedFor() ? budget + WAITED_EXTRA : budget);
            if (done && !wasDone || !wasReady && scan.ready()) {
                publish(scan);
                scan.answered();
                return;
            }
            if (scan.changed()) dataBytes = null; // a player who joins now gets what has been counted
            for (SyncData.Mob mob : scan.answered()) {
                byte[] bytes = SyncData.mobToBytes(mob);
                for (ServerPlayer p : server.getPlayerList().getPlayers()) MobsInfo.toPlayer.accept(p, bytes);
            }
        } catch (IOException | RuntimeException e) {
            failed(e);
        }
    }

    /** A player is looking at this mob's page before its drops are all counted. */
    public static void want(String mobId) {
        if (pending != null) pending.want(mobId);
    }

    /** Whether the scan has work left. */
    public static boolean scanning() {
        return pending != null && !pending.idle();
    }

    private static void publish(MobScanner.Scan scan) {
        data = scan.data();
        hasData = true;
        dataBytes = null;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) sendAll(p);
    }

    private static void failed(Exception e) {
        MobsInfo.LOGGER.error("Mobs Info could not build its data", e);
        pending = null;
        forget();
    }

    /** The data with every mob in it, built from the loot tables first if a scan has not got that far. */
    private static SyncData listed() {
        if (pending != null && !pending.ready()) {
            try {
                pending.finishTables();
                publish(pending);
            } catch (RuntimeException e) {
                failed(e);
            }
        }
        return data;
    }

    public static void onLogin(ServerPlayer player) {
        sendAll(player);
    }

    private static void sendAll(ServerPlayer player) {
        if (!hasData) return;
        if (dataBytes == null) {
            try {
                dataBytes = data.toBytes();
            } catch (IOException e) {
                MobsInfo.LOGGER.warn("Could not pack the data", e);
                return;
            }
        }
        MobsInfo.toPlayer.accept(player, dataBytes);
        sendKilled(player);
    }

    private static void sendKilled(ServerPlayer player) {
        try {
            MobsInfo.toPlayer.accept(player, SyncData.killedToBytes(KILLED.getOrDefault(player.getUUID(), Set.of())));
        } catch (IOException e) {
            MobsInfo.LOGGER.warn("Could not send the killed list", e);
        }
    }

    /** The first kill of a mob by a real player unlocks its page (GTNH ForgeEventHandler). */
    public static void onKill(ServerPlayer player, LivingEntity victim) {
        if (player.getClass() != ServerPlayer.class || victim instanceof Player) return;
        String id = String.valueOf(BuiltInRegistries.ENTITY_TYPE.getKey(victim.getType()));
        // a kill must not wait for a scan, so in its first moments every mob counts
        boolean unlisted = pending != null && !pending.ready() ? !(victim instanceof net.minecraft.world.entity.Mob)
                : data.mobs.stream().noneMatch(m -> m.id.equals(id));
        if (unlisted) return;
        Set<String> set = KILLED.computeIfAbsent(player.getUUID(), u -> new LinkedHashSet<>());
        if (!set.add(id)) return;
        save();
        sendKilled(player);
        if (MobsInfoConfig.HIDDEN_MODE) {
            player.sendSystemMessage(Component.translatable("mobsinfo.mobhandler.unlocked"));
        }
    }

    private static Path killedFile() {
        return server == null ? null : server.getWorldPath(LevelResource.ROOT).resolve("data").resolve("mobsinfo_players.json");
    }

    private static void save() {
        Path file = killedFile();
        if (file == null) return;
        Map<String, Set<String>> out = new HashMap<>();
        KILLED.forEach((k, v) -> out.put(k.toString(), v));
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(out));
        } catch (IOException e) {
            MobsInfo.LOGGER.warn("Could not write {}", file, e);
        }
    }

    // ---- commands (GTNH command/*.java) ----

    public static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("mobsinfo");
        root.executes(ctx -> {
            ctx.getSource().sendFailure(Component.translatable("mobsinfo.commandhandler.invalid", "mobsinfo <option>"));
            ctx.getSource().sendFailure(Component.translatable("mobsinfo.commandhandler.generic_help"));
            return 0;
        });
        // GTNH's CommandHandler answers a word it does not know itself
        root.then(Commands.argument("option", greedy()).executes(ctx -> {
            String word = StringArgumentType.getString(ctx, "option").split(" ")[0];
            // the two operator commands land here for everyone else
            if ((word.equals("config") || word.equals("hidden")) && !owner().test(ctx.getSource())) {
                ctx.getSource().sendFailure(Component.translatable("mobsinfo.commandhandler.permission"));
                return 0;
            }
            ctx.getSource().sendFailure(Component.translatable("mobsinfo.commandhandler.cant_find", word));
            ctx.getSource().sendFailure(Component.translatable("mobsinfo.commandhandler.generic_help"));
            return 0;
        }));
        root.then(Commands.literal("help").executes(ctx -> {
            ctx.getSource().sendSuccess(() -> Component.translatable("mobsinfo.command.help.possible_commands"), false);
            ctx.getSource().sendSuccess(() -> Component.literal("/mobsinfo help ").append(Component.translatable("mobsinfo.command.help.usage")),
                    false);
            ctx.getSource().sendSuccess(() -> Component.literal("/mobsinfo hidden ").append(Component.translatable("mobsinfo.command.hidden.usage")),
                    false);
            ctx.getSource().sendSuccess(() -> Component.literal("/mobsinfo config ").append(Component.translatable("mobsinfo.command.config.usage")),
                    false);
            return 1;
        }));
        root.then(Commands.literal("config").requires(owner()).executes(ctx -> invalidOption(ctx.getSource()))
                .then(Commands.argument("option", greedy())
                        .executes(ctx -> invalidOption(ctx.getSource())))
                .then(Commands.literal("reload").executes(ctx -> {
                    reload();
                    ctx.getSource().sendSuccess(
                            () -> Component.translatable("mobsinfo.command.config.success").withStyle(ChatFormatting.GREEN),
                            false);
                    return 1;
                })));
        RequiredArgumentBuilder<CommandSourceStack, net.minecraft.commands.arguments.selector.EntitySelector> player =
                Commands.argument("player", EntityArgument.player());
        player.executes(ctx -> hiddenUsage(ctx.getSource()));
        player.then(Commands.literal("reset").executes(ctx -> {
            ServerPlayer p = EntityArgument.getPlayer(ctx, "player");
            KILLED.remove(p.getUUID());
            return done(ctx.getSource(), p);
        }));
        player.then(Commands.literal("unlockall").executes(ctx -> {
            ServerPlayer p = EntityArgument.getPlayer(ctx, "player");
            Set<String> set = KILLED.computeIfAbsent(p.getUUID(), u -> new LinkedHashSet<>());
            listed().mobs.forEach(m -> set.add(m.id));
            return done(ctx.getSource(), p);
        }));
        player.then(Commands.literal("unlock").executes(ctx -> hiddenUsage(ctx.getSource())).then(mobArgument().executes(ctx -> {
            ServerPlayer p = EntityArgument.getPlayer(ctx, "player");
            String mob = StringArgumentType.getString(ctx, "mob");
            if (listed().mobs.stream().noneMatch(m -> m.id.equals(mob))) {
                ctx.getSource().sendFailure(Component.translatable("mobsinfo.command.hidden.invalid_mob"));
                return 0;
            }
            KILLED.computeIfAbsent(p.getUUID(), u -> new LinkedHashSet<>()).add(mob);
            return done(ctx.getSource(), p);
        })));
        player.then(Commands.literal("lock").executes(ctx -> hiddenUsage(ctx.getSource())).then(mobArgument().executes(ctx -> {
            ServerPlayer p = EntityArgument.getPlayer(ctx, "player");
            Set<String> set = KILLED.get(p.getUUID());
            if (set == null || !set.remove(StringArgumentType.getString(ctx, "mob"))) {
                ctx.getSource().sendFailure(Component.translatable("mobsinfo.command.hidden.lock_error"));
                return 0;
            }
            return done(ctx.getSource(), p);
        })));
        root.then(Commands.literal("hidden").requires(owner())
                .executes(ctx -> hiddenUsage(ctx.getSource())).then(player));
        LiteralCommandNode<CommandSourceStack> node = dispatcher.register(root);
        dispatcher.register(Commands.literal("mi").executes(root.getCommand()).redirect(node));
    }

    /** A rest-of-the-line argument; 26.4 cannot load a world with Brigadier's own type in a command. */
    private static com.mojang.brigadier.arguments.ArgumentType<String> greedy() {
        //#if >=26.4
        return net.minecraft.commands.arguments.StringArgument.greedyString();
        //#else
        return StringArgumentType.greedyString();
        //#endif
    }

    private static int invalidOption(CommandSourceStack source) {
        source.sendFailure(Component.translatable("mobsinfo.command.config.invalid_option"));
        return 0;
    }

    private static int hiddenUsage(CommandSourceStack source) {
        source.sendFailure(Component.translatable("mobsinfo.command.hidden.invalid",
                Component.translatable("mobsinfo.command.hidden.usage")));
        return 0;
    }

    /** Who may change settings and other players' lists: the server owner (operator level 4). */
    private static java.util.function.Predicate<CommandSourceStack> owner() {
        //#if >=26.1.2
        // 26.4 loads no world with a plain predicate here
        return Commands.hasPermission(new net.minecraft.server.permissions.PermissionCheck.Require(
                net.minecraft.server.permissions.Permissions.COMMANDS_OWNER));
        //#else
        return src -> src.hasPermission(4);
        //#endif
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> mobArgument() {
        return Commands.argument("mob", greedy()).suggests(mobIds());
    }

    private static com.mojang.brigadier.suggestion.SuggestionProvider<CommandSourceStack> mobIds() {
        //#if >=26.4
        // 26.4 loads no world with a plain suggestion provider either
        net.minecraft.commands.suggestions.ServerOnlyCustomSuggestion ids = (server, ctx, builder) -> suggestIds(builder);
        return ids.toBrigadier();
        //#else
        return (ctx, builder) -> suggestIds(builder);
        //#endif
    }

    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> suggestIds(
            com.mojang.brigadier.suggestion.SuggestionsBuilder builder) {
        String typed = builder.getRemainingLowerCase();
        for (var m : data.mobs) if (m.id.toLowerCase().contains(typed)) builder.suggest(m.id);
        return builder.buildFuture();
    }

    private static int done(CommandSourceStack source, ServerPlayer player) {
        save();
        sendKilled(player);
        source.sendSuccess(() -> Component.translatable("mobsinfo.command.hidden.success").withStyle(ChatFormatting.GREEN), false);
        return 1;
    }
}
