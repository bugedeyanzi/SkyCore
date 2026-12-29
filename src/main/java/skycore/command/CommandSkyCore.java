package skycore.command;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import skycore.api.WorldHeightAPI;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;

public class CommandSkyCore extends CommandBase {

    @Override
    public String getName() {
        return "skycore";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/skycore info";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 0;
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length > 0 && !"info".equalsIgnoreCase(args[0])) {
            throw new CommandException("Usage: /skycore info");
        }
        sender.sendMessage(new TextComponentString(String.format(
                "[SkyCore] world height %d..%d, %d sections (reserved max %d = %d sections)",
                WorldHeightAPI.getMinY(), WorldHeightAPI.getMaxY(), WorldHeightAPI.getSectionCount(),
                WorldHeightAPI.RESERVED_MAX_Y, WorldHeightAPI.RESERVED_MAX_SECTIONS)));
    }

    @Override
    public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args, @Nullable BlockPos targetPos) {
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args, "info");
        }
        return Collections.emptyList();
    }
}
