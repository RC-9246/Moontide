package dev.moontide;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;

import java.util.List;
import java.util.Locale;
import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

public final class MoonTide implements ModInitializer {
    public static final String MOD_ID = "moontide";
    @Override public void onInitialize() {
        TideWater.register();
        var scheduler = TideScheduler.INSTANCE;
        ServerChunkEvents.CHUNK_LOAD.register(scheduler::loaded);
        ServerChunkEvents.CHUNK_UNLOAD.register(scheduler::unloaded);
        ServerTickEvents.END_WORLD_TICK.register(scheduler::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> scheduler.reset());
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> {
            var root = literal(MOD_ID).executes(c -> report(c.getSource()));
            root.then(literal("status").executes(c -> report(c.getSource())));
            root.then(literal("stats").requires(s -> s.hasPermissionLevel(2)).executes(c -> {
                c.getSource().sendFeedback(scheduler::stats, false);
                return 1;
            }));
            for (var mode : List.of(TideMode.Mode.AUTO, TideMode.Mode.HIGH, TideMode.Mode.LOW)) {
                root.then(literal(mode.name().toLowerCase(Locale.ROOT)).requires(s -> s.hasPermissionLevel(2)).executes(c -> {
                    var src = c.getSource();
                    TideMode.of(src.getServer().getOverworld()).set(mode);
                    return report(src);
                }));
            }
            root.then(literal("largeOnly").requires(s -> s.hasPermissionLevel(2))
                    .then(argument("enabled", BoolArgumentType.bool()).executes(c -> {
                        var src = c.getSource();
                        TideMode.of(src.getServer().getOverworld()).setLargeOnly(BoolArgumentType.getBool(c,"enabled"));
                        return report(src);
                    })));
            root.then(literal("level").requires(s -> s.hasPermissionLevel(2))
                    .then(argument("depth", IntegerArgumentType.integer(0, TideWater.STEPS)).executes(c -> {
                        var src = c.getSource();
                        TideMode.of(src.getServer().getOverworld()).setDepth(IntegerArgumentType.getInteger(c, "depth"));
                        return report(src);
                    })));
            dispatcher.register(root);
        });
    }

    private static int report(ServerCommandSource src) {
        var world = src.getServer().getOverworld();
        var state = TideMode.of(world);
        var mode = Text.translatable("moontide.mode." + state.mode().name().toLowerCase(Locale.ROOT));
        src.sendFeedback(() -> Text.translatable("moontide.status", mode, state.target(world), TideWater.STEPS), false);
        return 1;
    }
}
