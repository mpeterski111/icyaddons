package com.peter.slate.core.bootstrap;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.tree.LiteralCommandNode;

/** Explicit children survive Brigadier's merge when another mod already owns an alias root. */
public final class CommandAliases {
    private CommandAliases() { }
    public static <S> void register(CommandDispatcher<S> dispatcher, LiteralCommandNode<S> root, String... aliases) {
        for (String name : aliases) {
            var alias = LiteralArgumentBuilder.<S>literal(name).executes(root.getCommand());
            root.getChildren().forEach(alias::then);
            dispatcher.register(alias);
        }
    }
}
