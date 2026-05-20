package com.immersivecommad;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import flaxbeard.immersivepetroleum.api.reservoir.ReservoirHandler;
import flaxbeard.immersivepetroleum.api.reservoir.ReservoirIsland;
import flaxbeard.immersivepetroleum.api.reservoir.ReservoirType;
import flaxbeard.immersivepetroleum.common.ReservoirRegionDataStorage;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ColumnPos;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

public class AddReservoirCommand {
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> command = Commands.literal("addreservoir")
                .requires(source -> source.hasPermission(2))
                .then(Commands.argument("type", StringArgumentType.string())
                        .suggests(AddReservoirCommand::typeSuggestor)
                        .then(Commands.argument("x", IntegerArgumentType.integer())
                                .then(Commands.argument("z", IntegerArgumentType.integer())
                                        .then(Commands.argument("amount", LongArgumentType.longArg(0, ReservoirIsland.MAX_AMOUNT))
                                                .executes(AddReservoirCommand::execute)))));

        dispatcher.register(command);
    }

    private static CompletableFuture<Suggestions> typeSuggestor(CommandContext<CommandSourceStack> context, SuggestionsBuilder builder) {
        return SharedSuggestionProvider.suggest(ReservoirType.map.values().stream().map(type -> type.name), builder);
    }

    private static int execute(CommandContext<CommandSourceStack> context) {
        CommandSourceStack sender = context.getSource();
        String typeName = StringArgumentType.getString(context, "type");
        int x = IntegerArgumentType.getInteger(context, "x");
        int z = IntegerArgumentType.getInteger(context, "z");
        long amount = LongArgumentType.getLong(context, "amount");

        ReservoirType reservoirType = null;
        for (ReservoirType res : ReservoirType.map.values()) {
            if (res.name.equalsIgnoreCase(typeName)) {
                reservoirType = res;
                break;
            }
        }

        if (reservoirType == null) {
            sender.sendFailure(Component.literal("Invalid reservoir type specified: " + typeName));
            return Command.SINGLE_SUCCESS;
        }

        Level level = sender.getLevel();
        ReservoirIsland island = ReservoirHandler.getIslandNoCache(level, new ColumnPos(x, z));
        boolean updatedExisting = island != null;
        boolean naturalIsland = ReservoirHandler.getValueOf(level, x, z) > -1;
        List<ColumnPos> poly = List.of();
        if (updatedExisting) {
            island.setReservoirType(reservoirType);
            island.setAmountAndCapacity(amount, amount);
        } else {
            if (naturalIsland) {
                Set<ColumnPos> filledIsland = new HashSet<>();
                discoverIsland(level, filledIsland, x, z);
                poly = optimizeIsland(level, new ArrayList<>(filledIsland));
                if (poly.isEmpty()) {
                    sender.sendFailure(Component.literal(String.format("Failed to build natural reservoir island polygon at [%d, %d].", x, z)));
                    return Command.SINGLE_SUCCESS;
                }
            } else {
                poly = createFallbackIslandPolygon(x, z);
            }

            island = new ReservoirIsland(poly, reservoirType, amount);
            ReservoirRegionDataStorage.get().addIsland(level.dimension(), island);
        }
        ReservoirHandler.clearCache();
        ReservoirRegionDataStorage.get().setDirty();
        island.setDirty();

        final ReservoirType finalResType = reservoirType;
        final long finalAmount = amount;
        final int finalX = x;
        final int finalZ = z;
        final int finalPointCount = updatedExisting ? island.getPolygon().size() : poly.size();
        final String shape = naturalIsland ? "natural-noise" : "command-shaped";
        final String action = updatedExisting ? "Updated" : "Successfully added";
        sender.sendSuccess(() -> Component.literal(
                String.format("%s %s reservoir island '%s' with amount %d mB at [%d, %d] using %d polygon points!",
                        action, shape, finalResType.name, finalAmount, finalX, finalZ, finalPointCount)
        ), true);

        return Command.SINGLE_SUCCESS;
    }

    private static List<ColumnPos> createFallbackIslandPolygon(int x, int z) {
        int radius = 12;
        return List.of(
                new ColumnPos(x - radius, z - radius),
                new ColumnPos(x + radius, z - radius),
                new ColumnPos(x + radius, z + radius),
                new ColumnPos(x - radius, z + radius)
        );
    }

    private static void discoverIsland(Level level, Set<ColumnPos> island, int x, int z) {
        ColumnPos pos = new ColumnPos(x, z);
        if (ReservoirHandler.getValueOf(level, x, z) <= -1 || !island.add(pos)) {
            return;
        }

        discoverIsland(level, island, x + 1, z);
        discoverIsland(level, island, x - 1, z);
        discoverIsland(level, island, x, z + 1);
        discoverIsland(level, island, x, z - 1);
    }

    private static List<ColumnPos> optimizeIsland(Level level, List<ColumnPos> poly) {
        poly = keepOutline(level, poly);
        poly = makeDirectional(poly);
        return cullLines(poly);
    }

    private static List<ColumnPos> keepOutline(Level level, List<ColumnPos> poly) {
        Set<ColumnPos> outline = new HashSet<>();

        poly.forEach(pos -> {
            if (ReservoirHandler.getValueOf(level, pos.x() + 1, pos.z()) == -1) {
                outline.add(new ColumnPos(pos.x() + 1, pos.z()));
            }
            if (ReservoirHandler.getValueOf(level, pos.x() - 1, pos.z()) == -1) {
                outline.add(new ColumnPos(pos.x() - 1, pos.z()));
            }
            if (ReservoirHandler.getValueOf(level, pos.x(), pos.z() + 1) == -1) {
                outline.add(new ColumnPos(pos.x(), pos.z() + 1));
            }
            if (ReservoirHandler.getValueOf(level, pos.x(), pos.z() - 1) == -1) {
                outline.add(new ColumnPos(pos.x(), pos.z() - 1));
            }
        });

        return new ArrayList<>(outline);
    }

    private static List<ColumnPos> makeDirectional(List<ColumnPos> poly) {
        List<ColumnPos> list = new ArrayList<>();
        if (poly.isEmpty()) {
            return list;
        }

        list.add(poly.remove(0));
        int a = 0;
        while (!poly.isEmpty()) {
            ColumnPos col = list.get(a);

            if (moveNext(col, poly, list)) {
                a++;
            } else {
                break;
            }
        }

        return list;
    }

    private static ArrayList<ColumnPos> cullLines(List<ColumnPos> poly) {
        ArrayList<ColumnPos> list = new ArrayList<>(poly);

        int endIndex = 0;
        ColumnPos startPos = null;
        ColumnPos endPos = null;
        for (int startIndex = 0; startIndex < list.size(); startIndex++) {
            startPos = list.get(startIndex);

            for (int j = 1; j < 64; j++) {
                int index = (startIndex + j) % list.size();
                ColumnPos pos = list.get(index);

                if (startPos.z() != pos.z()) {
                    break;
                }

                endIndex = index;
                endPos = pos;
            }

            for (int j = 1; j < 64; j++) {
                int index = (startIndex + j) % list.size();
                ColumnPos pos = list.get(index);

                if (startPos.x() != pos.x()) {
                    break;
                }

                endIndex = index;
                endPos = pos;
            }

            if (startPos != null && endPos != null) {
                int len = endIndex - startIndex;
                if (len > 1) {
                    int index = startIndex + 1;
                    for (int j = index; j < endIndex; j++) {
                        list.remove(index % list.size());
                    }
                } else if (len < 0) {
                    len = len + list.size() - 1;

                    if (len > 1) {
                        int index = startIndex + 1;
                        for (int j = 0; j < len; j++) {
                            list.remove(index % list.size());
                        }
                    }
                }

                startPos = null;
                endPos = null;
            }
        }

        return list;
    }

    private static boolean moveNext(ColumnPos pos, List<ColumnPos> src, List<ColumnPos> dst) {
        ColumnPos p0 = new ColumnPos(pos.x() + 1, pos.z());
        ColumnPos p1 = new ColumnPos(pos.x() - 1, pos.z());
        ColumnPos p2 = new ColumnPos(pos.x(), pos.z() + 1);
        ColumnPos p3 = new ColumnPos(pos.x(), pos.z() - 1);

        if ((src.remove(p0) && dst.add(p0)) || (src.remove(p1) && dst.add(p1)) || (src.remove(p2) && dst.add(p2)) || (src.remove(p3) && dst.add(p3))) {
            return true;
        }

        ColumnPos p4 = new ColumnPos(pos.x() - 1, pos.z() - 1);
        ColumnPos p5 = new ColumnPos(pos.x() - 1, pos.z() + 1);
        ColumnPos p6 = new ColumnPos(pos.x() + 1, pos.z() - 1);
        ColumnPos p7 = new ColumnPos(pos.x() + 1, pos.z() + 1);

        return (src.remove(p4) && dst.add(p4)) || (src.remove(p5) && dst.add(p5)) || (src.remove(p6) && dst.add(p6)) || (src.remove(p7) && dst.add(p7));
    }
}
