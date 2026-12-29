package com.peter.slate.core.bootstrap;

import com.mojang.brigadier.CommandDispatcher;
import static com.mojang.brigadier.builder.LiteralArgumentBuilder.literal;

public final class CommandAliasChecks {
    public static void main(String[] args) throws Exception {
        var dispatcher = new CommandDispatcher<Object>();
        dispatcher.register(literal("pu").executes(context -> 9));
        var root = dispatcher.register(literal("icyaddons").executes(context -> 1)
            .then(literal("hud").executes(context -> 2))
            .then(literal("macros").executes(context -> 3)));
        CommandAliases.register(dispatcher, root, "icy", "slate", "pu", "pa");
        for (String name : new String[]{"icyaddons", "icy", "slate", "pu", "pa"}) {
            if (dispatcher.execute(name, new Object()) != 1 || dispatcher.execute(name + " hud", new Object()) != 2
                || dispatcher.execute(name + " macros", new Object()) != 3)
                throw new AssertionError("Alias lost a subcommand: " + name);
        }
        dispatcher.register(literal("pu").then(literal("other").executes(context -> 4)));
        if (dispatcher.execute("pu hud", new Object()) != 2 || dispatcher.execute("pu other", new Object()) != 4)
            throw new AssertionError("Later command merging lost existing children");
        System.out.println("Slate HUD/macro aliases survive existing and later command-root merges.");
    }
}
