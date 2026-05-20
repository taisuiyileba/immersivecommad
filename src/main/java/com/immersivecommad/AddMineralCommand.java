package com.immersivecommad;

import blusunrize.immersiveengineering.api.excavator.ExcavatorHandler;
import blusunrize.immersiveengineering.api.excavator.MineralMix;
import blusunrize.immersiveengineering.api.excavator.MineralVein;
import blusunrize.immersiveengineering.common.IESaveData;
import blusunrize.immersiveengineering.common.util.commands.MineralArgument;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ColumnPos;

public class AddMineralCommand {
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> command = Commands.literal("addmineral")
                .requires(source -> source.hasPermission(2))
                .then(Commands.argument("mineral", new MineralArgument())
                        .then(Commands.argument("x", IntegerArgumentType.integer())
                                .then(Commands.argument("z", IntegerArgumentType.integer())
                                        .then(Commands.argument("radius", IntegerArgumentType.integer(8, 64))
                                                .executes(AddMineralCommand::execute)))));
        
        dispatcher.register(command);
    }

    private static int execute(CommandContext<CommandSourceStack> context) {
        CommandSourceStack sender = context.getSource();
        MineralMix mineral = context.getArgument("mineral", MineralMix.class);
        int x = IntegerArgumentType.getInteger(context, "x");
        int z = IntegerArgumentType.getInteger(context, "z");
        int radius = IntegerArgumentType.getInteger(context, "radius");

        if (mineral != null) {
            ColumnPos pos = new ColumnPos(x, z);
            MineralVein vein = new MineralVein(pos, mineral.getId(), radius);
            ExcavatorHandler.addVein(sender.getLevel().dimension(), vein);
            IESaveData.markInstanceDirty();
            
            sender.sendSuccess(() -> Component.literal(
                    String.format("Successfully added mineral vein '%s' with radius %d at [%d, %d]!", 
                            mineral.getId(), radius, x, z)
            ), true);
        } else {
            sender.sendFailure(Component.literal("Invalid mineral mix specified."));
        }

        return Command.SINGLE_SUCCESS;
    }
}
